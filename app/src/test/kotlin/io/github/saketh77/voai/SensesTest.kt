// haptics, camera-and-reading and privacy-and-calls: the parts that need no phone.
package io.github.saketh77.voai

import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SensesTest {
    @Test fun noCueWhileSpeakingAndSilenceAfter() {
        val gate = CueGate()
        assertEquals(0L, gate.buzz(100, 0))
        gate.speechStarted()
        assertNull(gate.buzz(100, 500))
        gate.speechEnded(1000)
        assertEquals(100L, gate.buzz(100, 1050)) // 150 ms after speech
        assertEquals(0L, gate.buzz(100, 2000))
    }

    @Test fun soundWaitsAfterACue() {
        val gate = CueGate()
        assertEquals(0L, gate.soundWait(0))
        gate.buzz(100, 1000)
        assertEquals(220L, gate.soundWait(1000)) // the cue, then 120 ms
        assertEquals(0L, gate.soundWait(1500))
        gate.buzz(600, 2000)
        gate.stopped(2100)
        assertEquals(120L, gate.soundWait(2100))
    }

    @Test fun aimDirections() {
        assertEquals(null, aimDirection(Box(0.3, 0.4, 0.4, 0.2)))
        assertEquals("closer", aimDirection(Box(0.45, 0.45, 0.1, 0.05)))
        assertEquals("back", aimDirection(Box(0.05, 0.05, 0.9, 0.9)))
        assertEquals("right", aimDirection(Box(0.0, 0.4, 0.3, 0.2))) // text on the left: the strip goes right
        assertEquals("left", aimDirection(Box(0.6, 0.4, 0.35, 0.2)))
        assertEquals("down", aimDirection(Box(0.3, 0.05, 0.4, 0.2))) // near the top of the picture
        assertEquals("up", aimDirection(Box(0.3, 0.75, 0.4, 0.2)))
    }

    @Test fun aimCutOff() {
        assertEquals(null, aimCut(Box(0.3, 0.4, 0.4, 0.2))) // whole
        assertEquals("down", aimCut(Box(0.3, 0.0, 0.4, 0.4))) // runs off the top of the picture
        assertEquals("up", aimCut(Box(0.3, 0.7, 0.4, 0.3)))
        assertEquals("right", aimCut(Box(0.0, 0.4, 0.4, 0.2)))
        assertEquals("left", aimCut(Box(0.7, 0.4, 0.3, 0.2)))
        assertEquals("back", aimCut(Box(0.0, 0.4, 1.0, 0.2))) // off both sides
        assertEquals("move", aimCue(0.0, Box(0.3, 0.0, 0.4, 0.55))) // near the middle but cut off: not centred
    }

    @Test fun aimCues() {
        val centred = Box(0.3, 0.4, 0.4, 0.2)
        assertEquals("centred", aimCue(0.0, centred))
        assertEquals("tilted", aimCue(30.0, centred))
        assertEquals("tilted", aimCue(30.0, null))
        assertEquals("centred", aimCue(80.0, centred)) // held upright
        assertEquals("centred", aimCue(null, centred))
        assertNull(aimCue(0.0, null)) // nothing detected, nothing felt
        assertEquals("distance", aimCue(0.0, Box(0.45, 0.45, 0.1, 0.05)))
        assertEquals("distance", aimCue(0.0, Box(0.05, 0.05, 0.9, 0.9)))
        assertEquals("move", aimCue(0.0, Box(0.0, 0.4, 0.3, 0.2)))
    }

    @Test fun aimsOnlyBeforeAPhotoBeingLinedUp() {
        assertTrue(aimsBefore("reading", followUp = false))
        assertTrue(aimsBefore("5b", followUp = false))
        assertFalse(aimsBefore("reading", followUp = true)) // the core's repeat takes
        assertFalse(aimsBefore("3", followUp = false)) // a silent re-check
        assertFalse(aimsBefore("5c", followUp = false)) // after a countdown
    }

    /** The numbers VoAI-iOS measures for the same pictures, which the core's limits were tried against. */
    @Test fun pictureQualityIsMeasuredAsOnIos() {
        fun picture(shift: Int) = Gray(
            ByteArray(640 * 480) { i ->
                val x = i % 640
                val y = i / 640
                (if (((x + shift) / 7 + y / 5) % 2 == 0) 40 + y % 100 else 200).toByte()
            },
            640, 480,
        )
        val first = picture(0)
        for ((measured, ios) in listOf(first.sharpness to 12127.2, first.contrast to 59.54, first.mean to 143.91, first.difference(picture(3)) to 47.85)) {
            assertEquals(ios, measured, ios * 0.01)
        }
    }

    @Test fun aCallWaitsForTheSentenceThatFollowsIt() {
        val dialled = mutableListOf<String>()
        val call = HeldCall { dialled.add(it) }
        val earlier = call.waiting() // a sentence already being said
        call.hold("108")
        call.release(earlier) // cut off by the emergency: the dialler stays closed
        assertEquals(emptyList<String>(), dialled)
        val instructions = call.waiting()
        call.release(instructions)
        call.release(instructions)
        assertEquals(listOf("108"), dialled)
        call.hold("108")
        call.drop() // the person pressed the button, or left
        call.release("108")
        assertEquals(1, dialled.size)
    }

    @Test fun settingsAreKeptAndCloudHelpStartsOff() {
        assertFalse(AppSettings.decode(null).cloudHelp)
        val settings = AppSettings(speechRate = 1.25, cloudHelp = true)
        assertEquals(settings, AppSettings.decode(settings.encode()))
        assertEquals(AppSettings(), AppSettings.decode("broken"))
    }

    @Test fun logEntriesFitTheContract() {
        val sent = logEntry("""{"stage":"label","detail":{"name":"Dolo","expiry":{"year":2027,"month":2},"count":3}}""", 5)!!
        val entry = json.parseToJsonElement(sent).jsonObject
        assertEquals(5, entry.getValue("at").jsonPrimitive.int)
        assertEquals("ok", entry.getValue("outcome").jsonPrimitive.content)
        val detail = entry.getValue("detail").jsonObject
        assertTrue(detail.getValue("expiry").jsonPrimitive.isString)
        assertEquals(3, detail.getValue("count").jsonPrimitive.int)
        assertNull(logEntry("[]", 1))
        assertNull(logEntry("""{"detail":{}}""", 1))
    }
}
