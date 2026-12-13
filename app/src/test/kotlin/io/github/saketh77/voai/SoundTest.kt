// voice: who is speaking, and where the sound goes.
package io.github.saketh77.voai

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundTest {
    @Test fun theScreenReadersSpeechIsToldFromItsChimesAndFromMusic() {
        assertTrue(isScreenReader(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, AudioAttributes.CONTENT_TYPE_SPEECH))
        assertTrue(isScreenReader(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, AudioAttributes.CONTENT_TYPE_UNKNOWN))
        assertFalse(isScreenReader(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, AudioAttributes.CONTENT_TYPE_SONIFICATION))
        assertFalse(isScreenReader(AudioAttributes.USAGE_MEDIA, AudioAttributes.CONTENT_TYPE_SPEECH))
    }

    @Test fun itIsHeardUntilShortlyAfterItStopsAndNeverForEver() {
        var now = 1000L
        val reader = ReaderVoice { now }
        assertFalse(reader.heard())
        reader.set(true)
        assertTrue(reader.heard())
        now += 5000
        reader.set(false)
        now += 500
        assertTrue(reader.heard())
        now += 500
        assertFalse(reader.heard())
        reader.set(true)
        now += 61_000
        assertFalse(reader.heard())
    }

    @Test fun headphonesKeepWhatIsSaidFromTheMicrophone() {
        assertTrue(inEars(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_WIRED_HEADPHONES)))
        assertTrue(inEars(listOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)))
        assertFalse(inEars(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)))
    }
}
