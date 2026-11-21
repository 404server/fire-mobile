package kz.itspace.fire.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kz.itspace.fire.model.Alarm
import kz.itspace.fire.model.CallStatus
import kz.itspace.fire.model.Vehicle
import kz.itspace.fire.model.busyUnits

class AlarmRepository(private val dao: AlarmDao) {

    val alarms: Flow<List<Alarm>> = dao.alarms()
    val events: Flow<List<Event>> = dao.events()

    // Проверка условия и запись идут под одним замком, чтобы двойное нажатие не прошло дважды.
    private val mutex = Mutex()

    suspend fun add(alarm: Alarm): Int = dao.add(alarm)

    suspend fun delete(id: Int) = dao.delete(id)

    suspend fun edit(id: Int, transform: (Alarm) -> Alarm) = change(id, null, "Данные вызова изменены") { transform(it) }

    suspend fun assign(id: Int, unit: Vehicle) = change(id, CallStatus.NEW, "Назначена бригада ${unit.callSign}") {
        val free = unit.callSign !in dao.alarms().first().busyUnits()
        if (free && unit.canHandle(it.incident)) it.copy(status = CallStatus.EN_ROUTE, unit = unit.callSign) else null
    }

    suspend fun recall(id: Int) = change(id, CallStatus.EN_ROUTE, "Бригада отозвана, вызов снова в очереди") {
        it.copy(status = CallStatus.NEW, unit = null)
    }

    suspend fun arrive(id: Int) = change(id, CallStatus.EN_ROUTE, "Бригада прибыла на место") { it.copy(status = CallStatus.ON_SITE) }

    suspend fun finish(id: Int) = change(id, CallStatus.ON_SITE, "Вызов завершён") { it.copy(status = CallStatus.DONE) }

    /** Меняет вызов, только если он сейчас в статусе [from] (null — в любом), и пишет строку в историю. */
    private suspend fun change(id: Int, from: CallStatus?, text: String, transform: suspend (Alarm) -> Alarm?): Boolean =
        mutex.withLock {
            val alarm = dao.get(id)?.takeIf { from == null || it.status == from } ?: return@withLock false
            dao.change(transform(alarm) ?: return@withLock false, text)
            true
        }
}
