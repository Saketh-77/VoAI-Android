// Speaks the core's words unchanged: the server's voice, and the phone's own when that fails. Main thread only.
package io.github.saketh77.voai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class Speaker(context: Context, private val haptics: Haptics, private val scope: CoroutineScope, private val onHeadset: () -> Boolean) {
    private val ready = CompletableDeferred<Boolean>()
    private val voice = TextToSpeech(context.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) }
    private var player: MediaPlayer? = null
    private var finished: CompletableDeferred<SpeechResult>? = null
    private var turn = 0
    private var beep: AudioTrack? = null
    private var sounding = false
    private var beepOnHeadset = false
    private var loudness = 1f

    /** What the microphone could be hearing from the speaker right now. */
    var audible = ""
        private set
    var speaking = false
        private set

    // Only call sound reaches a Bluetooth headset while its microphone is in use.
    private fun attributes(contentType: Int = AudioAttributes.CONTENT_TYPE_SPEECH) = AudioAttributes.Builder()
        .setUsage(if (onHeadset()) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
        .setContentType(contentType)
        .build()

    /** The app's voice is turned down while the screen reader talks, as VoiceOver turns it down on iOS. */
    fun duck(under: Boolean) {
        loudness = if (under) 0.3f else 1f
        runCatching { player?.setVolume(loudness, loudness) }
    }

    init {
        voice.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) = Unit
            override fun onDone(utteranceId: String) = ended(utteranceId, SpeechResult.END)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String) = ended(utteranceId, SpeechResult.UNSPOKEN)
        })
    }

    private fun ended(utterance: String, result: SpeechResult) {
        scope.launch { if (utterance == turn.toString()) finished?.complete(result) }
    }

    suspend fun say(text: String, language: String, rate: Double, server: ServerClient?, started: () -> Unit): SpeechResult {
        stop()
        val mine = ++turn
        speaking = true
        val audio = try {
            server?.speech(text, language, rate)
        } catch (_: ServerError) {
            null
        }
        if (mine != turn) return SpeechResult.CANCELLED
        haptics.quiet()
        if (mine != turn) return SpeechResult.CANCELLED
        sound(true)
        val done = CompletableDeferred<SpeechResult>()
        finished = done
        audible = text
        try {
            if (audio != null && play(audio, done) || speakHere(text, language, rate, mine)) started() else done.complete(SpeechResult.UNSPOKEN)
            return done.await()
        } finally {
            if (mine == turn) {
                sound(false)
                speaking = false
                // The tail of a reply can still be reaching the microphone for a moment.
                scope.launch {
                    delay(2500)
                    if (mine == turn) audible = ""
                }
            }
        }
    }

    private fun play(wav: ByteArray, done: CompletableDeferred<SpeechResult>): Boolean {
        val next = MediaPlayer()
        return runCatching {
            next.setAudioAttributes(attributes())
            next.setDataSource(object : MediaDataSource() {
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                    if (position >= wav.size) return -1
                    val length = minOf(size, wav.size - position.toInt())
                    wav.copyInto(buffer, offset, position.toInt(), position.toInt() + length)
                    return length
                }

                override fun getSize() = wav.size.toLong()
                override fun close() = Unit
            })
            next.setOnCompletionListener { done.complete(SpeechResult.END) }
            next.setOnErrorListener { _, _, _ -> done.complete(SpeechResult.UNSPOKEN) }
            next.prepare()
            next.setVolume(loudness, loudness)
            next.start()
            player = next
        }.onFailure { next.release() }.isSuccess
    }

    private suspend fun speakHere(text: String, language: String, rate: Double, mine: Int): Boolean {
        if (withTimeoutOrNull(3000) { ready.await() } != true || mine != turn) return false
        val locale = Locale.forLanguageTag(if (language == "od") "or-IN" else "$language-IN")
        // With no voice for this language the phone would read it in the wrong one: say it was not spoken.
        if (voice.isLanguageAvailable(locale) < TextToSpeech.LANG_AVAILABLE) return false
        voice.setLanguage(locale)
        voice.setSpeechRate(rate.toFloat())
        voice.setAudioAttributes(attributes())
        val volume = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, loudness) }
        return voice.speak(text, TextToSpeech.QUEUE_FLUSH, volume, mine.toString()) == TextToSpeech.SUCCESS
    }

    /** A soft tone, so a few seconds of reading do not feel like a freeze (the web app's `readingTone`). */
    fun tone() {
        if (beepOnHeadset != onHeadset()) {
            beep?.release()
            beep = null
            beepOnHeadset = onHeadset()
        }
        val track = beep ?: runCatching {
            val samples = ShortArray(16_000 * 12 / 100) { (sin(2 * PI * 660 * it / 16_000) * 0.04 * 32767).toInt().toShort() }
            AudioTrack.Builder()
                .setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_SONIFICATION))
                .setAudioFormat(AudioFormat.Builder().setSampleRate(16_000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
                .also { it.write(samples, 0, samples.size) }
        }.getOrNull() ?: return
        beep = track
        runCatching {
            track.stop()
            track.reloadStaticData()
            track.play()
        }
    }

    fun stop() {
        turn += 1
        speaking = false
        sound(false)
        player?.release()
        player = null
        voice.stop()
        finished?.complete(SpeechResult.CANCELLED)
        finished = null
    }

    fun close() {
        stop()
        voice.shutdown()
        beep?.release()
    }

    private fun sound(on: Boolean) {
        if (on == sounding) return
        sounding = on
        haptics.speech(on)
    }
}
