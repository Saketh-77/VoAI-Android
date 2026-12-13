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
 * Which way to move the medicine so the text fills the middle of the window (haptics D8). `null`: it is where it
 * should be. Directions are for the medicine, as the core's guidance gives them: text on the left of the window
 * means the strip should go right.
 */
fun aimDirection(box: Box): String? {
    val size = maxOf(box.w, box.h)
    if (size < 0.2) return "closer"
    if (size > 0.85) return "back"
    val across = box.x + box.w / 2 - 0.5
    val downward = box.y + box.h / 2 - 0.5 // the picture counts from the top
    if (maxOf(kotlin.math.abs(across), kotlin.math.abs(downward)) <= 0.15) return null
    if (kotlin.math.abs(across) >= kotlin.math.abs(downward)) return if (across < 0) "right" else "left"
    return if (downward < 0) "down" else "up"
}

/**
 * Whether a photo is one the person is lining up. The core also takes follow-up photos while reading (`followUp`),
 * silent re-checks on an answer screen and one after a countdown; those are taken at once.
 */
fun aimsBefore(screen: String?, followUp: Boolean): Boolean = !followUp && screen in listOf("reading", "5", "5b")
