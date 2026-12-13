// Which aim cue the sensors ask for (haptics D3, D5, D6). The names are the core's.
package io.github.saketh77.voai

/** A box in the picture, 0 to 1. */
data class Box(val x: Double, val y: Double, val w: Double, val h: Double)

/** `tilt`: degrees from lying flat, facing down. `box`: where the printed text is. `null`: nothing to feel. */
fun aimCue(tilt: Double?, box: Box?): String? {
    // Past 45° the phone is held upright over a strip in the hand, which is not a fault.
    if (tilt != null && tilt > 15 && tilt <= 45) return "tilted"
    if (box == null) return null
    val size = maxOf(box.w, box.h)
    // shortcut: first guesses for the limits, copied from iOS; tune on the phone.
    if (size < 0.2 || size > 0.85) return "distance"
    if (kotlin.math.abs(box.x + box.w / 2 - 0.5) > 0.15 || kotlin.math.abs(box.y + box.h / 2 - 0.5) > 0.15) return "move"
    return "centred"
}

/**
 * Whether a photo is one the person is lining up. The core also takes follow-up photos while reading (`followUp`),
 * silent re-checks on an answer screen and one after a countdown; those are taken at once.
 */
fun aimsBefore(screen: String?, followUp: Boolean): Boolean = !followUp && screen in listOf("reading", "5", "5b")
