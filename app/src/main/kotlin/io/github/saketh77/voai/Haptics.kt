// Plays the core's cues on the phone's motor. It holds no pattern of its own, and is the only user of the motor.
package io.github.saketh77.voai

import android.content.Context
import android.media.AudioAttributes
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class Haptics(context: Context, private val scope: CoroutineScope) {
    @Suppress("DEPRECATION") // the newer service needs Android 12
    private val motor = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private val usage = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).build()
    private val gate = CueGate()
    private var later: Job? = null // a cue waiting for the silence after speech

    val supported get() = motor?.hasVibrator() == true

    fun play(pulses: List<CoreEngine.Pulse>) {
        if (!supported || pulses.isEmpty()) return
        val length = pulses.sumOf { it.ms + it.pauseMs }.toLong()
        val wait = gate.buzz(length, now()) ?: return
        later?.cancel()
        if (wait == 0L) return start(pulses)
        later = scope.launch {
            delay(wait)
            start(pulses)
        }
    }

    private fun start(pulses: List<CoreEngine.Pulse>) {
        // Each pulse, then its silence. A phone without strength control plays every pulse at full.
        val timings = pulses.flatMap { listOf(it.ms.toLong(), it.pauseMs.toLong()) }.toLongArray()
        val strengths = pulses.flatMap { listOf((it.strength * 255).roundToInt().coerceIn(1, 255), 0) }.toIntArray()
        // Sent as accessibility feedback, so that battery saver or muted touch vibration does not drop it.
        @Suppress("DEPRECATION") // the newer call needs Android 13
        runCatching { motor?.vibrate(VibrationEffect.createWaveform(timings, strengths, -1), usage) } // a cue that fails changes nothing that is said or shown
    }

    /** Waits until the microphone or the voice may start. */
    suspend fun quiet() {
        val wait = gate.soundWait(now())
        if (wait > 0) delay(wait)
    }

    /** The voice reports here, so nothing vibrates over it. */
    fun speech(on: Boolean) {
        if (!on) return gate.speechEnded(now())
        stop()
        gate.speechStarted()
    }

    fun stop() {
        later?.cancel()
        gate.stopped(now())
        motor?.cancel()
    }

    private fun now() = SystemClock.elapsedRealtime()
}
