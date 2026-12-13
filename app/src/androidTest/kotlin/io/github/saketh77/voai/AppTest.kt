// screens: the app as a person meets it, with the real core behind the real screens.
package io.github.saketh77.voai

import android.Manifest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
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
}
