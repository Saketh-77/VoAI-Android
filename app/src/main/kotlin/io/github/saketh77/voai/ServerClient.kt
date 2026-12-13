// The server's API, contract version 1 (docs/api/contract.md in voice-for-eyes). Every call gives a value
// or a `ServerError` within the contract's waiting time; the caller has a fallback for each.
package io.github.saketh77.voai

import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

sealed class ServerError(message: String) : Exception(message) {
    /** Built without a host or token. */
    class NotSetUp : ServerError("not set up")
    /** 401: the token is not accepted. */
    class Refused : ServerError("refused")
    /** Offline, slow, or any other failure. */
    class Unreachable : ServerError("unavailable")
    /** The contract's `{ "error": code }`. */
    class Reported(val code: String) : ServerError(code)
}

/** Where the server is and how to sign in, from the build. `null` without either: the app then calls nothing. */
data class ServerConfig(val host: String, val token: String) {
    fun request(path: String): Request.Builder =
        Request.Builder().url("https://$host$path").header("Authorization", "Bearer $token") // only ever HTTPS and WSS

    override fun toString() = "ServerConfig($host)" // never the token

    companion object {
        fun of(host: String, token: String): ServerConfig? =
            if (host.isBlank() || token.isBlank()) null else ServerConfig(host.trim(), token.trim())
    }
}

/** What the server can do. Fields this app does not use, and ones added later, are ignored. */
@Serializable
data class ServerStatus(
    val voice: Boolean,
    val agent: Boolean,
    val cloud: Boolean,
    val visionFallback: Boolean,
    val textReader: String,
) {
    companion object {
        val NOTHING = ServerStatus(voice = false, agent = false, cloud = false, visionFallback = false, textReader = "device")
    }
}

class ServerClient(private val config: ServerConfig?, client: OkHttpClient = OkHttpClient()) {
    // OkHttp gives up after 10 s on its own; the contract's waiting times are longer and are applied per call.
    private val http = client.newBuilder().readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()

    suspend fun status(): ServerStatus = read { json.decodeFromString(ServerStatus.serializer(), send("/api/status", 10_000)) }

    /** `request` is the core's own `/api/agent` body, `mode` included. */
    suspend fun agent(request: String): String {
        val mode = runCatching { json.parseToJsonElement(request).jsonObject["mode"]?.jsonPrimitive?.content }.getOrNull()
        return send("/api/agent", if (mode == "label") 12_000 else 4_500, request)
    }

    /** The reply as WAV bytes. */
    suspend fun speech(text: String, language: String, pace: Double = 1.0): ByteArray {
        val body = JsonObject(mapOf("text" to JsonPrimitive(text.take(2500)), "lang" to JsonPrimitive(language), "pace" to JsonPrimitive(pace)))
        val reply = send("/api/tts", 10_000, body.toString())
        return read { Base64.getDecoder().decode(json.parseToJsonElement(reply).jsonObject.getValue("audio").jsonPrimitive.content) }
    }

    /** One or two JPEGs; the reply is `{ "pages": [...] }`. */
    suspend fun readText(images: List<ByteArray>): String =
        send("/api/ocr", 12_000, """{"images":[${images.joinToString(",") { CoreEngine.quoted(base64(it)) }}]}""")

    suspend fun findPills(jpeg: ByteArray): String = send("/api/vision/fallback", 15_000, """{"imageJpeg":"${base64(jpeg)}"}""")

    /** `request` is the core's cloud request, with `imageJpeg` added for a scene. */
    suspend fun cloud(request: String): String = send("/api/cloud", 30_000, request)

    /** Log entries, each a JSON object. Never pictures or audio. A lost entry is not worth an error. */
    suspend fun log(entries: List<String>) {
        if (entries.isEmpty()) return
        try {
            send("/api/log", 10_000, """{"entries":[${entries.take(50).joinToString(",")}]}""")
        } catch (_: ServerError) {
        }
    }

    fun speechStream(language: String = "auto"): SpeechStream {
        val config = config ?: throw ServerError.NotSetUp()
        // A ping notices a network that died without a word.
        return SpeechStream(http.newBuilder().pingInterval(20, TimeUnit.SECONDS).build(), config.request("/ws/stt?language_code=$language").build())
    }

    private fun base64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    private inline fun <T> read(work: () -> T): T = try {
        work()
    } catch (error: IllegalArgumentException) { // also a reply that is not the expected JSON
        throw ServerError.Unreachable()
    } catch (error: NoSuchElementException) {
        throw ServerError.Unreachable()
    }

    /** The whole call, not each pause in it, is held to the waiting time. */
    private suspend fun send(path: String, waitMs: Long, body: String? = null): String {
        val config = config ?: throw ServerError.NotSetUp()
        val request = config.request(path)
        if (body != null) request.post(body.toRequestBody("application/json".toMediaType()))
        val (code, text) = try {
            withTimeoutOrNull(waitMs) { exchange(request.build()) } ?: throw ServerError.Unreachable()
        } catch (error: IOException) {
            throw ServerError.Unreachable()
        }
        when (code) {
            200, 204 -> Unit
            401 -> throw ServerError.Refused()
            else -> throw ServerError.Unreachable()
        }
        val failure = runCatching { json.parseToJsonElement(text).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()
        if (failure != null) throw ServerError.Reported(failure)
        return text
    }

    private suspend fun exchange(request: Request): Pair<Int, String> = suspendCancellableCoroutine { done ->
        val call = http.newCall(request)
        done.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = done.resumeWithException(e)
            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use { done.resume(it.code to it.body.string()) }
                } catch (error: IOException) {
                    done.resumeWithException(error)
                }
            }
        })
    }
}
