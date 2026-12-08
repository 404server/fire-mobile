package kz.itspace.fire.data.remote

import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kz.itspace.fire.BuildConfig
import kz.itspace.fire.model.CallStatus
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

// События сервера (см. fire-system: CallSocketHandler, BrigadeSocketHandler).

/** /ws/calls: {"type":"SAVED","id":1,"call":{...}} или {"type":"DELETED","id":1}. */
data class CallEventDto(val type: String, val id: Long, val call: CallDto?)

/** /ws/brigades: {"type":"BRIGADES","busy":[{"brigadeId":1,"callId":5,"status":"DISPATCHED"}]}. */
data class BrigadesEventDto(val type: String, val busy: List<BusyDto>)

data class BusyDto(val brigadeId: Long, val callId: Long, val status: CallStatus)

sealed interface SocketMessage {
    data object Open : SocketMessage
    data class Text(val json: String) : SocketMessage
}

class Sockets(http: OkHttpClient) {

    // У WebSocket нет таймаута чтения: живость соединения проверяют ping-кадры.
    private val client = http.newBuilder()
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val base = BuildConfig.API_URL.replaceFirst("http", "ws")

    val gson = Gson()

    /** Одно подключение. Токен добавляет тот же интерцептор, что и для REST. */
    fun open(path: String): Flow<SocketMessage> = callbackFlow {
        val socket = client.newWebSocket(Request.Builder().url(base + path).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                trySend(SocketMessage.Open)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                trySend(SocketMessage.Text(text))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                close(t)
            }
        })
        awaitClose { socket.cancel() }
    }

    /**
     * Держит подключение, пока жива корутина: после обрыва переподключается
     * с паузой 1, 2, 4 … 30 секунд. [onState] сообщает, есть ли сейчас живое соединение.
     */
    suspend fun keep(path: String, onState: (Boolean) -> Unit, handle: suspend (SocketMessage) -> Unit): Nothing {
        var attempt = 0
        try {
            while (true) {
                try {
                    open(path).collect {
                        if (it is SocketMessage.Open) {
                            attempt = 0
                            onState(true)
                        }
                        handle(it)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // обрыв или сервер недоступен — переподключимся ниже
                }
                onState(false)
                delay((1L shl attempt.coerceAtMost(5)).coerceAtMost(30).seconds)
                attempt++
            }
        } finally {
            onState(false)
        }
    }
}
