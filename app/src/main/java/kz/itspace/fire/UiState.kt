package kz.itspace.fire

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

fun <T> cachedState(data: Flow<List<T>>, loading: Flow<Boolean>, error: Flow<String?>): Flow<UiState<List<T>>> =
    combine(data, loading, error) { items, isLoading, message ->
        when {
            items.isNotEmpty() -> UiState.Success(items)
            isLoading -> UiState.Loading
            message != null -> UiState.Error(message)
            else -> UiState.Success(items)
        }
    }
