package io.github.saketh77.voai

import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val READ = "io.github.saketh77.voai.READ"

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()
    private var answer: CompletableDeferred<Boolean>? = null
    private val asking = Mutex() // Android shows one permission question at a time
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { answer?.complete(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge() // bar icons that follow the light or dark screen
        super.onCreate(savedInstanceState)
        model.allowed = { name ->
            asking.withLock {
                if (checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED) return@withLock true
                model.explain(name)
                val reply = CompletableDeferred<Boolean>()
                answer = reply
                permission.launch(name)
                reply.await()
            }
        }
        model.openDialler = ::startActivity
        setContent {
            // The volume keys set how loud the replies are, which in a Bluetooth headset is the call's loudness.
            SideEffect { volumeControlStream = if (model.onHeadset) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC }
            VoAIScreen(model)
        }
        if (savedInstanceState == null) take(intent)
    }

    override fun onStart() {
        super.onStart()
        model.appear(this)
    }

    override fun onStop() {
        model.leave()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        model.dialling = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        if (intent.action == READ) model.read()
    }
}
