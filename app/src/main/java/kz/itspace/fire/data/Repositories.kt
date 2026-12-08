package kz.itspace.fire.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kz.itspace.fire.data.local.CallEntity
import kz.itspace.fire.data.local.FireDao
import kz.itspace.fire.data.remote.AuthRequest
import kz.itspace.fire.data.remote.CallDto
import kz.itspace.fire.data.remote.CallRequest
import kz.itspace.fire.data.remote.FireApi
import kz.itspace.fire.data.remote.StatusRequest
import kz.itspace.fire.data.remote.BrigadesEventDto
import kz.itspace.fire.data.remote.CallEventDto
import kz.itspace.fire.data.remote.SocketMessage
import kz.itspace.fire.data.remote.Sockets
import kz.itspace.fire.model.Busy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kz.itspace.fire.model.Call
import kz.itspace.fire.model.CallStatus
import kz.itspace.fire.model.User
import java.io.IOException

class AuthRepository(private val api: FireApi, private val session: Session) {
    val token = session.token
    val expired get() = session.expired

    suspend fun login(username: String, password: String) = session.save(api.login(AuthRequest(username.trim(), password)).token)
    suspend fun signup(username: String, password: String) = session.save(api.signup(AuthRequest(username.trim(), password)).token)
    suspend fun me(): User = api.me().toDomain()
    fun logout() = session.save(null)
}

/** Справочник (части, машины, бригады) — публичные данные, доступны гостю. Источник истины для UI — Room. */
class CatalogRepository(private val api: FireApi, private val dao: FireDao, private val sockets: Sockets) {
    val stations = dao.stations().map { list -> list.map { it.toDomain() } }
    val trucks = dao.trucks().map { list -> list.map { it.toDomain() } }
    val brigades = dao.brigades().map { list -> list.map { it.toDomain() } }

    private val _busy = MutableStateFlow<Map<Long, Busy>>(emptyMap())

    /**
     * Какие бригады сейчас на вызовах — из публичного сокета /ws/brigades (доступен гостю).
     * Это «живое» состояние на секунды, поэтому в Room его не кладём.
     */
    val busy: StateFlow<Map<Long, Busy>> = _busy.asStateFlow()

    suspend fun listenBusy(onState: (Boolean) -> Unit): Nothing = sockets.keep("ws/brigades", onState) { msg ->
        if (msg is SocketMessage.Text) {
            val event = sockets.gson.fromJson(msg.json, BrigadesEventDto::class.java)
            _busy.value = event.busy.associate { it.brigadeId to Busy(it.callId, it.status) }
        }
    }

    @Volatile
    private var lastRefresh = 0L

    /** Справочник меняется редко: без force не ходим в сеть чаще раза в минуту. */
    suspend fun refresh(force: Boolean) {
        if (!force && System.currentTimeMillis() - lastRefresh < 60_000) return
        coroutineScope {
            val stations = async { api.stations().content }
            val trucks = async { api.trucks().content }
            val brigades = async { api.brigades().content }
            dao.replaceCatalog(catalogRows(stations.await(), trucks.await(), brigades.await()))
        }
        lastRefresh = System.currentTimeMillis()
    }
}

/** Вызовы — только для авторизованных. Офлайн-создание кладёт вызов в очередь, SyncWorker отправит его позже. */
class CallRepository(
    private val api: FireApi,
    private val dao: FireDao,
    private val sockets: Sockets,
    private val requestSync: () -> Unit,
) {
    val calls: Flow<List<Call>> = dao.calls().map { list -> list.map { it.toDomain() } }

    /**
     * Тянет вызовы с сервера в Room. Возвращает вызовы, которых в кэше раньше не было
     * (при первой загрузке — пусто, иначе уведомили бы обо всём архиве).
     */
    suspend fun refresh(): List<Call> {
        val known = dao.syncedCallIds().toSet()
        val remote = api.calls().content
        dao.replaceCalls(remote.toRows())
        if (known.isEmpty()) return emptyList()
        return remote.filter { it.id !in known }.map { it.toCall() }
    }

    /**
     * Живые изменения вызовов по /ws/calls: сервер присылает вызов целиком, пишем его в Room,
     * экран обновляется через Flow. [onReconnect] — догрузить то, что пропустили, пока не было связи.
     */
    suspend fun listen(onState: (Boolean) -> Unit, onReconnect: suspend () -> Unit): Nothing {
        var opened = false
        sockets.keep("ws/calls", onState) { msg ->
            when (msg) {
                SocketMessage.Open -> if (opened) onReconnect() else opened = true
                is SocketMessage.Text -> {
                    val event = sockets.gson.fromJson(msg.json, CallEventDto::class.java)
                    when (event.type) {
                        "SAVED" -> event.call?.let { dao.save(listOf(it).toRows()) }
                        "DELETED" -> dao.deleteCall(event.id)
                    }
                }
            }
        }
    }

    /** @return id созданного вызова и флаг «сохранён офлайн». */
    suspend fun create(address: String, phone: String?, description: String?): Pair<Long, Boolean> = try {
        val dto = api.createCall(CallRequest(address, phone, description))
        dao.save(listOf(dto).toRows())
        dto.id to false
    } catch (e: IOException) {
        val tempId = -System.currentTimeMillis()
        dao.upsertCalls(listOf(CallEntity(tempId, address, phone, description, CallStatus.NEW, System.currentTimeMillis(), pending = true)))
        requestSync()
        tempId to true
    }

    /** Отправляет офлайн-вызовы. Возвращает те, что сервер принял. */
    suspend fun pushPending(): List<Call> = dao.pendingCalls().map { local ->
        val dto = api.createCall(CallRequest(local.address, local.callerPhone, local.description))
        dao.replacePending(local.id, listOf(dto).toRows())
        dto.toCall()
    }

    suspend fun update(id: Long, request: CallRequest) = dao.save(listOf(api.updateCall(id, request)).toRows())

    suspend fun setStatus(id: Long, status: CallStatus) = dao.save(listOf(api.setStatus(id, StatusRequest(status))).toRows())

    suspend fun delete(call: Call) {
        if (!call.pending) api.deleteCall(call.id)
        dao.deleteCall(call.id)
    }

    /** При выходе удаляем чужие для следующего пользователя данные. */
    suspend fun clear() = dao.deleteAllCalls()

    /** Для уведомлений: бригады не нужны, полная версия придёт из Room. */
    private fun CallDto.toCall() = Call(id, address, callerPhone, description, status, emptyList(), toEntity().createdAt)
}
