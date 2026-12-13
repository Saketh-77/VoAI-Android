// The pictures of one look at a strip. Kotlin keeps the pixels; the core decides what they say
// (readCloud, readOriented, countFrames in VoAI-core).
package io.github.saketh77.voai

import android.graphics.Bitmap
import android.graphics.Matrix
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

interface Pictures {
    val count: Int
    val width: Int
    val height: Int
    /** The server's text pages for these pictures, as a JSON array. `null`: read on the phone instead. */
    suspend fun pages(indices: List<Int>): String?
    /** Text lines read on the phone from the picture turned `turn` quarter turns clockwise, as a JSON array. */
    suspend fun lines(index: Int, turn: Int): String
    /** The server's pocket finding for one picture. `null` when it could not be asked. */
    suspend fun pills(index: Int): String?
}

/** `frames` in the order they were taken. Measuring them takes a moment: make this off the main thread. */
class Photos(frames: List<Bitmap>, private val server: ServerClient) : Pictures {
    private val images: List<Bitmap> // sharpest first
    val quality: Quality

    init {
        val grays = frames.map(::gray)
        val ranked = grays.indices.sortedByDescending { grays[it].sharpness }
        images = ranked.map { frames[it] }
        val best = ranked.firstOrNull()?.let { grays[it] }
        quality = Quality(
            sharpness = best?.sharpness ?: 0.0, contrast = best?.contrast ?: 0.0, brightness = best?.mean ?: 0.0,
            motion = if (grays.size > 1) grays.first().difference(grays.last()) else 0.0,
        )
    }

    override val count get() = images.size
    override val width get() = images.firstOrNull()?.width ?: 1
    override val height get() = images.firstOrNull()?.height ?: 1

    override suspend fun pages(indices: List<Int>): String? {
        val jpegs = withContext(Dispatchers.Default) { indices.mapNotNull { images.getOrNull(it)?.let { image -> jpeg(image, maxWidth = 2560) } } }
        if (jpegs.size != indices.size) return null
        val pages = try {
            (json.parseToJsonElement(server.readText(jpegs)).jsonObject["pages"] as? JsonArray)
        } catch (_: ServerError) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        return pages?.takeIf { it.size == jpegs.size }?.toString()
    }

    override suspend fun lines(index: Int, turn: Int): String {
        val image = images.getOrNull(index) ?: return "[]"
        val found = read(withContext(Dispatchers.Default) { turned(image, turn * 90) }) ?: return "[]"
        return JsonArray(
            found.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                JsonObject(
                    mapOf(
                        "text" to JsonPrimitive(line.text),
                        "score" to JsonPrimitive(line.confidence),
                        "box" to JsonObject(
                            mapOf("x" to JsonPrimitive(box.left), "y" to JsonPrimitive(box.top), "w" to JsonPrimitive(box.width()), "h" to JsonPrimitive(box.height())),
                        ),
                    ),
                )
            },
        ).toString()
    }

    override suspend fun pills(index: Int): String? {
        val image = images.getOrNull(index) ?: return null
        return try {
            server.findPills(withContext(Dispatchers.Default) { jpeg(image) })
        } catch (_: ServerError) {
            null
        }
    }
}

// Built into the app, so it works offline. It reads Latin and Devanagari letters.
private val recognizer by lazy { TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()) }

private suspend fun read(image: Bitmap): Text? = suspendCancellableCoroutine { done ->
    recognizer.process(InputImage.fromBitmap(image, 0)).addOnCompleteListener { done.resume(if (it.isSuccessful) it.result else null) }
}

/** The smallest box round all the text in the picture, 0 to 1. */
suspend fun textBox(image: Bitmap): Box? {
    val boxes = read(image)?.textBlocks?.mapNotNull { it.boundingBox }.orEmpty()
    if (boxes.isEmpty()) return null
    val left = boxes.minOf { it.left }
    val top = boxes.minOf { it.top }
    return Box(
        left.toDouble() / image.width, top.toDouble() / image.height,
        (boxes.maxOf { it.right } - left).toDouble() / image.width, (boxes.maxOf { it.bottom } - top).toDouble() / image.height,
    )
}

fun turned(image: Bitmap, degrees: Int): Bitmap =
    if (degrees % 360 == 0) image else Bitmap.createBitmap(image, 0, 0, image.width, image.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

private fun scaled(image: Bitmap, maxWidth: Int): Bitmap =
    if (image.width <= maxWidth) image else Bitmap.createScaledBitmap(image, maxWidth, maxOf(1, image.height * maxWidth / image.width), true)

fun jpeg(image: Bitmap, maxWidth: Int = Int.MAX_VALUE, quality: Int = 85): ByteArray =
    ByteArrayOutputStream().also { scaled(image, maxWidth).compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

// shortcut: measured at 960 px wide, as on iOS, while the web measures at full size; tune the core's limits on real photos.
/** How light a picture is, 0 to 255. */
fun level(image: Bitmap): Double = gray(image).mean

private fun gray(image: Bitmap): Gray {
    val small = scaled(image, 960)
    val colours = IntArray(small.width * small.height)
    small.getPixels(colours, 0, small.width, 0, 0, small.width, small.height)
    val pixels = ByteArray(colours.size) {
        val c = colours[it]
        ((299 * ((c shr 16) and 255) + 587 * ((c shr 8) and 255) + 114 * (c and 255)) / 1000).toByte()
    }
    return Gray(pixels, small.width, small.height)
}
