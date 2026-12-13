// camera-and-reading: the torch in dim light.
package io.github.saketh77.voai

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LightTest {
    private val switched = mutableListOf<Boolean>()
    private var level = 20.0
    private var keep = false

    private fun kotlinx.coroutines.test.TestScope.light() = Light(this, { level }, { switched.add(it) }, { keep })

    @Test fun aDimRoomIsLitBeforeThePicturesAndTheLightGoesOffAfter() = runTest {
        val light = light()
        light.during { assertEquals(listOf(true), switched) }
        advanceTimeBy(4_000)
        light.during { } // a further photo: it stays lit
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(listOf(true, false), switched)
    }

    @Test fun aBrightRoomIsLeftAlone() = runTest {
        level = 120.0
        light().during { }
        advanceTimeBy(10_000)
        assertEquals(emptyList<Boolean>(), switched)
    }

    @Test fun aLightAskedForAtStartStaysOn() = runTest {
        keep = true
        light().during { }
        advanceTimeBy(10_000)
        assertEquals(listOf(true), switched)
    }
}
