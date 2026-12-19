package com.juangarciaoro.elpalomar.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.juangarciaoro.elpalomar.data.firestore.sinEsperar
import com.juangarciaoro.elpalomar.data.firestore.snapshots
import com.juangarciaoro.elpalomar.data.modelo.ConfigBebe
import com.juangarciaoro.elpalomar.data.modelo.InicioSemana
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.Instant

/** Perfil de la app (users/{uid}) junto con los datos de su hogar activo. */
data class Perfil(
    val nombre: String?,
    val hogarId: String?,
    val hogarNombre: String?,
    /** Dueño del hogar activo (puede borrarlo y no se le puede expulsar). */
    val hogarDuenoId: String? = null,
    /** El usuario es administrador del hogar activo. */
    val esAdmin: Boolean = false,
    /** Todos los hogares a los que pertenece. */
    val hogarIds: List<String> = emptyList(),
    /** Cuándo empieza la semana del menú en el hogar activo. */
    val inicioSemana: InicioSemana = InicioSemana.PREDETERMINADA,
    /** Sección Bebé del hogar activo (apagada por defecto). */
    val bebe: ConfigBebe = ConfigBebe(),
)

class PerfilRepository(private val db: FirebaseFirestore) {

    /** Observa users/{uid} y, encadenado, el hogar activo y la membresía del usuario en él. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observar(uid: String): Flow<Perfil?> =
        db.collection("users").document(uid).snapshots()
            .flatMapLatest { user ->
                if (user == null || !user.exists()) return@flatMapLatest flowOf(null)
                val nombre = user.getString("displayName")
                @Suppress("UNCHECKED_CAST")
                val ids = (user.get("hogarIds") as? List<String>).orEmpty()
                val hogarId = user.getString("activeHogarId")
                if (hogarId.isNullOrBlank()) {
                    flowOf(Perfil(nombre, null, null, hogarIds = ids))
                } else {
                    val hogar = db.collection("hogares").document(hogarId)
                    combine(hogar.snapshots(), hogar.collection("members").document(uid).snapshots()) { h, m ->
                        // Si ya no es miembro (le expulsaron o salió), el hogar no cuenta como activo.
                        if (m == null || !m.exists()) Perfil(nombre, null, null, hogarIds = ids - hogarId)
                        else Perfil(
                            nombre = nombre,
                            hogarId = hogarId,
                            hogarNombre = h?.getString("nombre"),
                            hogarDuenoId = h?.getString("ownerId"),
                            esAdmin = m.getString("role") == "admin",
                            hogarIds = (ids + hogarId).distinct(),
                            inicioSemana = InicioSemana.desdeMapa(h?.get("semana") as? Map<*, *>),
                            bebe = ConfigBebe.desdeMapa(h?.get("bebe") as? Map<*, *>),
                        )
                    }.catch { emit(Perfil(nombre, null, null, hogarIds = ids - hogarId)) }
                }
            }
            .catch { emit(null) }

    /** Crea users/{uid} la primera vez que alguien entra en la app (los de la v1 ya lo tienen). */
    suspend fun asegurarPerfil(usuario: Usuario) {
        val ref = db.collection("users").document(usuario.uid)
        val existe = runCatching { ref.get().await().exists() }.getOrDefault(true)
        if (existe) return
        ref.set(
            mapOf(
                "displayName" to (usuario.nombre?.substringBefore(' ')?.ifBlank { null } ?: "Yo"),
                "email" to usuario.email,
                "photoURL" to (usuario.fotoUrl ?: ""),
                "createdAt" to Instant.now().toString(),
            ),
            SetOptions.merge(),
        ).sinEsperar("crear perfil ${usuario.uid}")
    }

    fun cambiarNombre(uid: String, nombre: String) =
        db.collection("users").document(uid).update("displayName", nombre.trim()).sinEsperar("nombre $uid")
}
