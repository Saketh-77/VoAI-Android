// The speech stream, kept open the way the web app keeps it (web/js/io/stt.js): reopened without a sound
// when the server or the network drops it, and at once when the language changes. Main thread only.
package io.github.saketh77.voai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val HOPELESS = listOf("key_not_set", "invalid_subscription_key") // reconnecting cannot fix these

class SpeechLink(
    private val scope: CoroutineScope,
    private val open: (language: String) -> SpeechConnection?,
    private val sleep: suspend (ms: Long) -> Unit = { delay(it) },
    private val heard: (SpeechEvent) -> Unit,
    private val changed: (State) -> Unit,
) {
    sealed class State {
        data object Listening : State()
        data class Unavailable(val code: String) : State()
    }

    private var connection: SpeechConnection? = null
    private var reader: Job? = null
    private var retry: Job? = null
    private var wanted = false // false while not listening: nothing is sent
    private var blocked = false
    private var wait = 1L // seconds
    private var language = "auto" // `te-IN` and so on once a language is known

    fun listen() {
        wanted = true
        connect()
    }

    fun stop() {
        wanted = false
        close()
    }

    /** The language is fixed when a stream opens, so changing it opens a new stream. `code` is BCP-47. */
    fun setLanguage(code: String) {
        if (code == language) return
        language = code
        if (!wanted) return
        close()
        connect()
    }

    fun send(audio: ByteArray) {
        connection?.send(audio)
    }

    private fun connect() {
        retry?.cancel()
        if (!wanted || blocked || connection != null) return
        val next = open(language) ?: return
        connection = next
        reader = scope.launch {
            next.events().collect { received(it) }
            closed(next)
        }
    }

    private fun received(event: SpeechEvent) {
        when {
            event is SpeechEvent.Begin -> {
                wait = 1
                changed(State.Listening)
            }
            event is SpeechEvent.Error && event.isFatal -> {
                if (event.code in HOPELESS) blocked = true
                changed(State.Unavailable(event.code))
            }
            else -> heard(event)
        }
    }

    private fun closed(gone: SpeechConnection) {
        if (connection !== gone) return
        connection = null
        if (!wanted || blocked) return
        // The server drops a silent stream every minute; only a stream that will not come back is worth saying.
        if (wait > 1) changed(State.Unavailable("disconnected"))
        val seconds = wait
        wait = minOf(wait * 2, 15)
        retry = scope.launch {
            sleep(seconds * 1000)
            connect()
        }
    }

    private fun close() {
        retry?.cancel()
        val closing = connection ?: return
        connection = null
        closing.end()
        reader?.cancel()
    }
}
