package com.juangarciaoro.elpalomar.data

import com.google.firebase.firestore.FirebaseFirestore
import com.juangarciaoro.elpalomar.data.firestore.snapshots
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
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
