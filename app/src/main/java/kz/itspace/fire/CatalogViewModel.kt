package kz.itspace.fire

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kz.itspace.fire.data.CatalogRepository
import kz.itspace.fire.data.remote.userMessage
import kz.itspace.fire.model.Brigade
import kz.itspace.fire.model.Station
import kz.itspace.fire.model.Truck

class CatalogViewModel(private val repo: CatalogRepository = App.instance.catalog) : ViewModel() {

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    private val error = MutableStateFlow<String?>(null)

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val brigades: StateFlow<UiState<List<Brigade>>> = repo.brigades.state()
    val stations: StateFlow<UiState<List<Station>>> = repo.stations.state()
    val trucks: StateFlow<UiState<List<Truck>>> = repo.trucks.state()

    /** Какие бригады на вызовах сейчас — по сокету, обновляется в реальном времени. */
    val busy = repo.busy

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** Пока экран виден: обновить справочник из сети (в Room) и слушать статусы бригад. */
    suspend fun listen(): Nothing {
        refresh()
        repo.listenBusy { _connected.value = it }
    }

    /** Вызывается при каждом открытии экрана; без force репозиторий сам решит, нужен ли запрос. */
    fun refresh(force: Boolean = false) {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            try {
                repo.refresh(force)
                error.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = e.userMessage()
                if (stations.value is UiState.Success) _messages.send("${e.userMessage()}. Показаны сохранённые данные")
            } finally {
                _refreshing.value = false
            }
        }
    }

    private fun <T> kotlinx.coroutines.flow.Flow<List<T>>.state() =
        cachedState(this, _refreshing, error).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)
}
