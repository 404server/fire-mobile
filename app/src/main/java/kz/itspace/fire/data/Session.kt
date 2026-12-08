package kz.itspace.fire.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** JWT в SharedPreferences: сессия переживает перезапуск приложения. */
class Session(context: Context) {

    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    private val _token = MutableStateFlow(prefs.getString(KEY, null))
    val token: StateFlow<String?> = _token.asStateFlow()

    /** true, если последний выход был не по кнопке, а из-за 401 от сервера. */
    @Volatile
    var expired = false
        private set

    fun save(token: String?) {
        prefs.edit { if (token == null) remove(KEY) else putString(KEY, token) }
        expired = false
        _token.value = token
    }

    @Synchronized
    fun expire(token: String) {
        if (_token.value != token) return
        save(null)
        expired = true
    }

    private companion object {
        const val KEY = "token"
    }
}
