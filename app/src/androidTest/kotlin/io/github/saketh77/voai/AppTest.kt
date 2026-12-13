// screens: the app as a person meets it, with the real core behind the real screens.
package io.github.saketh77.voai

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule(order = 0) val permissions: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    @get:Rule(order = 1) val app = createAndroidComposeRule<MainActivity>()

    @Test fun theHomeScreenAndSettingsAreNamedByTheCore() {
        app.waitUntilAtLeastOneExists(hasContentDescription("Settings"), 20_000)
        app.onNodeWithContentDescription("Settings").performClick()
        app.waitUntilAtLeastOneExists(hasText("Speaking speed", substring = true), 10_000)
        app.onNodeWithContentDescription("Start over").performClick()
        app.waitUntilDoesNotExist(hasText("Speaking speed", substring = true), 10_000)
        // Android's own back leaves a screen of the app, not the app.
        app.onNodeWithContentDescription("Settings").performClick()
        app.waitUntilAtLeastOneExists(hasText("Speaking speed", substring = true), 10_000)
        app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }
        app.waitUntilDoesNotExist(hasText("Speaking speed", substring = true), 10_000)
        app.onNodeWithContentDescription("Settings").assertExists()
    }

    // core-bridge, "Back from a call": the real core's emergency. The dialler only shows the number; nothing is called.
    @Test fun theEmergencyCardIsStillThereAfterTheDialler() {
        app.waitUntilAtLeastOneExists(hasContentDescription("Settings"), 20_000)
        val activity = app.activity
        app.runOnUiThread { ViewModelProvider(activity)[AppModel::class.java].command("I can not breathe please help") }
        // The dialler opens once the instructions have been said.
        app.waitUntil(60_000) { activity.lifecycle.currentState == Lifecycle.State.CREATED }
        // The first Back may only close the dialler's keypad.
        for (i in 1..3) {
            Thread.sleep(2000)
            if (activity.lifecycle.currentState == Lifecycle.State.RESUMED) break
            InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
        app.waitUntil(15_000) { activity.lifecycle.currentState == Lifecycle.State.RESUMED }
        app.waitUntilAtLeastOneExists(hasText("Call 108"), 10_000)
    }

    // voice, "Screen reader's voice": Android tells the app that a screen reader's kind of sound is playing.
    @Test fun theScreenReadersSoundIsNoticed() {
        val speaking = java.util.concurrent.atomic.AtomicBoolean()
        lateinit var reader: ScreenReader
        app.runOnUiThread {
            reader = ScreenReader(app.activity) { speaking.set(it) }
            reader.watch()
        }
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val quiet = ShortArray(16_000)
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(16_000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(quiet.size * 2)
            .build()
        track.write(quiet, 0, quiet.size)
        track.setLoopPoints(0, quiet.size, -1)
        track.play()
        app.waitUntil(10_000) { speaking.get() }
        track.stop()
        app.waitUntil(10_000) { !speaking.get() }
        track.release()
        app.runOnUiThread { reader.stop() }
    }
}
