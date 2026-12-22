package com.juangarciaoro.elpalomar.data.firestore

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/*
 * Utilidades comunes para trabajar con Firestore desde los repositorios.
 */

/** Escucha un documento como Flow. */
fun DocumentReference.snapshots(): Flow<DocumentSnapshot?> = callbackFlow {
    val reg = addSnapshotListener { snap, error -> if (error != null) close(error) else trySend(snap) }
    awaitClose { reg.remove() }
}

/** Escucha una consulta como Flow, ya convertida a objetos con `mapear` (los que devuelvan null se descartan). */
fun <T : Any> Query.observar(mapear: (DocumentSnapshot) -> T?): Flow<List<T>> = callbackFlow {
    val reg = addSnapshotListener { snap: QuerySnapshot?, error ->
        if (error != null) close(error) else trySend(snap?.documents?.mapNotNull(mapear).orEmpty())
    }
    awaitClose { reg.remove() }
}

/**
 * Lanza una escritura SIN esperar a que el servidor la confirme.
 * Firestore la aplica al instante en la caché local (los listeners la ven ya) y la sube cuando haya red.
 * Esperar con await() bloquearía la UI sin conexión, p. ej. en el súper.
 */
fun Task<*>.sinEsperar(que: String) {
    addOnFailureListener { Log.w("Firestore", "Falló la escritura: $que", it) }
}

fun Timestamp?.aInstant(): Instant? = this?.let { Instant.ofEpochSecond(it.seconds, it.nanoseconds.toLong()) }

fun DocumentSnapshot.texto(campo: String): String = getString(campo).orEmpty()

fun DocumentSnapshot.entero(campo: String, defecto: Int = 0): Int = getLong(campo)?.toInt() ?: defecto

/*
 * Lectura de una vez de un documento (los widgets: hogar activo, receta de un plato).
 * Primero el servidor, con un tiempo máximo; si no hay red o tarda, lo que haya en la caché local.
 * Las escrituras pendientes de subir ya aparecen en ambos casos.
 */
private const val ESPERA_SERVIDOR_MS = 6_000L

suspend fun DocumentReference.leer(): DocumentSnapshot? =
    (withTimeoutOrNull(ESPERA_SERVIDOR_MS) { runCatching { get().await() }.getOrNull() }
        ?: runCatching { get(Source.CACHE).await() }.getOrNull())?.takeIf { it.exists() }

/** Lo mismo para una consulta (el informe del bebé, que puede pedir meses atrás). Si falla todo, lista vacía. */
suspend fun <T : Any> Query.leer(mapear: (DocumentSnapshot) -> T?): List<T> =
    (withTimeoutOrNull(ESPERA_SERVIDOR_MS * 2) { runCatching { get().await() }.getOrNull() }
        ?: runCatching { get(Source.CACHE).await() }.getOrNull())?.documents?.mapNotNull(mapear).orEmpty()
