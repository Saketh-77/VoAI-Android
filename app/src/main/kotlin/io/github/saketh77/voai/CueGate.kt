// When a vibration may play and when sound may start, so neither covers the other (haptics). Times in ms.
package io.github.saketh77.voai

class CueGate {
    private var speaking = false
    private var spokeUntil = -1_000_000L
    private var buzzUntil = -1_000_000L

    fun speechStarted() {
        speaking = true
    }

    fun speechEnded(now: Long) {
        speaking = false
        spokeUntil = now
    }

    /** How long to wait before a cue of `length`; `null` while the app speaks, so the cue is dropped. */
    fun buzz(length: Long, now: Long): Long? {
        if (speaking) return null
        val wait = maxOf(0, spokeUntil + 150 - now)
        buzzUntil = now + wait + length
        return wait
    }

    fun stopped(now: Long) {
        buzzUntil = minOf(buzzUntil, now)
    }

    /** How long the microphone or the voice must still wait. */
    fun soundWait(now: Long): Long = maxOf(0, buzzUntil + 120 - now)
}
