package kz.itspace.fire

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kz.itspace.fire.data.AlarmRepository
import kz.itspace.fire.data.AppDatabase
import kz.itspace.fire.data.Event
import kz.itspace.fire.model.Alarm
import kz.itspace.fire.model.Ambulance
import kz.itspace.fire.model.FireTruck
import kz.itspace.fire.model.Incident
import kz.itspace.fire.model.Vehicle
import kotlin.time.Duration.Companion.milliseconds

class DispatchViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = AlarmRepository(AppDatabase.get(app).dao())

    val units: List<Vehicle> = listOf(
        FireTruck("Пожарная-1"),
        FireTruck("Пожарная-2"),
        Ambulance("Скорая-1"),
        Ambulance("Скорая-2"),
    )

    val alarms: StateFlow<List<Alarm>> = repo.alarms.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** История всех вызовов, новые сверху. */
    val events: StateFlow<List<Event>> = repo.events.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val now: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000.milliseconds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    /** Короткие сообщения о результате действий, показываются тостом. */
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun addAlarm(address: String, incident: Incident, phone: String, note: String, onCreated: (Int) -> Unit) {
        viewModelScope.launch {
            onCreated(repo.add(Alarm(0, incident, address.trim(), phone.trim(), note.trim())))
            _messages.send("Вызов создан")
        }
    }

    fun editAlarm(id: Int, address: String, incident: Incident, phone: String, note: String) = act("Изменения сохранены") {
        repo.edit(id) { it.copy(incident = incident, address = address.trim(), phone = phone.trim(), note = note.trim()) }
    }

    fun delete(id: Int) = act("Вызов удалён") { repo.delete(id); true }

    fun assign(id: Int, unit: Vehicle) = act("${unit.callSign} выехала", "Бригада уже занята") { repo.assign(id, unit) }

    fun recall(id: Int) = act("Бригада отозвана") { repo.recall(id) }

    fun arrive(id: Int) = act("Бригада на месте") { repo.arrive(id) }

    fun finish(id: Int) = act("Вызов завершён") { repo.finish(id) }

    private fun act(ok: String, fail: String = "Действие уже неактуально", action: suspend () -> Boolean) {
        viewModelScope.launch { _messages.send(if (action()) ok else fail) }
    }
}
