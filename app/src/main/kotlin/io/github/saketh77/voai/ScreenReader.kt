// TalkBack's voice, told apart from the person's: Android says what kind of sound is playing, not what it says (voice D8).
package io.github.saketh77.voai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper

private const val TAIL_MS = 700L // its last words are still in the room and on the way to the server
private const val STUCK_MS = 60_000L // longer without a pause is a sound wrongly reported: listen again

/** TalkBack's chimes use the same usage and may stay reported long after they end. */
fun isScreenReader(usage: Int, contentType: Int) =
    usage == AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY && contentType != AudioAttributes.CONTENT_TYPE_SONIFICATION

/** Whether the screen reader is talking, or only just stopped. */
class ReaderVoice(private val now: () -> Long) {
    private var since = 0L
    private var ended = -TAIL_MS
    var speaking = false
        private set

    fun set(on: Boolean) {
        if (on == speaking) return
        speaking = on
        if (on) since = now() else ended = now()
    }

    fun heard() = if (speaking) now() - since < STUCK_MS else now() - ended < TAIL_MS
}

class ScreenReader(context: Context, private val changed: (speaking: Boolean) -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val voice = ReaderVoice { System.nanoTime() / 1_000_000 }
    private var watching = false
    private val watcher = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) = update(configs)
    }

    val speaking get() = voice.speaking
    fun heard() = voice.heard()

    fun watch() {
        if (watching) return
        watching = true
        audio.registerAudioPlaybackCallback(watcher, Handler(Looper.getMainLooper()))
        update(audio.activePlaybackConfigurations)
    }

    fun stop() {
        if (watching) audio.unregisterAudioPlaybackCallback(watcher)
        watching = false
        set(false)
    }

    private fun update(configs: List<AudioPlaybackConfiguration>) =
        set(configs.any { isScreenReader(it.audioAttributes.usage, it.audioAttributes.contentType) })

    private fun set(on: Boolean) {
        if (on == voice.speaking) return
        voice.set(on)
        changed(on)
    }
}
