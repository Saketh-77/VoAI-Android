// server-client, against recorded replies. No request leaves the machine.
package io.github.saketh77.voai

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val STATUS = """{"voice":true,"cloud":true,"visionFallback":true,"textReader":"google","agent":true,"health":{"google":"ok"},"something_new":7}"""

/** Answers every request from `reply`, and keeps what was asked. */
private class Stub(val reply: (Request) -> Pair<Int, String>) {
    val asked = mutableListOf<Request>()
    val http = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        synchronized(asked) { asked.add(request) }
        val (code, body) = reply(request)
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("").body(body.toResponseBody("application/json".toMediaType())).build()
    }.build()
    val client = ServerClient(ServerConfig.of("server.example", "secret-token"), http)
}

private fun failure(block: suspend () -> Unit): ServerError? = runBlocking {
    try {
        block()
        null
    } catch (error: ServerError) {
        error
    }
}

class ServerTest {
    @Test fun tokenIsSentOnEveryRouteAndTheSpeechStream() = runBlocking {
        val stub = Stub { request ->
            200 to when (request.url.encodedPath) {
                "/api/status" -> STATUS
                "/api/tts" -> """{"audio":"UklGRg=="}"""
                else -> """{"say":"hello","pages":[]}"""
            }
        }
        stub.client.status()
        stub.client.agent("""{"mode":"decide","lang":"en"}""")
        assertEquals("RIFF", String(stub.client.speech("hello", "en")))
        stub.client.readText(listOf(byteArrayOf(1)))
        stub.client.findPills(byteArrayOf(1))
        stub.client.cloud("{}")
        stub.client.log(listOf("""{"at":1,"stage":"label","outcome":"ok"}"""))
        assertEquals(
            listOf("/api/status", "/api/agent", "/api/tts", "/api/ocr", "/api/vision/fallback", "/api/cloud", "/api/log"),
            stub.asked.map { it.url.encodedPath },
        )
        assertTrue(stub.asked.all { it.url.isHttps && it.header("Authorization") == "Bearer secret-token" })
        val socket = stub.client.speechStream("te-IN").request
        assertEquals("https://server.example/ws/stt?language_code=te-IN", socket.url.toString()) // OkHttp's form of wss
        assertEquals("Bearer secret-token", socket.header("Authorization"))
    }

    @Test fun unknownFieldsAndEventsAreIgnored() = runBlocking {
        assertEquals(ServerStatus(voice = true, agent = true, cloud = true, visionFallback = true, textReader = "google"), Stub { 200 to STATUS }.client.status())
        assertNull(SpeechEvent.parse("""{"event":"something.new","x":1}"""))
        assertNull(SpeechEvent.parse("not json"))
        assertEquals(SpeechEvent.Begin, SpeechEvent.parse("""{"event":"session.begin","extra":true}"""))
        assertEquals(
            SpeechEvent.Final("hi", "te-IN", 0.9),
            SpeechEvent.parse("""{"event":"transcript.final","text":"hi","language":"hi-IN","base_language":"te-IN","language_confidence":0.9}"""),
        )
        assertEquals(SpeechEvent.Error("key_not_set", true), SpeechEvent.parse("""{"event":"error","code":"key_not_set","is_fatal":true,"message":"x"}"""))
        assertEquals("""{"event":"audio_input","audio":"AAE="}""", SpeechStream.message(byteArrayOf(0, 1)))
    }

    @Test fun statusIsAskedAtStartAndWhenTheNetworkReturns() = runBlocking {
        val stub = Stub { 200 to STATUS }
        val applied = mutableListOf<ServerStatus>()
        watchServer(stub.client, flowOf(true, true, false, true)) { applied.add(it) }
        assertEquals(listOf(true, false, true), applied.map { it.agent })
        assertEquals(2, stub.asked.size)
    }

    @Test fun aFailedAskOnComingBackKeepsWhatWasKnown() = runBlocking {
        val known = ServerStatus(voice = true, agent = true, cloud = true, visionFallback = true, textReader = "google")
        val applied = mutableListOf<ServerStatus>()
        watchServer(Stub { 500 to "" }.client, flowOf(true, false, true), known, emptyList()) { applied.add(it) }
        // Only the first ask falls back on it: after the network has been away, nothing is assumed.
        assertEquals(listOf(known, ServerStatus.NOTHING, ServerStatus.NOTHING), applied)
    }

    @Test fun aServerMissedAtStartIsAskedAgain() = runBlocking {
        var asked = 0
        val stub = Stub { if (++asked < 3) 500 to "" else 200 to STATUS }
        val applied = mutableListOf<ServerStatus>()
        watchServer(stub.client, flowOf(true), waits = listOf(1L, 1L, 1L)) { applied.add(it) }
        assertEquals(listOf(false, true), applied.map { it.voice })
        assertEquals(3, asked)
    }

    @Test fun failuresAreToldApart() {
        fun speaking(code: Int, body: String) = failure { Stub { code to body }.client.speech("hi", "en") }
        assertTrue(speaking(401, "") is ServerError.Refused)
        assertTrue(speaking(500, "") is ServerError.Unreachable)
        assertEquals("rate_limited", (speaking(200, """{"error":"rate_limited"}""") as ServerError.Reported).code)
        assertTrue(speaking(200, "not json") is ServerError.Unreachable)
    }

    @Test fun aReplyMayTakeAsLongAsTheContractAllows() = runBlocking {
        var patience = 0
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            patience = chain.readTimeoutMillis()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("").body("{}".toResponseBody(null)).build()
        }.build()
        ServerClient(ServerConfig.of("server.example", "t"), http).cloud("{}")
        assertTrue("$patience ms", patience >= 30_000)
    }

    @Test fun aSlowCallIsGivenUpAfterItsWaitingTime() {
        val stub = Stub {
            Thread.sleep(8000)
            200 to "{}"
        }
        val started = System.nanoTime()
        assertTrue(failure { stub.client.agent("""{"mode":"decide"}""") } is ServerError.Unreachable)
        val waited = (System.nanoTime() - started) / 1_000_000
        assertTrue("$waited ms", waited in 4500..7000)
    }

    @Test fun withoutATokenNothingIsCalled() {
        assertNull(ServerConfig.of("server.example", ""))
        assertNull(ServerConfig.of("", "token"))
        val http = OkHttpClient.Builder().addInterceptor { throw AssertionError("a call was made") }.build()
        assertTrue(failure { ServerClient(null, http).status() } is ServerError.NotSetUp)
    }
}
