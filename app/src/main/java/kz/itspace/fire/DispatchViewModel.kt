package kz.itspace.fire

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kz.itspace.fire.data.BrigadeDto
import kz.itspace.fire.data.CallDto
import kz.itspace.fire.data.CallRequest
import kz.itspace.fire.data.CallStatusDto
import kz.itspace.fire.data.FireRepository
import kz.itspace.fire.model.title
import kotlin.time.Duration.Companion.milliseconds

class DispatchViewModel(private val repo: FireRepository = FireRepository()) : ViewModel() {

    private val _calls = MutableStateFlow<UiState<List<CallDto>>>(UiState.Loading)
    val calls: StateFlow<UiState<List<CallDto>>> = _calls.asStateFlow()

    private val _brigades = MutableStateFlow<List<BrigadeDto>>(emptyList())
    val brigades: StateFlow<List<BrigadeDto>> = _brigades.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    val now: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000.milliseconds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    init {
        refresh()
    }

    fun refresh() {
        if (_calls.value is UiState.Error) _calls.value = UiState.Loading
        viewModelScope.launch {
            _refreshing.value = true
            try {
                _brigades.value = repo.brigades()
                _calls.value = UiState.Success(repo.calls())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_calls.value is UiState.Success) _messages.send("Не удалось обновить: ${e.reason()}")
                else _calls.value = UiState.Error(e.reason())
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun add(address: String, phone: String, description: String, onCreated: (Long) -> Unit) = act("Вызов создан") {
        val call = repo.create(CallRequest(address.trim(), phone.trim().ifBlank { null }, description.trim().ifBlank { null }))
        save(call)
        onCreated(call.id)
    }

    fun edit(call: CallDto, address: String, phone: String, description: String) = act("Изменения сохранены") {
        save(repo.update(call.id, call.request(address.trim(), phone.trim().ifBlank { null }, description.trim().ifBlank { null })))
    }

    fun assign(call: CallDto, picked: List<BrigadeDto>) = act(picked.singleOrNull()?.let { "${it.title} выехала" } ?: "Выехали бригады: ${picked.size}") {
        val status = if (call.status == CallStatusDto.NEW) CallStatusDto.DISPATCHED else call.status
        save(repo.update(call.id, call.request(status = status, brigadeIds = call.brigadeIds() + picked.map { it.id })))
    }

    fun recall(call: CallDto) = act("Бригады отозваны") {
        save(repo.update(call.id, call.request(status = CallStatusDto.NEW, brigadeIds = emptySet())))
    }

    fun arrive(id: Long) = act("Бригада на месте") { save(repo.setStatus(id, CallStatusDto.ON_SCENE)) }

    fun finish(id: Long) = act("Вызов завершён") { save(repo.setStatus(id, CallStatusDto.CLOSED)) }

    fun delete(id: Long) = act("Вызов удалён") {
        repo.delete(id)
        _calls.update { state -> if (state is UiState.Success) UiState.Success(state.data.filter { it.id != id }) else state }
    }

    private fun save(call: CallDto) = _calls.update { state ->
        if (state is UiState.Success) UiState.Success(state.data.filter { it.id != call.id } + call) else state
    }

    private fun act(ok: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
                _messages.send(ok)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.send("Ошибка: ${e.reason()}")
            }
        }
    }
}

private fun CallDto.brigadeIds() = brigades.map { it.id }.toSet()

private fun CallDto.request(
    address: String = this.address,
    phone: String? = callerPhone,
    description: String? = this.description,
    status: CallStatusDto = this.status,
    brigadeIds: Set<Long> = brigadeIds(),
) = CallRequest(address, phone, description, status, brigadeIds)

private fun Exception.reason() = message ?: javaClass.simpleName
