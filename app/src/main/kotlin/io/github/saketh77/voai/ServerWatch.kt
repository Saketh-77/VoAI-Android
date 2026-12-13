// What the server can do is asked at start and again each time the network returns.
package io.github.saketh77.voai

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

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

private val WAITS = listOf(2_000L, 4_000L, 8_000L, 16_000L, 32_000L)

/**
 * A server that could not be reached while online is asked again after each of `waits`, so that one bad moment
 * at launch does not leave the app unable to listen.
 *
 * `apply` gets what is available: nothing while offline or when the server cannot be asked. If the first ask
 * fails, `remembered` holds: what the server could do before the app was last left, which iOS keeps.
 */
suspend fun watchServer(
    client: ServerClient,
    online: Flow<Boolean>,
    remembered: ServerStatus = ServerStatus.NOTHING,
    waits: List<Long> = WAITS,
    apply: suspend (ServerStatus) -> Unit,
) = coroutineScope {
    var fallback = remembered
    var retry: Job? = null
    online.distinctUntilChanged().collect { isOnline ->
        retry?.cancel()
        var missed = false
        apply(
            if (!isOnline) ServerStatus.NOTHING else try {
                client.status()
            } catch (error: ServerError) {
                missed = error is ServerError.Unreachable
                fallback
            },
        )
        fallback = ServerStatus.NOTHING
        if (missed) {
            retry = launch {
                for (wait in waits) {
                    delay(wait)
                    val found = try { client.status() } catch (_: ServerError) { continue }
                    apply(found)
                    break
                }
            }
        }
    }
}
