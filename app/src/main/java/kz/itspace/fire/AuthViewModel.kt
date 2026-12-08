package kz.itspace.fire

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kz.itspace.fire.data.AuthRepository
import kz.itspace.fire.data.CallRepository
import kz.itspace.fire.data.remote.userMessage
import kz.itspace.fire.model.User
import kz.itspace.fire.work.SyncWorker
import retrofit2.HttpException

data class AuthForm(val loading: Boolean = false, val error: String? = null)

class AuthViewModel(
    private val auth: AuthRepository = App.instance.auth,
    private val calls: CallRepository = App.instance.calls,
) : ViewModel() {

    val loggedIn: StateFlow<Boolean> = auth.token.map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, auth.token.value != null)

    private val _form = MutableStateFlow(AuthForm())
    val form: StateFlow<AuthForm> = _form.asStateFlow()

    private val _profile = MutableStateFlow<UiState<User>>(UiState.Loading)
    val profile: StateFlow<UiState<User>> = _profile.asStateFlow()

    /** Сессия закончилась не по кнопке «Выйти», а потому что сервер ответил 401. */
    val sessionExpired get() = auth.expired

    init {
        if (loggedIn.value) loadProfile()
    }

    fun submit(username: String, password: String, signUp: Boolean) {
        if (_form.value.loading) return
        _form.value = AuthForm(loading = true)
        viewModelScope.launch {
            _form.value = try {
                if (signUp) auth.signup(username, password) else auth.login(username, password)
                SyncWorker.schedule(App.instance)
                loadProfile()
                AuthForm()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                AuthForm(error = if (e.code() == 401) "Неверный логин или пароль" else e.userMessage())
            } catch (e: Exception) {
                AuthForm(error = e.userMessage())
            }
        }
    }

    fun loadProfile() {
        _profile.value = UiState.Loading
        viewModelScope.launch {
            _profile.value = try {
                UiState.Success(auth.me())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UiState.Error(e.userMessage())
            }
        }
    }

    fun logout() {
        SyncWorker.cancel(App.instance)
        auth.logout()
        _profile.value = UiState.Loading
        viewModelScope.launch { calls.clear() }
    }
}
