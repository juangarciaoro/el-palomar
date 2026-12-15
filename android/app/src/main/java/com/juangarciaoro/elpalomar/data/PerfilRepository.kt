package com.juangarciaoro.elpalomar.data

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Perfil de la app (users/{uid}) junto con el nombre de su hogar activo. */
data class Perfil(
    val nombre: String?,
    val hogarId: String?,
    val hogarNombre: String?,
)

class PerfilRepository(private val db: FirebaseFirestore) {

    /** Observa users/{uid} y, encadenado, hogares/{activeHogarId}. Emite null si no hay perfil. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observar(uid: String): Flow<Perfil?> =
        db.collection("users").document(uid).snapshots()
            .flatMapLatest { user ->
                if (user == null || !user.exists()) return@flatMapLatest flowOf(null)
                val nombre = user.getString("displayName")
                val hogarId = user.getString("activeHogarId")
                if (hogarId.isNullOrBlank()) {
                    flowOf(Perfil(nombre, null, null))
                } else {
                    db.collection("hogares").document(hogarId).snapshots()
                        .map { h -> Perfil(nombre, hogarId, h?.getString("nombre")) }
                        .catch { emit(Perfil(nombre, hogarId, null)) }
                }
            }
            .catch { emit(null) }
}

/** Snapshot listener de un documento como Flow. */
internal fun DocumentReference.snapshots(): Flow<DocumentSnapshot?> = callbackFlow {
    val reg = addSnapshotListener { snap, error ->
        if (error != null) close(error) else trySend(snap)
    }
    awaitClose { reg.remove() }
}
