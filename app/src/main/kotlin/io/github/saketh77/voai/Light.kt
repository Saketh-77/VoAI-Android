// The torch, on while a picture is being taken in a dim room (camera-and-reading D4). Main thread only.
package io.github.saketh77.voai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DIM = 60.0 // mean brightness, 0 to 255; the core calls 35 and under dark
private const val SETTLE_MS = 400L // the camera's exposure follows the new light
private const val LINGER_MS = 5_000L // the core often takes a further photo at once: no flicker between them

/** `keep`: the torch was asked for at start, so it is left on. */
class Light(
    private val scope: CoroutineScope,
    private val brightness: suspend () -> Double?,
    private val torch: (Boolean) -> Unit,
    private val keep: () -> Boolean,
) {
    private var lit = false
    private var users = 0
    private var off: Job? = null

    /** Lights the room if it is dim, before `work` takes its pictures. */
    suspend fun <T> during(work: suspend () -> T): T {
        off?.cancel()
        users += 1
        try {
            if (!lit && (brightness() ?: DIM) < DIM) {
                lit = true
                torch(true)
                delay(SETTLE_MS)
            }
            return work()
        } finally {
            users -= 1
            if (users == 0 && lit) {
                off = scope.launch {
                    delay(LINGER_MS)
                    lit = false
                    if (!keep()) torch(false)
                }
            }
        }
    }

    /** The camera has stopped, and its torch with it. */
    fun forget() {
        off?.cancel()
        lit = false
    }
}
