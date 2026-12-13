// Runs the released core in a WebView that is never shown. The WebView is used from the main thread only; the
// core reaches the phone through `Host`, whose functions arrive on the WebView's own thread.
package io.github.saketh77.voai

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class CoreEngine private constructor(private val web: WebView, private val ports: HostPorts) {
    data class Pulse(val ms: Double, val pauseMs: Double, val strength: Double)
    data class Pattern(val pulses: List<Pulse>, val everyMs: Double?)

    @Volatile private var ended = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val tickets = AtomicInteger()
    private val waiting = ConcurrentHashMap<Int, CompletableDeferred<String?>>()
    private val shots = ConcurrentHashMap<Int, Pictures>()

    /** The session is over: the core is destroyed and can reach nothing on the phone from now on. */
    fun end() {
        if (ended) return
        ended = true
        scope.cancel()
        waiting.values.forEach { it.complete(null) }
        shots.clear()
        // A WebView is destroyed on the main thread. (`post` on a view that is never shown would not run.)
        if (Looper.myLooper() == Looper.getMainLooper()) web.destroy() else Handler(Looper.getMainLooper()).post { web.destroy() }
    }

    /** Passes on what the user said. Returns when the core has finished with it. */
    suspend fun hear(utterance: Utterance) = run("hear", "[${json.encodeToString(Utterance.serializer(), utterance)}]")

    /** Speaks one of the core's fixed sentences, such as `settings.sample`. */
    suspend fun say(id: String) = run("say", "[${quoted(id)}]")

    /** The user switched cloud help on. */
    suspend fun allowCloud() = run("allowCloud", "[]")

    private suspend fun run(method: String, args: String) {
        ask { "voai.run($it, ${quoted(method)}, $args)" }
    }

    /** What the server can do changes while the app runs. */
    suspend fun apply(status: ServerStatus) {
        eval("voai.canCount(${status.visionFallback && ports.countTablets != null}); voai.hasAgent(${status.agent && ports.agent != null})")
    }

    /** What the pictures say, by the core's rules: `{ reading, copies }`. */
    suspend fun readLabel(pictures: Pictures, useServer: Boolean): String? =
        look("readLabel", pictures, if (useServer) "google" else "device")

    /** The pill count by the core's agreement rule. */
    suspend fun countPills(pictures: Pictures): String? = look("countPills", pictures, "")

    private suspend fun look(method: String, pictures: Pictures, reader: String): String? {
        val id = tickets.incrementAndGet()
        shots[id] = pictures
        try {
            val shot = """{"id":$id,"count":${pictures.count},"width":${pictures.width},"height":${pictures.height},"reader":${quoted(reader)}}"""
            return ask { "voai.$method($it, $shot)" }
        } finally {
            shots.remove(id)
        }
    }

    /** The screen text for a language, from the core. */
    suspend fun strings(language: String): Map<String, String> {
        val table = json.parseToJsonElement(eval("voai.strings(${quoted(language)})")) as? JsonObject ?: return emptyMap()
        return table.mapNotNull { (key, value) -> (value as? JsonPrimitive)?.takeIf { it.isString }?.let { key to it.content } }.toMap()
    }

    /** A cue's pulses and how often it repeats (`patternOf` in VoAI-core); no pulses when there is no such cue. */
    suspend fun pattern(name: String, count: Int? = null): Pattern {
        return patternOf(json.parseToJsonElement(eval("VoAICore.patternOf(${quoted(name)}, ${count ?: "null"})")) as? JsonObject)
    }

    /** Whether what the microphone heard is the app's own voice. */
    suspend fun isEcho(heard: String, speaking: String): Boolean = eval("VoAICore.isEcho(${quoted(heard)}, ${quoted(speaking)})") == "true"

    /** For tests: the value of a JavaScript expression, with `ports` in scope. */
    suspend fun evaluate(expression: String): String =
        json.decodeFromString(String.serializer(), eval("voai.evaluate(${quoted(expression)})"))

    private suspend fun ask(script: (ticket: Int) -> String): String? {
        val ticket = tickets.incrementAndGet()
        val answer = CompletableDeferred<String?>()
        waiting[ticket] = answer
        try {
            if (ended) return null
            eval(script(ticket))
            return answer.await()
        } finally {
            waiting.remove(ticket)
        }
    }

    /** The script's value as JSON text, "null" after the session has ended. */
    private suspend fun eval(script: String): String = withContext(Dispatchers.Main) {
        if (ended) "null" else suspendCancellableCoroutine { done -> web.evaluateJavascript(script) { done.resume(it ?: "null") } }
    }

    private fun answer(id: Int, reply: String?) {
        scope.launch { eval("voai.resolve($id, ${reply?.let(::quoted) ?: "null"})") }
    }

    private inner class Host {
        @JavascriptInterface
        fun get(name: String, args: String): String? {
            if (ended) return null
            fun text() = json.decodeFromString(String.serializer(), args)
            return try {
                when (name) {
                    "stopSpeaking" -> none { ports.stopSpeaking() }
                    "setSpeechLanguage" -> none { ports.setSpeechLanguage(text()) }
                    "cloudState" -> json.encodeToString(CloudState.serializer(), ports.cloudState())
                    "today" -> json.encodeToString(Today.serializer(), ports.today())
                    "now" -> ports.now().toString()
                    "dial" -> ports.dial(text()).toString()
                    "panel" -> none { ports.panel(text()) }
                    "onView" -> none { ports.onView(json.decodeFromString(CoreView.serializer(), args)) }
                    "log" -> none { ports.log(args) }
                    "using" -> none { ports.using(text()) }
                    "haptic" -> none {
                        val cue = json.parseToJsonElement(args).jsonObject
                        ports.haptic?.invoke(cue.getValue("name").jsonPrimitive.content, cue["count"]?.jsonPrimitive?.content?.toIntOrNull(), patternOf(cue))
                    }
                    "stopHaptics" -> none { ports.stopHaptics() }
                    else -> null
                }
            } catch (error: Exception) {
                // An exception thrown here would reach the core as a broken phone: report it instead.
                Log.w(TAG, "$name failed", error)
                ports.log("""{"stage":"core","outcome":"error","code":${quoted("$name: ${error.javaClass.simpleName}")}}""")
                null
            }
        }

        private inline fun none(work: () -> Unit): String? {
            work()
            return null
        }

        @JavascriptInterface
        fun call(name: String, args: String, id: Int) {
            if (ended) return // never answered: the old core stops here
            // `null` becomes the contract's answer for "could not" (bridge.js).
            scope.launch {
                val reply = try {
                    perform(name, args, id)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    // The core reads again until its time is up: a camera that fails at once must not spin it.
                    if (name == "capture") ports.sleep(500)
                    null
                }
                answer(id, reply)
            }
        }

        @JavascriptInterface
        fun done(ticket: Int, value: String?) {
            waiting[ticket]?.complete(value)
        }
    }

    private suspend fun perform(name: String, args: String, id: Int): String? = when (name) {
        "sleep" -> {
            ports.sleep(args.toDouble().toLong())
            null
        }
        "capture" -> ports.capture(args)
        "countTablets" -> ports.countTablets?.invoke()
        "agent" -> ports.agent?.invoke(args)
        "cloud" -> ports.cloud(args)
        "say" -> {
            val speech = json.parseToJsonElement(args).jsonObject
            val result = ports.say(speech.getValue("text").jsonPrimitive.content, speech.getValue("lang").jsonPrimitive.content) {
                scope.launch { eval("voai.started($id)") }
            }
            quoted(result.name.lowercase())
        }
        "pages", "lines", "pills" -> picture(name, json.parseToJsonElement(args).jsonObject)
        else -> null
    }

    private suspend fun picture(name: String, request: JsonObject): String? {
        val pictures = shots[request.getValue("shot").jsonPrimitive.int] ?: return null
        val args = request.getValue("args")
        return when (name) {
            "pages" -> pictures.pages((args as JsonArray).map { it.jsonPrimitive.int })
            "lines" -> pictures.lines(args.jsonObject.getValue("index").jsonPrimitive.int, args.jsonObject.getValue("turn").jsonPrimitive.int)
            else -> pictures.pills(args.jsonPrimitive.int)
        }
    }

    companion object {
        private const val TAG = "VoAI"

        private fun patternOf(found: JsonObject?): Pattern {
            val pulses = (found?.get("pulses") as? JsonArray).orEmpty().map { it.jsonObject }.map {
                fun number(key: String) = it.getValue(key).jsonPrimitive.content.toDouble()
                Pulse(number("ms"), number("pauseMs"), number("strength"))
            }
            return Pattern(pulses, (found?.get("everyMs") as? JsonPrimitive)?.content?.toDoubleOrNull())
        }

        /** A JSON string is also a JavaScript string. */
        fun quoted(text: String): String = JsonPrimitive(text).toString()

        /**
         * Loads the core and creates the assistant. `gone` runs if Android kills the WebView's process:
         * the session is then over and a new engine is needed.
         */
        @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
        suspend fun start(context: Context, ports: HostPorts, language: String = "en", gone: () -> Unit = {}): CoreEngine =
            withContext(Dispatchers.Main) {
                fun asset(path: String) = context.assets.open(path).bufferedReader().use { it.readText() }
                val web = WebView(context.applicationContext)
                // Only the app's own two scripts run here. Nothing is loaded from the network or from files.
                web.settings.javaScriptEnabled = true
                web.settings.blockNetworkLoads = true
                web.settings.allowFileAccess = false
                web.settings.allowContentAccess = false
                val engine = CoreEngine(web, ports)
                web.addJavascriptInterface(engine.Host(), "AndroidHost")
                try {
                    suspendCoroutine { loaded ->
                        var waiting = true
                        web.webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                if (waiting) loaded.resume(Unit)
                                waiting = false
                            }

                            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                engine.end()
                                if (waiting) loaded.resumeWithException(IllegalStateException("the WebView stopped")) else gone()
                                waiting = false
                                return true
                            }
                        }
                        web.loadDataWithBaseURL("https://voai.invalid/", "<!doctype html><title>core</title>", "text/html", "utf-8", null)
                    }
                    engine.eval(asset("vendor/voai-core.js"))
                    engine.eval(asset("bridge.js"))
                    engine.eval("voai.canCount(${ports.countTablets != null}); voai.hasAgent(${ports.agent != null}); voai.canVibrate(${ports.haptic != null}); voai.start(${quoted(language)})")
                    // A script that fails says nothing: check that the assistant is there.
                    check(engine.eval("typeof voai.strings('en')") == quoted("object")) { "the core did not load" }
                } catch (error: Throwable) {
                    engine.end() // also when the app is closed while the core is still loading
                    throw error
                }
                engine
            }
    }
}
