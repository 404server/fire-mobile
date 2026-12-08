package kz.itspace.fire

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kz.itspace.fire.data.CallRepository
import kz.itspace.fire.data.CatalogRepository
import kz.itspace.fire.data.remote.CallRequest
import kz.itspace.fire.data.remote.userMessage
import kz.itspace.fire.model.Brigade
import kz.itspace.fire.model.Call
import kz.itspace.fire.model.CallStatus
import kz.itspace.fire.model.title
import kotlin.time.Duration.Companion.milliseconds

class DispatchViewModel(
    private val repo: CallRepository = App.instance.calls,
    private val catalog: CatalogRepository = App.instance.catalog,
) : ViewModel() {

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    private val error = MutableStateFlow<String?>(null)

    /** UI читает вызовы только из Room: любая запись в базу (сеть, воркер, офлайн) сразу видна на экране. */
    val calls: StateFlow<UiState<List<Call>>> = cachedState(repo.calls, _refreshing, error)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    val brigades: StateFlow<List<Brigade>> = catalog.brigades
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val now: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000.milliseconds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private val _connected = MutableStateFlow(false)

    /** Есть ли живое соединение /ws/calls (точка в заголовке очереди). */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /**
     * Пока экран виден: загрузить свежие вызовы, затем слушать сокет. Изменения других диспетчеров
     * приходят сразу; после переподключения тихо догружаем пропущенное.
     */
    suspend fun listen(): Nothing {
        refresh()
        repo.listen(onState = { _connected.value = it }, onReconnect = { refresh(silent = true) })
    }

    private var refreshJob: Job? = null

    /** Открытие экрана, pull-to-refresh (force = true), догрузка после переподключения сокета (silent = true). */
    fun refresh(force: Boolean = false, silent: Boolean = false) {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            if (!silent) _refreshing.value = true
            try {
                catalog.refresh(force)
                // Сеть есть — заодно отправляем офлайн-вызовы, не дожидаясь SyncWorker.
                val sent = repo.pushPending()
                if (sent.isNotEmpty()) _messages.send("Отправлено вызовов, созданных без сети: ${sent.size}")
                repo.refresh()
                error.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = e.userMessage()
                if (!silent && calls.value is UiState.Success) _messages.send("${e.userMessage()}. Показаны сохранённые данные")
            } finally {
                if (!silent) _refreshing.value = false
            }
        }
    }

    fun add(address: String, phone: String, description: String, onCreated: (Long) -> Unit) = act(null) {
        val (id, offline) = repo.create(address.trim(), phone.trim().ifBlank { null }, description.trim().ifBlank { null })
        _messages.send(if (offline) "Нет сети: вызов сохранён и будет отправлен автоматически" else "Вызов создан")
        onCreated(id)
    }

    fun edit(call: Call, address: String, phone: String, description: String) = act("Изменения сохранены") {
        repo.update(call.id, call.request(address.trim(), phone.trim().ifBlank { null }, description.trim().ifBlank { null }))
    }

    fun assign(call: Call, picked: List<Brigade>) = act(picked.singleOrNull()?.let { "${it.title} выехала" } ?: "Выехали бригады: ${picked.size}") {
        val status = if (call.status == CallStatus.NEW) CallStatus.DISPATCHED else call.status
        repo.update(call.id, call.request(status = status, brigadeIds = call.brigadeIds() + picked.map { it.id }))
    }

    fun recall(call: Call) = act("Бригады отозваны") {
        repo.update(call.id, call.request(status = CallStatus.NEW, brigadeIds = emptySet()))
    }

    fun arrive(id: Long) = act("Бригада на месте") { repo.setStatus(id, CallStatus.ON_SCENE) }

    fun finish(id: Long) = act("Вызов завершён") { repo.setStatus(id, CallStatus.CLOSED) }

    fun delete(call: Call) = act("Вызов удалён") { repo.delete(call) }

    private fun act(ok: String?, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
                if (ok != null) _messages.send(ok)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.send("Ошибка: ${e.userMessage()}")
            }
        }
    }
}

private fun Call.brigadeIds() = brigades.map { it.id }.toSet()

private fun Call.request(
    address: String = this.address,
    phone: String? = callerPhone,
    description: String? = this.description,
    status: CallStatus = this.status,
    brigadeIds: Set<Long> = brigadeIds(),
) = CallRequest(address, phone, description, status, brigadeIds)
