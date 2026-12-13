// Guides the hand by vibration before a photo (haptics D7): tilt from the gravity sensor, position from the text found.
package io.github.saketh77.voai

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.acos
import kotlin.math.sqrt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LONGEST = 6_000L
private const val STEADY = 500L
private const val HINT = 2_500L
private const val BETWEEN = 1_500L // the least time between two spoken directions
private const val CUT_WAIT = 3_000L // a strip still cut off this long after being asked is taken as it is (haptics D9)

class AimGuide(context: Context) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    /** Degrees from lying flat with the camera facing down; `null` without a sensor. */
    private var tilt: Double? = null
    private var turn = 0

    /** Ends the aiming that is running. */
    fun cancel() {
        turn += 1
    }

    /**
     * Returns when the strip has been centred for half a second, after 6 seconds, or when cancelled. `lost` runs
     * once if no text has been found after 2.5 seconds, so the person is told what to do. `say` gets the core's
     * direction lines (haptics D8); a far strip is zoomed into first. The caller sets the zoom back after the photo.
     * `arrow` gets the way the medicine should move, for the arrow on the camera window, and `null` when it is right.
     */
    suspend fun run(camera: Camera, every: (String) -> Double?, cue: (String) -> Unit, lost: () -> Unit, say: (String) -> Unit, arrow: (String?) -> Unit = {}) = coroutineScope {
        val mine = ++turn
        (sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER))?.let { sensors.registerListener(this@AimGuide, it, SensorManager.SENSOR_DELAY_UI) }
        var current: String? = null
        // Repeats apart from the looking: a frame takes longer to read than the gap between two ticks.
        val ticker = launch {
            var played: String? = null
            var playedAt = 0L
            while (true) {
                val name = current
                if (mine == turn && name != null && (played != name || SystemClock.elapsedRealtime() - playedAt >= (every(name) ?: 600.0))) {
                    cue(name)
                    played = name
                    playedAt = SystemClock.elapsedRealtime()
                }
                delay(10)
            }
        }
        try {
            val started = SystemClock.elapsedRealtime()
            var centredSince: Long? = null
            var found = false
            var hinted = false
            var zoomed = false
            var spoken: String? = null
            var spokenAt = 0L
            var steadySaid = false
            var cutSince: Long? = null
            while (mine == turn) {
                if (SystemClock.elapsedRealtime() - started >= LONGEST) return@coroutineScope cue("stuck")
                val frame = camera.frames(1).firstOrNull() ?: break
                val box = textBox(frame)
                if (mine != turn) break
                current = aimCue(tilt, box)
                if (box != null && current != "tilted") {
                    val cut = aimCut(box)
                    // Part of the strip is outside the window: bring it in before anything else. Not fixed after
                    // asking: the photo is taken and the reading says what it saw, as before.
                    val since = cutSince
                    if (cut != null && since != null && SystemClock.elapsedRealtime() - since >= CUT_WAIT) break
                    cutSince = if (cut == null) null else since ?: SystemClock.elapsedRealtime()
                    val direction = cut ?: aimDirection(box)
                    arrow(direction)
                    if (direction == "closer" && !zoomed) {
                        // A far strip: zoom in before asking for it to be brought closer. The next frame is the zoomed one.
                        zoomed = true
                        camera.setZoom(0.4 / maxOf(box.w, box.h, 0.05))
                        delay(200)
                        continue
                    }
                    val now = SystemClock.elapsedRealtime()
                    if (direction != null && direction != spoken && (spoken == null || now - spokenAt >= BETWEEN)) {
                        say("aim.$direction")
                        spoken = direction
                        spokenAt = now
                    } else if (direction == null && spoken != null && !steadySaid) {
                        steadySaid = true // only after a direction, so the person knows they found it
                        say("aim.steady")
                    }
                }
                found = found || box != null
                if (!found && !hinted && SystemClock.elapsedRealtime() - started >= HINT) {
                    hinted = true
                    lost()
                }
                if (current == "centred") {
                    val since = centredSince ?: SystemClock.elapsedRealtime().also { centredSince = it }
                    if (SystemClock.elapsedRealtime() - since >= STEADY) break
                } else {
                    centredSince = null
                }
                delay(50)
            }
        } finally {
            arrow(null)
            ticker.cancel()
            sensors.unregisterListener(this@AimGuide)
            tilt = null
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        val all = sqrt(x * x + y * y + z * z)
        // Screen up, camera down: gravity reads along +z.
        if (all > 0) tilt = Math.toDegrees(acos((z / all).coerceIn(-1f, 1f).toDouble()))
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}
