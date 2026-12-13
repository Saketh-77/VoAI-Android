// camera-and-reading: pictures in, the core's reading out. The picture is drawn here, so no camera is needed.
package io.github.saketh77.voai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A white label with large dark text. */
private fun label(vararg lines: String): Bitmap {
    val bitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 80f
        typeface = Typeface.DEFAULT_BOLD
    }
    lines.forEachIndexed { row, text -> canvas.drawText(text, 340f, 290f + row * 150, paint) }
    return bitmap
}

@RunWith(AndroidJUnit4::class)
class ReadingTest {
    private val offline = ServerClient(null)

    @Test fun theTextIsReadOnThePhoneWhenTheServerCannot() = runBlocking {
        val picture = label("Dolo 650", "EXP 02/2027")
        val engine = engine(HostPorts())
        // Asked to use the server, which is not set up: the phone reads instead.
        val data = engine.readLabel(Photos(listOf(picture, picture), offline), useServer = true)!!
        val reading = json.parseToJsonElement(data).jsonObject.getValue("reading").jsonObject
        assertEquals(data, "DOLO 650", reading.getValue("name").jsonPrimitive.content.uppercase())
        val expiry = reading.getValue("expiry").jsonObject
        assertEquals(data, 2027 to 2, expiry.getValue("year").jsonPrimitive.int to expiry.getValue("month").jsonPrimitive.int)
        engine.end()
    }

    @Test fun picturesAreMeasured() {
        val sharp = label("Dolo 650")
        val blank = label()
        val photos = Photos(listOf(blank, sharp), offline)
        assertTrue(photos.quality.brightness > 200)
        assertTrue(photos.quality.motion > 0)
        assertTrue(photos.quality.sharpness > Photos(listOf(blank, blank), offline).quality.sharpness)
        assertTrue(jpeg(sharp, maxWidth = 640).size > 1000)
    }

    @Test fun theTextBoxSurroundsThePrint() = runBlocking {
        val box = textBox(label("Dolo 650"))!!
        assertTrue("$box", box.x in 0.15..0.4 && box.y in 0.2..0.45 && box.w in 0.15..0.6)
    }

    @Test fun pillsAreNotCountedWithoutTheServer() = runBlocking {
        val engine = engine(HostPorts())
        val data = engine.countPills(Photos(listOf(label(), label()), offline))!!
        assertTrue(data, data.contains(""""why":"unavailable""""))
        engine.end()
    }
}
