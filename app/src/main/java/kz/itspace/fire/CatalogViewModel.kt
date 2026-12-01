package kz.itspace.fire

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kz.itspace.fire.data.BrigadeDto
import kz.itspace.fire.data.FireRepository
import kz.itspace.fire.data.StationDto
import kz.itspace.fire.data.TruckDto

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class CatalogViewModel(private val repo: FireRepository = FireRepository()) : ViewModel() {

    private val _brigades = MutableStateFlow<UiState<List<BrigadeDto>>>(UiState.Loading)
    val brigades: StateFlow<UiState<List<BrigadeDto>>> = _brigades.asStateFlow()

    private val _stations = MutableStateFlow<UiState<List<StationDto>>>(UiState.Loading)
    val stations: StateFlow<UiState<List<StationDto>>> = _stations.asStateFlow()

    private val _trucks = MutableStateFlow<UiState<List<TruckDto>>>(UiState.Loading)
    val trucks: StateFlow<UiState<List<TruckDto>>> = _trucks.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        load(_brigades, repo::brigades)
        load(_stations, repo::stations)
        load(_trucks, repo::trucks)
    }

    private fun <T> load(target: MutableStateFlow<UiState<T>>, request: suspend () -> T) {
        target.value = UiState.Loading
        viewModelScope.launch {
            target.value = try {
                UiState.Success(request())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UiState.Error(e.message ?: e.javaClass.simpleName)
            }
        }
    }
}
