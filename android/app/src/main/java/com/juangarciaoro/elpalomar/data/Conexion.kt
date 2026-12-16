package com.juangarciaoro.elpalomar.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

/**
 * `true` mientras el móvil tiene red y `false` cuando no. Solo sirve para avisar: la app
 * funciona igual sin red (Firestore guarda los cambios y los envía al volver).
 *
 * La pérdida de red se avisa tras un par de segundos, para que un cambio de wifi a datos
 * no haga parpadear el aviso; la vuelta se avisa al momento.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun estadoConexion(context: Context): Flow<Boolean> {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    return callbackFlow {
        fun conRed(): Boolean = cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(true) }
            override fun onLost(network: Network) { trySend(conRed()) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                trySend(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
            }
        }
        trySend(conRed())
        cm.registerDefaultNetworkCallback(callback)
        awaitClose { cm.unregisterNetworkCallback(callback) }
    }
        .distinctUntilChanged()
        .transformLatest { hay ->
            if (!hay) delay(2_000)
            emit(hay)
        }
}
