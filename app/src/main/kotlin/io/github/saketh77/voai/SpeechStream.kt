// `WS /ws/stt`: microphone audio in, transcripts out.
package io.github.saketh77.voai

import java.util.Base64
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

sealed class SpeechEvent {
    data object Begin : SpeechEvent()
    data class Partial(val text: String) : SpeechEvent()
    /** One utterance, with the language and how sure the server is of it. */
    data class Final(val text: String, val language: String?, val probability: Double?) : SpeechEvent()
    /** `isFatal`: do not reconnect. */
    data class Error(val code: String, val isFatal: Boolean) : SpeechEvent()

    companion object {
        /** `null` for events this app does not know. */
        fun parse(message: String): SpeechEvent? {
            val fields = runCatching { json.parseToJsonElement(message).jsonObject }.getOrNull() ?: return null
            fun text(key: String) = fields[key]?.jsonPrimitive?.contentOrNull
            return when (text("event")) {
                "session.begin" -> Begin
                "transcript.partial" -> text("text")?.let { Partial(it) }
                "transcript.final" -> text("text")?.let {
                    Final(it, text("base_language") ?: text("language"), fields["language_confidence"]?.jsonPrimitive?.doubleOrNull)
                }
                "error" -> Error(text("code") ?: "unavailable", fields["is_fatal"]?.jsonPrimitive?.booleanOrNull ?: false)
                else -> null
            }
        }
    }
}

interface SpeechConnection {
    /** Opens the stream when collected. It completes when the server closes it or the network fails. */
    fun events(): Flow<SpeechEvent>
    /** About 100 ms of 16-bit, 16 kHz mono PCM. */
    fun send(audio: ByteArray)
    /** No more audio. */
    fun end()
}

class SpeechStream(private val http: OkHttpClient, val request: Request) : SpeechConnection {
    @Volatile private var socket: WebSocket? = null

    override fun events(): Flow<SpeechEvent> = callbackFlow {
        val opened = http.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                SpeechEvent.parse(text)?.let { trySend(it) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                channel.close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                channel.close()
            }
        })
        socket = opened
        awaitClose {
            socket = null
            opened.close(1000, null)
        }
    }.buffer(Channel.UNLIMITED)

    override fun send(audio: ByteArray) {
        socket?.send(message(audio))
    }

    override fun end() {
        socket?.send("""{"event":"end"}""")
    }

    companion object {
        fun message(audio: ByteArray) = """{"event":"audio_input","audio":"${Base64.getEncoder().encodeToString(audio)}"}"""
    }
}
