// What the server can do is asked at start and again each time the network returns.
package io.github.saketh77.voai

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** The network, now and on each change. */
fun networkChanges(context: Context): Flow<Boolean> = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            trySend(true)
        }

        override fun onLost(network: Network) {
            trySend(false)
        }
    }
    if (manager.activeNetwork == null) trySend(false) // no callback comes while there is none
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}

/**
 * `apply` gets what is available: nothing while offline or when the server cannot be asked. If the first ask
 * fails, `remembered` holds: what the server could do before the app was last left, which iOS keeps.
 */
suspend fun watchServer(client: ServerClient, online: Flow<Boolean>, remembered: ServerStatus = ServerStatus.NOTHING, apply: suspend (ServerStatus) -> Unit) {
    var fallback = remembered
    online.distinctUntilChanged().collect { isOnline ->
        apply(
            if (!isOnline) ServerStatus.NOTHING else try {
                client.status()
            } catch (_: ServerError) {
                fallback
            },
        )
        fallback = ServerStatus.NOTHING
    }
}
