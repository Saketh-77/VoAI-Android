// How good a grey picture is, enough to tell a sharp, lit one from a poor one.
package io.github.saketh77.voai

import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/** How good the pictures are, in the core's shape. */
@Serializable
data class Quality(val sharpness: Double, val contrast: Double, val brightness: Double, val motion: Double)

/** `pixels` are grey values, 0 to 255, row by row. */
class Gray(val pixels: ByteArray, width: Int, height: Int) {
    val mean: Double
    val contrast: Double
    val sharpness: Double

    init {
        val (average, deviation) = spread(pixels.size) { (pixels[it].toInt() and 255).toDouble() }
        mean = average
        contrast = deviation
        sharpness = if (width > 2 && height > 2) {
            // Neighbours minus four times the pixel; the outermost row and column stay zero.
            val edges = DoubleArray(pixels.size)
            for (y in 1 until height - 1) for (x in 1 until width - 1) {
                val i = y * width + x
                edges[i] = ((pixels[i - 1].toInt() and 255) + (pixels[i + 1].toInt() and 255) +
                    (pixels[i - width].toInt() and 255) + (pixels[i + width].toInt() and 255) - 4 * (pixels[i].toInt() and 255)).toDouble()
            }
            val edge = spread(edges.size) { edges[it] }.second
            edge * edge
        } else {
            0.0
        }
    }

    /** Mean difference between two pictures of one size. */
    fun difference(other: Gray): Double {
        if (pixels.size != other.pixels.size || pixels.isEmpty()) return 0.0
        var sum = 0L
        for (i in pixels.indices) sum += abs((pixels[i].toInt() and 255) - (other.pixels[i].toInt() and 255))
        return sum.toDouble() / pixels.size
    }

    /** Mean and standard deviation. */
    private inline fun spread(count: Int, value: (Int) -> Double): Pair<Double, Double> {
        if (count == 0) return 0.0 to 0.0
        var sum = 0.0
        var squares = 0.0
        for (i in 0 until count) {
            val v = value(i)
            sum += v
            squares += v * v
        }
        val mean = sum / count
        return mean to sqrt(maxOf(0.0, squares / count - mean * mean))
    }
}
