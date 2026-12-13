// One screen per screen of the core's View. Every fact and sentence comes from the View or the core's screen text.
package io.github.saketh77.voai

import androidx.activity.compose.BackHandler
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView

// docs/design/voai/tokens.css in voice-for-eyes
private val Accent = Color(0xFF5B5BD6)
private val Warning = Color(0xFFB45309)
private val Round = RoundedCornerShape(20.dp)

/** The whole app. */
@Composable
fun VoAIScreen(model: AppModel) {
    val colours = if (isSystemInDarkTheme()) darkColorScheme(primary = Accent, onPrimary = Color.White) else lightColorScheme(primary = Accent)
    val window = LocalView.current
    LaunchedEffect(model.keepAwake) { window.keepScreenOn = model.keepAwake }
    MaterialTheme(colorScheme = colours) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().padding(16.dp).pointerInput(Unit) { detectTapGestures { model.wake() } }
                    // TalkBack's double tap is not a touch: offer it the same, only while muted.
                    .then(if (model.resting) Modifier.semantics { onClick { model.wake(); true } } else Modifier),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (model.failed) {
                    // The core could not start, so it has no words of its own to give.
                    Text(stringResource(R.string.load_failed), Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, style = MaterialTheme.typography.titleLarge)
                } else {
                    Content(model)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Content(model: AppModel) {
    val view = model.view
    val name = view?.screen ?: "1"
    fun text(key: String, values: Map<String, String> = emptyMap()) =
        values.entries.fold(model.strings[key].orEmpty()) { result, (placeholder, value) -> result.replace("{$placeholder}", value) }

    // Android's back button and gesture go back inside the app, as its own back button does; from home they leave.
    BackHandler(enabled = name != "1") { model.command("back") }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("VoAI", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (name != "1") {
            HeaderIcon(R.drawable.ic_back, text("back")) { model.command("back") }
            HeaderIcon(R.drawable.ic_home, text("startOver")) { model.command("start over") }
        }
        HeaderIcon(R.drawable.ic_settings, text("settings")) { model.command("open settings") }
    }
    if (name in listOf("1", "reading", "5", "5b", "5c")) CameraPane(model.camera, text("cameraLabel"), model.aimArrow)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        model.notices.sorted().forEach { key -> Note(text(key)) }
        Body(model, view, name, ::text)
    }
    if (model.partial.isNotEmpty()) Text(model.partial, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Body(model: AppModel, view: CoreView?, name: String, text: (String, Map<String, String>) -> String) {
    fun t(key: String) = text(key, emptyMap())
    // While counting, the title names what is asked for.
    val requestTitle = mapOf(
        "show_strip" to "stripTitle", "one_strip" to "oneStripTitle", "show_print" to "printTitle",
        "count_clear_side" to "clearSideTitle", "count_steady" to "steadyTitle",
    )[view?.cue]?.let(::t)

    @Composable
    fun Asked() {
        view?.asked?.let { Text(text("youAsked", mapOf("text" to it)), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }

    @Composable
    fun Tiles() {
        val tiles = view?.tiles ?: return
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(t("nameTile"), tiles.name ?: t("notRead"))
            Tile(t("expiryTile"), listOfNotNull(tiles.expiry, tiles.expiryPrinted).joinToString(" · ").ifEmpty { t("notRead") })
            Tile(t("countTile"), tiles.count ?: t("notCounted"))
        }
    }

    @Composable
    fun Risk() {
        if (view?.risk != true) return
        Card(t("riskQuestion"))
        BigButton(t("yes")) { model.command("yes") }
        BigButton(t("noRepeat"), filled = false) { model.command("no") }
    }

    @Composable
    fun Microphone() {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val label = t("micLabel")
            IconButton(model::microphone, Modifier.size(140.dp).background(Accent.copy(alpha = 0.15f), CircleShape)) {
                Icon(painterResource(if (model.listening) R.drawable.ic_mic else R.drawable.ic_mic_outline), label, Modifier.size(56.dp), tint = if (model.listening) Accent else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(t(if (model.resting) "muted" else "waiting"), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }

    when (name) {
        "1" -> Microphone()
        "1b" -> {
            Card("${t("finishTitle")}\n${t("finishBody")}")
            Microphone()
        }
        "reading" -> {
            Heading(t("reading"))
            Card(t("readingHint"))
        }
        "2" -> {
            Heading(t("heardTitle"))
            Card(view?.spoken.orEmpty())
            Tiles()
            Microphone()
        }
        "3" -> {
            Asked()
            Card(view?.spoken.orEmpty())
            Tiles()
            if (view?.tiles != null) Text(t("labelNote"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Risk()
        }
        "4" -> {
            val emergency = view?.tone == "emergency"
            Asked()
            Column(Modifier.fillMaxWidth().border(4.dp, Warning, Round).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.semantics(mergeDescendants = true) { heading() }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_warning), null, Modifier.padding(end = 8.dp).size(32.dp), tint = Warning)
                    Text(t(if (emergency) "emergencyLabel" else "expiredLabel"), color = Warning, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                Text(view?.spoken.orEmpty(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            view?.dial?.let { number -> BigButton(t("call108")) { model.call(number) } }
            if (!emergency) Text(t("expiredNote"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Tiles()
            Risk()
        }
        "5", "5b" -> {
            Heading(requestTitle ?: t(if (view?.final == true) "checkTitle" else if (name == "5") "cantReadTitle" else "anotherSideTitle"))
            Card(view?.spoken.orEmpty())
            if (requestTitle == null && view?.final != true) {
                if (view != null && name == "5b") Text(text("attemptOf", mapOf("n" to "${view.attempt}", "max" to "${view.attempts}")))
                BigButton(t("takePhoto")) { model.command("take photo") }
                BigButton(t("comeBackLater"), filled = false) { model.command("later") }
            }
        }
        "5c" -> {
            Heading(t("holdStillTitle"))
            Card(view?.spoken.orEmpty())
            view?.countdown?.let { Text("$it", Modifier.fillMaxWidth(), fontSize = 72.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
            Card(t("photoHint"))
        }
        "5d" -> {
            Card("${view?.spoken.orEmpty()}\n${t("pausedBody")}")
            BigButton(t("continue")) { model.command("continue") }
            BigButton(t("startOver"), filled = false) { model.command("start over") }
        }
        "6" -> {
            val speed = model.settings.speechRate
            Card("${t("speed")}: ${speed.toString().removeSuffix(".0")}×")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton(t("slower"), Modifier.weight(1f), filled = false) { model.change { it.copy(speechRate = maxOf(0.5, speed - 0.25)) } }
                BigButton(t("faster"), Modifier.weight(1f), filled = false) { model.change { it.copy(speechRate = minOf(1.5, speed + 0.25)) } }
            }
            BigButton(t("hearSample"), filled = false) { model.hearSample() }
            Toggle(t("cloudHelp"), t("cloudHint"), model.settings.cloudHelp) { on -> model.change { it.copy(cloudHelp = on) } }
            Toggle(t("torchAtStart"), t("torchHint"), model.settings.torchAtStart) { on -> model.change { it.copy(torchAtStart = on) } }
        }
        else -> Card(view?.spoken.orEmpty())
    }
}

@Composable
private fun CameraPane(camera: Camera, label: String, arrow: String?) = androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
    AndroidView(
        factory = { context ->
            PreviewView(context).also {
                it.implementationMode = PreviewView.ImplementationMode.COMPATIBLE // so the corners can be rounded
                camera.show(it.surfaceProvider)
            }
        },
        onRelease = { camera.show(null) },
        modifier = Modifier.fillMaxWidth().height(240.dp).clip(Round).semantics { contentDescription = label },
    )
    // The way the medicine should move while aiming (haptics D9). The voice says the same, so readers skip it.
    val symbol = mapOf("left" to "←", "right" to "→", "up" to "↑", "down" to "↓", "closer" to "⤢", "back" to "⤡")[arrow]
    if (symbol != null) {
        Text(
            symbol,
            Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape).padding(horizontal = 24.dp).clearAndSetSemantics {},
            color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun HeaderIcon(icon: Int, label: String, action: () -> Unit) {
    IconButton(action, Modifier.size(56.dp)) { Icon(painterResource(icon), label, Modifier.size(28.dp)) }
}

@Composable
private fun BigButton(title: String, modifier: Modifier = Modifier.fillMaxWidth(), filled: Boolean = true, action: () -> Unit) {
    val label = @Composable { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
    if (filled) {
        Button(action, modifier.heightIn(min = 56.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)) { label() }
    } else {
        OutlinedButton(action, modifier.heightIn(min = 56.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) { label() }
    }
}

@Composable
private fun Heading(title: String) {
    Text(title, Modifier.fillMaxWidth().semantics { heading() }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
}

@Composable
private fun Card(body: String) {
    Text(body, Modifier.fillMaxWidth().background(Accent.copy(alpha = 0.1f), Round).padding(16.dp), style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun Note(body: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_info), null, Modifier.padding(end = 8.dp).size(20.dp))
        Text(body)
    }
}

@Composable
private fun Tile(title: String, value: String) {
    Column(
        Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)).padding(16.dp).semantics(mergeDescendants = true) {},
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Toggle(title: String, hint: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(on, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(hint, style = MaterialTheme.typography.bodySmall)
        }
        Switch(on, null)
    }
}
