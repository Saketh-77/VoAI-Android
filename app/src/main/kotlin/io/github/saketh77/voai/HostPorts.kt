// What the app supplies to the core: one function per function of VoAI-core's host contract.
// Values the core defines (readings, counts, requests) stay JSON text, so Kotlin cannot drift from their shapes.
package io.github.saketh77.voai

import java.util.Calendar
import java.util.GregorianCalendar
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false // the core reads a missing value and a null differently
}

/** What the screen shows (`src/contract.js` in VoAI-core). */
@Serializable
data class CoreView(
    val screen: String,
    val lang: String,
    val asked: String? = null,
    val spoken: String = "",
    val tone: String = "",
    val tiles: Tiles? = null,
    val risk: Boolean = false,
    val step: Int = 0,
    val readable: String? = null,
    val direction: String? = null,
    val cue: String? = null,
    val attempt: Int = 0,
    val attempts: Int = 0,
    val countdown: Int? = null,
    val final: Boolean = false,
    val dial: String? = null,
) {
    @Serializable
    data class Tiles(val name: String? = null, val expiry: String? = null, val expiryPrinted: String? = null, val count: String? = null)
}

/** One thing the user said. */
@Serializable
data class Utterance(val text: String, val sttLang: String? = "en-IN", val probability: Double? = 1.0)

enum class SpeechResult { END, CANCELLED, UNSPOKEN }

@Serializable
data class CloudState(val enabled: Boolean = false, val keyConfigured: Boolean = false, val online: Boolean = true)

@Serializable
data class Today(val year: Int, val month: Int, val day: Int) {
    companion object {
        fun now() = GregorianCalendar().let { Today(it[Calendar.YEAR], it[Calendar.MONTH] + 1, it[Calendar.DAY_OF_MONTH]) }
    }
}

class Unavailable : Exception()

/**
 * Every default answers "cannot": a new `HostPorts()` is a phone with no camera, voice or network.
 * A function that throws is reported to the core the way the contract allows, and the app carries on.
 * The functions that do not suspend are called on the WebView's thread and must return quickly.
 */
class HostPorts {
    var capture: suspend (options: String) -> String = { throw Unavailable() }
    /** `null` when pills cannot be counted. */
    var countTablets: (suspend () -> String)? = null
    /** The request is a `POST /api/agent` body. `null` when there is no agent. */
    var agent: (suspend (request: String) -> String?)? = null
    var say: suspend (text: String, lang: String, onStart: () -> Unit) -> SpeechResult = { _, _, _ -> SpeechResult.UNSPOKEN }
    var stopSpeaking: () -> Unit = {}
    var setSpeechLanguage: (code: String) -> Unit = {}
    var cloud: suspend (request: String) -> String = { throw Unavailable() }
    var cloudState: () -> CloudState = { CloudState() }
    /** True when a call was started. */
    var dial: (number: String) -> Boolean = { false }
    var panel: (command: String) -> Unit = {}
    /** Milliseconds, only ever rising. */
    var now: () -> Long = { System.nanoTime() / 1_000_000 }
    var sleep: suspend (ms: Long) -> Unit = { delay(it) }
    var today: () -> Today = { Today.now() }
    var onView: (CoreView) -> Unit = {}
    var log: (entry: String) -> Unit = {}
    var using: (operation: String) -> Unit = {}
    /** `null` on a device that cannot vibrate. */
    var haptic: ((name: String, count: Int?, pattern: CoreEngine.Pattern) -> Unit)? = null
    var stopHaptics: () -> Unit = {}
}
