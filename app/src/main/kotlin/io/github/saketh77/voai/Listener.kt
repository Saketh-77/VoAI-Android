// The microphone: 16 kHz sound, in pieces of about 100 ms, for the speech stream.
package io.github.saketh77.voai

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import kotlin.concurrent.thread

private const val RATE = 16_000
private const val PIECE = RATE / 10 * 2 // bytes in 100 ms

class Listener(context: Context, headsetChanged: () -> Unit) {
    @Volatile private var record: AudioRecord? = null
    private var echo: AcousticEchoCanceler? = null
    private var reader: Thread? = null
    private val audio = context.getSystemService(AudioManager::class.java)
    private var focus: AudioFocusRequest? = null
    private val headset = Headset(context, headsetChanged)

    val onHeadset get() = headset.active
    /** Headphones of any kind: the microphone cannot hear what plays in them. */
    fun inEars() = headset.inEars()
    fun inCall() = audio.mode == AudioManager.MODE_IN_CALL

    /**
     * Other apps' sound pauses while VoAI is on screen, as it does on iOS. `changed(false)` when something else,
     * such as a phone call, takes it; ducking for TalkBack or a notification is left to Android.
     */
    fun takeSound(changed: (ours: Boolean) -> Unit) {
        val request = focus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener(
                { change ->
                    if (change == AudioManager.AUDIOFOCUS_GAIN) changed(true)
                    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) changed(false)
                },
                Handler(Looper.getMainLooper()),
            )
            .build()
        focus = request
        audio.requestAudioFocus(request)
        if (!inCall()) headset.take() // a call's sound is left where it is
    }

    fun giveSound() {
        headset.give()
        focus?.let(audio::abandonAudioFocusRequest)
        focus = null
    }

    /** `audio` gets each piece and `failed` runs if the microphone stops by itself, both off the main thread. False when the microphone does not open. Permission is asked for before. */
    @SuppressLint("MissingPermission")
    fun start(failed: () -> Unit, audio: (ByteArray) -> Unit): Boolean {
        stop()
        val smallest = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (smallest <= 0) return false
        // The voice-communication source cancels the app's own voice, so the microphone can stay open while it speaks.
        val opened = runCatching {
            AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(smallest, PIECE * 4))
        }.getOrNull() ?: return false
        if (opened.state != AudioRecord.STATE_INITIALIZED || runCatching { opened.startRecording() }.isFailure) {
            opened.release()
            return false
        }
        if (AcousticEchoCanceler.isAvailable()) echo = AcousticEchoCanceler.create(opened.audioSessionId)?.apply { enabled = true }
        record = opened
        reader = thread(name = "voai.microphone") {
            val piece = ByteArray(PIECE)
            while (record === opened) {
                val length = opened.read(piece, 0, piece.size)
                if (length <= 0) break
                audio(piece.copyOf(length))
            }
            if (record === opened) failed()
        }
        return true
    }

    fun stop() {
        val closing = record ?: return
        record = null
        runCatching { closing.stop() }
        reader?.join(500)
        echo?.release()
        echo = null
        closing.release()
    }

    /** For a report of quiet replies: how loud the phone is set. */
    fun volume(): Int {
        val stream = if (onHeadset) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
        return audio.getStreamVolume(stream) * 100 / maxOf(1, audio.getStreamMaxVolume(stream))
    }
}
