package kz.itspace.fire.data.remote

import android.util.Log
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

data class CallEventDto(val type: String, val id: Long, val call: CallDto?)

data class BrigadesEventDto(val type: String, val busy: List<BusyDto>)

data class BusyDto(val brigadeId: Long, val callId: Long, val status: CallStatus)

sealed interface SocketMessage {
    data object Open : SocketMessage
    data class Text(val json: String) : SocketMessage
}

class Sockets(http: OkHttpClient) {

    private val client = http.newBuilder()
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val base = BuildConfig.API_URL.replaceFirst("http", "ws")

    val gson = Gson()

    private fun log(path: String, msg: String) {
        if (BuildConfig.DEBUG) Log.d("Sockets", "$path: $msg")
    }

    fun open(path: String): Flow<SocketMessage> = callbackFlow {
        log(path, "connecting to $base$path")
        val socket = client.newWebSocket(Request.Builder().url(base + path).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                log(path, "open (${response.code})")
                trySend(SocketMessage.Open)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                log(path, "<- $text")
                trySend(SocketMessage.Text(text))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                log(path, "closing $code $reason")
                webSocket.close(1000, null)
                close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                log(path, "failure ${response?.code ?: ""} $t")
                close(t)
            }
        })
        awaitClose { socket.cancel() }
    }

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
