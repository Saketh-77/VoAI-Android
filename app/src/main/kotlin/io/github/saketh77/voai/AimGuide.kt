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
     * once if no text has been found after 2.5 seconds, so the person is told what to do.
     */
    suspend fun run(camera: Camera, every: (String) -> Double?, cue: (String) -> Unit, lost: () -> Unit) = coroutineScope {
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
            while (mine == turn) {
                if (SystemClock.elapsedRealtime() - started >= LONGEST) return@coroutineScope cue("stuck")
                val frame = camera.frames(1).firstOrNull() ?: break
                val box = textBox(frame)
                if (mine != turn) break
                current = aimCue(tilt, box)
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
