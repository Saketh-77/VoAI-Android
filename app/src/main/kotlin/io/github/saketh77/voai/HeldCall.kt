// The core dials and then speaks. Opening the dialler at once would end the session and cut off the words,
// where iOS only lays its call prompt over the running app. So the number is held until that sentence ends.
package io.github.saketh77.voai

class HeldCall(private val dial: (String) -> Unit) {
    private var number: String? = null

    fun hold(number: String) {
        this.number = number
    }

    /** The call waiting now. A sentence takes this as it starts, so an earlier one ending releases nothing. */
    fun waiting(): String? = number

    fun release(held: String?) {
        if (held == null || held != number) return
        number = null
        dial(held)
    }

    fun drop() {
        number = null
    }
}
