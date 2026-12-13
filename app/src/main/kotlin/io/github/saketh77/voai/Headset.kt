// A Bluetooth headset is used when there is one, as iOS's audio session does (voice D7). Main thread only.
package io.github.saketh77.voai

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

private val TALKING = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET)

// Plain Bluetooth audio (A2DP) is left out: it is as likely a loudspeaker as headphones.
private val IN_EARS = TALKING + setOf(
    AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID,
)

fun inEars(types: List<Int>) = types.any { it in IN_EARS }

class Headset(context: Context, private val changed: () -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var watching = false
    private var asked = false // the phone was asked for call sound

    /** Sound goes to a Bluetooth headset. */
    var active = false
        private set

    private val watcher = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = route()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = route()
    }

    fun take() {
        if (!watching) audio.registerAudioDeviceCallback(watcher, Handler(Looper.getMainLooper()))
        watching = true
        route()
    }

    fun give() {
        if (watching) audio.unregisterAudioDeviceCallback(watcher)
        watching = false
        release()
        set(false)
    }

    /** What is said goes to the person's ears only. */
    fun inEars() = active || inEars(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type })

    private fun route() {
        val routed = if (Build.VERSION.SDK_INT >= 31) {
            val headset = audio.availableCommunicationDevices.firstOrNull { it.type in TALKING }
            headset != null && run {
                askForCallSound()
                audio.setCommunicationDevice(headset)
            }
        } else {
            audio.getDevices(AudioManager.GET_DEVICES_INPUTS).any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }.also {
                @Suppress("DEPRECATION")
                if (it && !asked) {
                    askForCallSound()
                    audio.startBluetoothSco()
                    audio.isBluetoothScoOn = true
                }
            }
        }
        if (!routed) release()
        set(routed)
    }

    private fun set(on: Boolean) {
        if (on == active) return
        active = on
        changed()
    }

    private fun askForCallSound() {
        asked = true
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
    }

    private fun release() {
        if (!asked) return
        asked = false
        if (Build.VERSION.SDK_INT >= 31) {
            audio.clearCommunicationDevice()
        } else {
            @Suppress("DEPRECATION")
            run {
                audio.isBluetoothScoOn = false
                audio.stopBluetoothSco()
            }
        }
        audio.mode = AudioManager.MODE_NORMAL
    }
}
