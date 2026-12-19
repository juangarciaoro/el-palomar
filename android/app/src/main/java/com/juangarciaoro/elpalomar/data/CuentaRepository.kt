package com.juangarciaoro.elpalomar.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Borrado de la cuenta (lo exige Google Play). Sin servidor (plan Spark), así que lo hace la app:
 *
 *  1. Vuelve a pedir la cuenta de Google: Firebase solo deja borrar con un inicio de sesión reciente.
 *  2. En cada hogar del usuario:
 *     - si es el único miembro, borra el hogar entero (datos, invitaciones y el propio hogar);
 *     - si hay más gente, se sale; y si era el dueño, el hogar pasa a otro admin (o a un miembro,
 *       que asciende a admin) para que nadie se quede sin poder gestionarlo.
 *  3. Borra su perfil (users/{uid}) y su cuenta de Firebase.
 *
 * A diferencia del resto de la app, aquí SÍ se espera a cada escritura: hay que saber que se ha
 * borrado de verdad, así que necesita conexión.
 */
class CuentaRepository(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val sesion: SesionRepository,
) {
    /** Colecciones v2 de cada hogar (las de la v1 se borran aparte, en la Fase 4). */
    private val colecciones = listOf("lista", "catalogo", "secciones", "menu", "fotos", "recetario", "bebeTomas", "bebeSueno", "bebeAlimentos")

    suspend fun borrarCuenta(context: Context, hogarIds: List<String>) {
        val usuario = auth.currentUser ?: error("No hay sesión.")

        // 1. Inicio de sesión reciente. Las cuentas de prueba (token propio) no usan Google.
        if (usuario.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }) {
            val token = sesion.pedirTokenGoogle(context)
            usuario.reauthenticate(GoogleAuthProvider.getCredential(token, null)).await()
        }

        // 2. Hogares.
        for (hogarId in hogarIds.distinct()) dejarHogar(hogarId, usuario.uid)

        // 3. Perfil y cuenta.
        val perfil = db.collection("users").document(usuario.uid)
        // Las reglas de la v1 (aún desplegadas) no dejan borrar perfiles: en ese caso se vacía.
        runCatching { espera(perfil.delete()) }.onFailure { espera(perfil.set(emptyMap<String, Any>())) }
        usuario.delete().await()
        sesion.salir(context)
    }

    private suspend fun dejarHogar(hogarId: String, uid: String) {
        val hogar = db.collection("hogares").document(hogarId)
        val doc = runCatching { espera(hogar.get()) }.getOrNull()
        if (doc == null || !doc.exists()) {
            // Ya no es miembro (p. ej. un intento anterior se cortó a medias). Si era el dueño de un
            // hogar ya vacío, aún puede borrarlo; si no lo era, las reglas lo impiden y se ignora.
            runCatching { espera(hogar.delete()) }
            return
        }
        val miembros = espera(hogar.collection("members").get()).documents
        val otros = miembros.filter { it.id != uid }
        val yo = hogar.collection("members").document(uid)

        if (otros.isEmpty()) {
            // Único miembro: se borra todo mientras aún tiene permiso (las reglas exigen ser miembro).
            colecciones.forEach { borrarColeccion(hogar, it) }
            // Solo un admin puede ver las invitaciones; si no lo es, caducan solas en 48 h.
            runCatching {
                val invitaciones = espera(db.collection("invitaciones").whereEqualTo("hogarId", hogarId).get()).documents
                invitaciones.forEach { espera(it.reference.delete()) }
            }
            espera(yo.delete())
            espera(hogar.delete()) // lo permite el dueño aunque ya no sea miembro
            return
        }

        if (doc.getString("ownerId") == uid) {
            // Traspasa el hogar: primero a un admin; si no hay, asciende al primer miembro.
            val heredero = otros.firstOrNull { it.getString("role") == "admin" } ?: otros.first()
            if (heredero.getString("role") != "admin") espera(heredero.reference.update("role", "admin"))
            espera(hogar.update("ownerId", heredero.id))
        }
        espera(yo.delete())
    }

    /** Borra todos los documentos de una subcolección, en lotes de 400 (el máximo de Firestore es 500). */
    private suspend fun borrarColeccion(hogar: DocumentReference, nombre: String) {
        val docs = espera(hogar.collection(nombre).get()).documents
        docs.chunked(400).forEach { lote ->
            val batch = db.batch()
            lote.forEach { batch.delete(it.reference) }
            espera(batch.commit())
        }
    }

    private suspend fun <T> espera(tarea: com.google.android.gms.tasks.Task<T>): T = withTimeout(20_000) { tarea.await() }
}
