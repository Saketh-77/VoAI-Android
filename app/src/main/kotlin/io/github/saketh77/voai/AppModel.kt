// Connects the core to the phone: supplies the host functions, listens, and holds what the screens show.
// It decides nothing about medicines; that is VoAI-core. Main thread only, except where noted.
package io.github.saketh77.voai

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import java.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val QUIET_MS = 120_000L // after this long unused the phone may lock, which ends the session (voice D2)
private const val CALL_MS = 30 * 60_000L // how long a session waits for the person to come back from a call (core-bridge D6)

private val APP_CUES = listOf("listening_on", "listening_off", "tilted", "move", "distance", "centred", "stuck", "captured", "working")

class AppModel(app: Application) : AndroidViewModel(app) {
    var view by mutableStateOf<CoreView?>(null)
        private set
    var strings by mutableStateOf(emptyMap<String, String>())
        private set
    /** Keys of the core's screen text to show above the screen. */
    var notices by mutableStateOf(emptySet<String>())
        private set
    var listening by mutableStateOf(false)
        private set
    /** Something else took the sound: listening stopped until it is back or the screen is tapped. */
    var resting by mutableStateOf(false)
        private set
    var partial by mutableStateOf("")
        private set
    /** While aiming, the way the medicine should move, for the arrow over the camera window (haptics D9). */
    var aimArrow by mutableStateOf<String?>(null)
        private set
    var keepAwake by mutableStateOf(false)
        private set
    /** Sound goes to a Bluetooth headset, so the volume keys set the call's loudness. */
    var onHeadset by mutableStateOf(false)
        private set
    /** The core did not start: there is nothing to say but this. */
    var failed by mutableStateOf(false)
        private set
    private val store = app.getSharedPreferences("voai", Context.MODE_PRIVATE)
    var settings by mutableStateOf(AppSettings.decode(store.getString("settings", null)))
        private set

    /** Asks the person for a permission. Set by the activity. */
    var allowed: suspend (permission: String) -> Boolean = { false }
    /** Opens the dialler over the app, in the app's own task, so that Back returns here. Set by the activity. */
    var openDialler: (Intent) -> Unit = {}

    val camera = Camera(app)
    private val server = ServerClient(ServerConfig.of(BuildConfig.SERVER_HOST, BuildConfig.APP_TOKEN))
    private val haptics = Haptics(app, viewModelScope)
    private val listener: Listener = Listener(app) { onHeadset = listener.onHeadset }
    private val speaker = Speaker(app, haptics, viewModelScope) { listener.onHeadset }
    private val screenReader = ScreenReader(app) { speaker.duck(it) }
    private val aim = AimGuide(app)
    private val light = Light(
        viewModelScope,
        brightness = { camera.frames(1).firstOrNull()?.let { frame -> withContext(Dispatchers.Default) { level(frame) } } },
        torch = camera::setTorch,
        keep = { settings.torchAtStart },
    )
    private var askedAt: Long? = null // when the person's words arrived, until the app answers aloud
    private val canCall = dialIntent("108").resolveActivity(app.packageManager) != null

    /** Everything that runs while the app is on screen. */
    private var session: CoroutineScope? = null
    private var engine: CoreEngine? = null
    private var patterns = emptyMap<String, CoreEngine.Pattern>()
    private var working: Job? = null // the cue while a label is read
    private var announcing = false // the voice is saying one of the app's own notes
    private var readingSaid = false
    private var statusKnown = false
    private var status = ServerStatus.NOTHING
    private var lastStatus = ServerStatus.NOTHING // kept when the app is left
    @Volatile private var cloudState = CloudState() // read on the WebView's thread
    private var lastHeard = now()
    private var cameraOn = false
    private var opening = false // the microphone is being opened
    private var greeted = false
    private var soundTaken = false // another app took the sound while the app was listening
    private var readRequested = false
    private val heldCall = HeldCall(::call)
    /** The dialler was just opened: leaving for it does not end the session. */
    var dialling = false
    private var away = false // the dialler or the call is in front
    private var leftAt = 0L
    private val logs = ArrayDeque<String>()

    private val link: SpeechLink = SpeechLink(
        scope = viewModelScope,
        open = { language -> try { server.speechStream(language) } catch (_: ServerError) { null } },
        heard = ::heard,
        changed = ::streamChanged,
    )

    // MARK: - coming and going

    fun appear(owner: LifecycleOwner) {
        session?.let { running ->
            if (!away) return
            // elapsedRealtime also counts the time the phone slept.
            if (SystemClock.elapsedRealtime() - leftAt < CALL_MS) return comeBack(running, owner)
            disappear()
        }
        val scope = CoroutineScope(SupervisorJob(viewModelScope.coroutineContext.job) + Dispatchers.Main.immediate)
        session = scope
        takeScreen()
        scope.launch {
            val engine = startEngine(scope, owner) ?: return@launch
            scope.launch { watchServer(server, networkChanges(getApplication()), lastStatus) { apply(it) } }
            scope.launch { holdScreenWhileUsed() }
            scope.launch { sendLogs() }
            open(owner)
            if (this@AppModel.engine === engine) readIfAsked()
        }
    }

    private fun takeScreen() {
        lastHeard = now()
        keepAwake = true
        listener.takeSound(::soundChanged)
        screenReader.watch()
    }

    private suspend fun open(owner: LifecycleOwner) {
        cameraOn = allowed(Manifest.permission.CAMERA) && camera.start(owner)
        if (cameraOn) notices -= "cameraDenied" else warn("cameraDenied")
        if (cameraOn && settings.torchAtStart) camera.setTorch(true)
        if (!resting) listen()
    }

    /** The screen is no longer in front. The dialler leaves the session waiting; anything else ends it. */
    fun leave() {
        if (!dialling || session == null) return disappear()
        away = true
        leftAt = SystemClock.elapsedRealtime()
        quieten()
    }

    private fun comeBack(running: CoroutineScope, owner: LifecycleOwner) {
        away = false
        takeScreen()
        running.launch {
            open(owner)
            readIfAsked()
        }
    }

    /** Lets go of the microphone, the voice, the motor and the camera. */
    private fun quieten() {
        stopListening()
        listener.giveSound()
        screenReader.stop()
        soundTaken = false
        speaker.stop()
        stopHaptics()
        light.forget()
        camera.stop()
        cameraOn = false
        keepAwake = false
        partial = ""
        opening = false
        announcing = false
    }

    /** A new core on the home screen, with nothing remembered. */
    private suspend fun startEngine(scope: CoroutineScope, owner: LifecycleOwner): CoreEngine? = try {
        val next = CoreEngine.start(getApplication(), ports(scope), gone = {
            // Android stopped the WebView: start the session afresh, but not behind a call.
            val wasAway = away
            disappear()
            if (!wasAway) appear(owner)
        })
        engine = next
        failed = false
        patterns = APP_CUES.associateWith { next.pattern(it) }
        strings = next.strings("en")
        next
    } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
    } catch (error: Exception) {
        failed = true
        session?.launch { speaker.say(getApplication<Application>().getString(R.string.load_failed), "en", 1.0, null) {} }
        null
    }

    /** The app has gone to the background: for the person it is closed, so the session ends. */
    fun disappear() {
        val ending = session ?: return
        session = null
        ending.cancel()
        heldCall.drop() // before the voice stops, so that a sentence cut off here dials nothing
        quieten()
        engine?.end()
        engine = null
        link.setLanguage("auto")
        away = false
        dialling = false
        resting = false
        readingSaid = false
        greeted = false
        statusKnown = false
        status = ServerStatus.NOTHING
        view = null
        notices = emptySet()
    }

    override fun onCleared() {
        disappear()
        speaker.close()
    }

    private suspend fun apply(next: ServerStatus) {
        status = next
        lastStatus = next
        statusKnown = true
        engine?.apply(next)
        updateCloudState()
        if (next.voice) {
            notices -= "voiceUnavailable"
            if (!listening && !resting) session?.launch { listen() }
        } else {
            notices += "voiceUnavailable"
        }
    }

    /** Android's permission question carries no reason of ours, so the app says it first, once (privacy-and-calls D3). */
    suspend fun explain(permission: String) {
        val key = "explained:$permission"
        if (store.getBoolean(key, false)) return
        val why = if (permission == Manifest.permission.CAMERA) R.string.why_camera else R.string.why_microphone
        // A phone voice that never reports back must not keep the question from being asked.
        withTimeoutOrNull(10_000) { speaker.say(getApplication<Application>().getString(why), "en", 1.0, null) {} }
        store.edit().putBoolean(key, true).apply()
    }

    // MARK: - what the person does

    /** A tap anywhere starts listening again. */
    fun wake() {
        lastHeard = now()
        if (session != null) listener.takeSound(::soundChanged) // it may have been taken for good
        if (!listening) session?.launch { listen() }
    }

    /** A button that stands for something said. */
    fun command(words: String) {
        lastHeard = now()
        if (resting) wake()
        hear(Utterance(words))
    }

    fun microphone() {
        if (status.voice && !listening) wake() else askDefaultQuestion()
    }

    /** The "Read my medicine" shortcut (open-by-voice D2). */
    fun read() {
        readRequested = true
        session?.launch { readIfAsked() }
    }

    fun change(edit: (AppSettings) -> AppSettings) {
        var next = edit(settings)
        // Cloud help can be switched on only when the server has its key; the core says so otherwise.
        if (next.cloudHelp && !settings.cloudHelp && !status.cloud) {
            next = next.copy(cloudHelp = false)
            session?.launch { engine?.allowCloud() }
        }
        settings = next
        store.edit().putString("settings", next.encode()).apply()
        updateCloudState()
    }

    fun hearSample() {
        session?.launch { engine?.say("settings.sample") }
    }

    /** Opens the dialler with the number; the person presses call (privacy-and-calls D2). */
    fun call(number: String) {
        heldCall.drop()
        if (!canCall) return
        dialling = true
        openDialler(dialIntent(number))
    }

    private fun dialIntent(number: String) = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))

    private fun hear(utterance: Utterance) {
        session?.launch { engine?.hear(utterance) }
    }

    private fun askDefaultQuestion() {
        val question = strings["defaultQuestion"] ?: return
        hear(Utterance(question, sttLang = "${view?.lang ?: "en"}-IN"))
    }

    /** Serves a shortcut's request once the camera is on: the same as the microphone button's question. */
    private suspend fun readIfAsked() {
        if (!cameraOn || !readRequested) return
        readRequested = false
        // A cold start asks the server what it can do; a read before the answer would not use it.
        for (i in 0 until 30) {
            if (statusKnown) break
            delay(100)
        }
        lastHeard = now()
        askDefaultQuestion()
    }

    // MARK: - listening

    private suspend fun listen() {
        val scope = session ?: return
        if (listening || opening || !status.voice || away || listener.inCall()) return
        opening = true
        try {
            if (!allowed(Manifest.permission.RECORD_AUDIO)) return warn("micDenied")
            notices -= "micDenied"
            // The cue ends, then silence, then the microphone: the motor would be heard.
            cue("listening_on")
            haptics.quiet()
            val send: (ByteArray) -> Unit = { piece ->
                // Over the screen reader's voice the stream gets silence, so its words are not taken as the person's.
                scope.launch { link.send(if (screenReader.heard() && !listener.inEars()) ByteArray(piece.size) else piece) }
            }
            // A microphone that is not ready yet, as can happen just after opening, is tried again.
            var opened = listener.start(failed = { scope.launch { rest() } }, audio = send)
            for (again in 1..3) {
                if (opened) break
                delay(500)
                if (session !== scope || away) return
                opened = listener.start(failed = { scope.launch { rest() } }, audio = send)
            }
            if (!opened) return record("""{"stage":"speech","outcome":"error","code":"mic_failed"}""")
            // For a report of quiet replies: how loud the phone is set.
            record("""{"stage":"speech","detail":{"volume":${listener.volume()},"headset":$onHeadset}}""")
            link.listen()
            listening = true
            resting = false
            lastHeard = now()
            // Said once a session, so a person who cannot see the screen knows it is ready. A shortcut's read speaks for itself.
            if (!greeted && !readRequested) scope.launch { engine?.say("app.ready") }
            greeted = true
        } finally {
            opening = false
        }
    }

    /** Listening stops until a tap. */
    private fun rest() {
        if (!listening) return
        resting = true
        stopListening()
    }

    private fun soundChanged(ours: Boolean) {
        if (!ours) {
            speaker.stop()
            soundTaken = listening
            rest()
        } else if (soundTaken) {
            soundTaken = false
            wake()
        }
    }

    private fun stopListening() {
        if (!listening) return
        listener.stop()
        link.stop()
        listening = false
        partial = ""
        cue("listening_off")
    }

    /** The stream is reopened by itself; the screen only says when it will not come back at once. */
    private fun streamChanged(state: SpeechLink.State) {
        when (state) {
            is SpeechLink.State.Listening -> {
                notices -= "voiceUnavailable"
                record("""{"stage":"speech"}""")
            }
            is SpeechLink.State.Unavailable -> {
                record("""{"stage":"speech","outcome":"error","code":${CoreEngine.quoted(state.code)}}""")
                notices += "voiceUnavailable"
                if (state.code == "key_not_set" || state.code == "invalid_subscription_key") {
                    stopListening()
                    warn("voiceUnavailable")
                }
            }
        }
    }

    private fun heard(event: SpeechEvent) {
        val scope = session ?: return
        scope.launch {
            val engine = engine ?: return@launch
            when (event) {
                is SpeechEvent.Partial -> {
                    if (engine.isEcho(event.text, speaker.audible)) return@launch
                    // The voice is not cut here: the core decides what cuts in and what waits its turn.
                    haptics.stop()
                    partial = event.text
                    lastHeard = now()
                }
                is SpeechEvent.Final -> {
                    // As the web app: an empty sentence is dropped only while the app is talking.
                    if (engine.isEcho(event.text, speaker.audible) || (speaker.speaking && event.text.isBlank())) return@launch
                    partial = ""
                    lastHeard = now()
                    askedAt = now()
                    engine.hear(Utterance(event.text, sttLang = event.language, probability = event.probability))
                }
                else -> Unit
            }
        }
    }

    /** The screen is held awake while the app is in use. Left unused, the phone may lock as usual. */
    private suspend fun holdScreenWhileUsed() {
        while (true) {
            delay(5000)
            if (speaker.speaking) lastHeard = now()
            keepAwake = now() - lastHeard < QUIET_MS
        }
    }

    private fun record(entry: String) {
        if (logs.size < 200) logEntry(entry, System.currentTimeMillis())?.let(logs::addLast)
    }

    private suspend fun sendLogs() {
        while (true) {
            delay(2000)
            server.log(List(minOf(50, logs.size)) { logs.removeFirst() })
        }
    }

    /**
     * The web page's "Reading the label…" is a status the screen reader reads out; here the app says it, so the
     * seconds of work are not silent. It never cuts a sentence off.
     */
    private fun announceReading() {
        session?.launch {
            val text = strings["reading"] ?: return@launch
            if (speaker.speaking) return@launch
            announcing = true
            say(text, view?.lang ?: "en") {}
            announcing = false
        }
    }

    /** Shows a screen sentence from the core and says it. */
    private fun warn(key: String) {
        notices += key
        val text = strings[key] ?: return
        session?.launch { say(text, view?.lang ?: "en") {} }
    }

    // MARK: - host functions

    private fun cue(name: String) {
        patterns[name]?.let { haptics.play(it.pulses) }
    }

    private fun stopHaptics() {
        aim.cancel()
        working?.cancel()
        haptics.stop()
    }

    /** Vibrates to guide the hand, then lets the photo be taken. */
    private suspend fun guideAim() {
        if (!haptics.supported || !cameraOn) return
        while (speaker.speaking) delay(100)
        aim.run(camera, every = { patterns[it]?.everyMs }, cue = ::cue, lost = { session?.launch { engine?.say("aim.hint") } }, say = { id -> session?.launch { engine?.say(id) } }, arrow = { aimArrow = it })
    }

    /** Repeats until the reading is done. */
    private fun showWorking() {
        working?.cancel()
        val every = patterns["working"]?.everyMs ?: return
        if (!haptics.supported) return
        working = session?.launch {
            while (true) {
                delay(every.toLong())
                cue("working")
            }
        }
    }

    private suspend fun say(text: String, language: String, started: () -> Unit): SpeechResult {
        if (away || listener.inCall()) return SpeechResult.CANCELLED // nothing is said into a call
        val result = speaker.say(text, language, settings.speechRate, server.takeIf { status.voice }) {
            // For the log: how long the person waited to hear something.
            askedAt?.let { record("""{"stage":"answer","durationMs":${now() - it}}""") }
            askedAt = null
            started()
        }
        if (result == SpeechResult.UNSPOKEN) notices += "noVoice" else notices -= "noVoice"
        return result
    }

    private suspend fun photos(): Photos {
        if (!cameraOn) throw Unavailable()
        val frames = camera.frames()
        if (frames.isEmpty()) throw Unavailable()
        return withContext(Dispatchers.Default) { Photos(frames, server) }
    }

    private suspend fun capture(options: String): String = light.during { read(options) }

    private suspend fun read(options: String): String {
        speaker.tone()
        lastHeard = now()
        val cloud = json.parseToJsonElement(options).jsonObject["cloud"]?.jsonPrimitive?.booleanOrNull
        try {
            val aiming = now()
            if (aimsBefore(view?.screen, followUp = cloud != null)) guideAim()
            val started = now()
            val photos = photos()
            val taken = now()
            cue("captured")
            // Said after the photo, so it does not silence the aim cues.
            if (view?.screen == "reading") {
                if (!readingSaid) announceReading()
                readingSaid = true
            } else if ((view?.screen ?: "1") !in listOf("1", "1b", "5d") && "reading" !in notices) {
                notices += "reading"
                announceReading()
            }
            showWorking()
            val useServer = cloud ?: true
            val data = engine?.readLabel(photos, useServer && status.textReader == "google") ?: throw Unavailable()
            val seen = json.parseToJsonElement(data) as? JsonObject ?: throw Unavailable()
            // Where a read spends its time, for the server's log.
            record("""{"stage":"capture","durationMs":${now() - started},"detail":{"aimMs":${started - aiming},"picturesMs":${taken - started},"readMs":${now() - taken}}}""")
            return JsonObject(seen + mapOf("quality" to json.encodeToJsonElement(Quality.serializer(), photos.quality), "frontCamera" to JsonPrimitive(false))).toString()
        } finally {
            camera.setZoom(1.0) // aiming may have zoomed in for a far strip
            working?.cancel()
            haptics.stop()
            notices -= "reading"
        }
    }

    private suspend fun cloud(request: String): String {
        val body = (json.parseToJsonElement(request) as? JsonObject)?.toMutableMap() ?: throw Unavailable()
        if ((body.remove("image") as? JsonPrimitive)?.booleanOrNull == true) {
            light.during { camera.frames(1).firstOrNull() }?.let { frame ->
                val picture = withContext(Dispatchers.Default) { jpeg(frame, maxWidth = 768, quality = 80) }
                body["imageJpeg"] = JsonPrimitive(Base64.getEncoder().encodeToString(picture))
            }
        }
        return server.cloud(JsonObject(body).toString())
    }

    private fun updateCloudState() {
        cloudState = CloudState(enabled = settings.cloudHelp, keyConfigured = status.cloud, online = status != ServerStatus.NOTHING)
    }

    /** `mine`: the session these belong to. Nothing from it reaches the screen or the speaker once it has ended. */
    private fun ports(mine: CoroutineScope) = HostPorts().also { ports ->
        // The functions that do not suspend are called on the WebView's thread; screen work goes to the main thread, in order.
        fun onMain(work: suspend () -> Unit) {
            mine.launch(Dispatchers.Main) { work() }
        }
        ports.capture = ::capture
        ports.countTablets = {
            light.during {
                val photos = photos()
                engine?.countPills(photos) ?: throw Unavailable()
            }
        }
        ports.agent = server::agent
        ports.say = { text, language, started ->
            val held = heldCall.waiting()
            try {
                say(text, language, started)
            } finally {
                heldCall.release(held)
            }
        }
        ports.stopSpeaking = { onMain { speaker.stop() } }
        ports.setSpeechLanguage = { code -> onMain { link.setLanguage(code) } }
        ports.cloud = ::cloud
        ports.cloudState = { cloudState }
        ports.dial = { number ->
            if (canCall) {
                onMain {
                    heldCall.hold(number)
                    delay(3000) // nothing was said: call anyway
                    if (!speaker.speaking) heldCall.release(number)
                }
            }
            canCall
        }
        ports.onView = { next ->
            onMain {
                val changed = next.lang != view?.lang
                if (next.screen != "reading") readingSaid = false
                view = next
                if (changed) session?.launch { engine?.strings(next.lang)?.let { strings = it } }
            }
        }
        ports.log = { entry -> onMain { record(entry) } }
        if (haptics.supported) {
            ports.haptic = { _, _, pattern ->
                onMain {
                    if (away) return@onMain
                    // A cue of the core's goes before its own sentence, which would cut off the app's note anyway.
                    if (announcing) speaker.stop()
                    haptics.play(pattern.pulses)
                }
            }
            ports.stopHaptics = { onMain { stopHaptics() } }
        }
    }

    private fun now() = System.nanoTime() / 1_000_000
}
