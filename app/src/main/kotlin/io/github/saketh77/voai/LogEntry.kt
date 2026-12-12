// The core's log entries as the server's contract takes them: a time, and a flat `detail`.
package io.github.saketh77.voai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

fun logEntry(entry: String, atMs: Long): String? {
    val fields = runCatching { json.parseToJsonElement(entry) as? JsonObject }.getOrNull() ?: return null
    if ((fields["stage"] as? JsonPrimitive)?.isString != true) return null
    val result = fields.toMutableMap()
    result["at"] = JsonPrimitive(atMs)
    result.getOrPut("outcome") { JsonPrimitive("ok") }
    (fields["detail"] as? JsonObject)?.let { detail ->
        result["detail"] = JsonObject(
            detail.entries.sortedBy { it.key }.take(20).associate { (key, value) ->
                key to when {
                    value is JsonObject || value is JsonArray -> JsonPrimitive(value.toString().take(500))
                    value is JsonPrimitive && value.isString -> JsonPrimitive(value.content.take(500))
                    else -> value
                }
            },
        )
    }
    return JsonObject(result).toString()
}
