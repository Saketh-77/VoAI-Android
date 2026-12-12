// The only things the app keeps between runs.
package io.github.saketh77.voai

import kotlinx.serialization.Serializable

@Serializable
data class AppSettings(
    val speechRate: Double = 1.0,
    val cloudHelp: Boolean = false, // off until the user turns it on
    val alwaysListening: Boolean = true,
    val torchAtStart: Boolean = false,
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        fun decode(stored: String?): AppSettings =
            stored?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() } ?: AppSettings()
    }
}
