package com.juangarciaoro.elpalomar

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.juangarciaoro.elpalomar.data.CuentaRepository
import com.juangarciaoro.elpalomar.data.DatosHogar
import com.juangarciaoro.elpalomar.data.HogarRepository
import com.juangarciaoro.elpalomar.data.PerfilRepository
import com.juangarciaoro.elpalomar.data.SesionRepository
import com.juangarciaoro.elpalomar.data.TemporadaRepository
import com.juangarciaoro.elpalomar.data.firestore.leer
import kotlinx.coroutines.tasks.await

/**
 * Inyección de dependencias manual: un único contenedor creado en PalomarApp.
 * Los ViewModels reciben de aquí sus repositorios (ver ui/AppViewModel.kt y su Factory).
 */
class AppContainer {
    private val auth = Firebase.auth
    private val db = Firebase.firestore // caché offline persistente activada por defecto en Android

    val sesion = SesionRepository(auth)
    val perfiles = PerfilRepository(db)
    val hogares = HogarRepository(db)
    val temporada = TemporadaRepository(db) // global, no depende del hogar
    val cuenta = CuentaRepository(auth, db, sesion)

    private var datos: DatosHogar? = null

    /** Repositorios del hogar indicado. Se reutilizan mientras no cambie el hogar activo. */
    @Synchronized
    fun datosDe(hogarId: String): DatosHogar =
        datos?.takeIf { it.hogarId == hogarId } ?: DatosHogar(db, hogarId) { auth.currentUser?.uid }.also { datos = it }

    /** Nombre del usuario con sesión (para firmar lo que se apunta desde un widget). */
    suspend fun nombreUsuario(): String {
        val uid = auth.currentUser?.uid ?: return ""
        return db.collection("users").document(uid).leer()?.getString("displayName")
            ?: auth.currentUser?.displayName?.substringBefore(' ').orEmpty()
    }

    /** uid de quien tiene la sesión, o null. */
    fun uidActual(): String? = auth.currentUser?.uid

    /** Espera (como mucho `ms`) a que las escrituras pendientes lleguen al servidor. Para el servicio del reloj. */
    suspend fun esperarEscrituras(ms: Long) {
        kotlinx.coroutines.withTimeoutOrNull(ms) { runCatching { db.waitForPendingWrites().await() } }
    }

    /** Documento de un hogar (los widgets leen de aquí los ajustes del bebé). */
    fun hogarDoc(hogarId: String) = db.collection("hogares").document(hogarId)

    /** Hogar activo del usuario con sesión (para los widgets, que no tienen el AppViewModel). Null si no hay sesión u hogar. */
    suspend fun hogarActivo(): String? {
        val uid = auth.currentUser?.uid ?: return null
        return db.collection("users").document(uid).leer()?.getString("activeHogarId")?.ifBlank { null }
    }
}
