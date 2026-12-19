package com.juangarciaoro.elpalomar.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.juangarciaoro.elpalomar.data.firestore.aInstant
import com.juangarciaoro.elpalomar.data.firestore.observar
import com.juangarciaoro.elpalomar.data.firestore.sinEsperar
import com.juangarciaoro.elpalomar.data.modelo.ConfigBebe
import com.juangarciaoro.elpalomar.data.modelo.InicioSemana
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.time.Instant
import java.util.Date
import kotlin.random.Random

data class Miembro(val uid: String, val nombre: String, val fotoUrl: String?, val esAdmin: Boolean, val esDueno: Boolean)

data class HogarResumen(val id: String, val nombre: String)

data class Invitacion(val codigo: String, val caduca: Instant)

/** Errores de unirse con código, para mostrar un mensaje claro. */
class ErrorInvitacion(mensaje: String) : Exception(mensaje)

/**
 * Hogares, miembros e invitaciones.
 *
 * Invitaciones: código corto de 6 caracteres guardado en la colección raíz `invitaciones/{CODIGO}`
 * con { hogarId, creadoPor, caduca }. Se usa esa colección (y no una nueva) porque las reglas
 * desplegadas de la v1 ya permiten crearla (admins), leerla y unirse con ella.
 * Los códigos de la v1 tenían otro formato ("inv_…") y se ignoran.
 */
class HogarRepository(private val db: FirebaseFirestore) {

    private val hogares = db.collection("hogares")
    private val invitaciones = db.collection("invitaciones")
    private val usuarios = db.collection("users")

    // ─── lectura ───

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observarMiembros(hogarId: String, duenoId: String?): Flow<List<Miembro>> =
        hogares.document(hogarId).collection("members")
            .observar { d -> d.id to (d.getString("role") == "admin") }
            .mapLatest { lista ->
                lista.map { (uid, admin) ->
                    val u = runCatching { usuarios.document(uid).get().await() }.getOrNull()
                    Miembro(
                        uid = uid,
                        nombre = u?.getString("displayName") ?: "Sin nombre",
                        fotoUrl = u?.getString("photoURL")?.ifBlank { null },
                        esAdmin = admin,
                        esDueno = uid == duenoId,
                    )
                }.sortedWith(compareByDescending<Miembro> { it.esDueno }.thenBy { it.nombre })
            }

    fun observarInvitaciones(hogarId: String): Flow<List<Invitacion>> =
        invitaciones.whereEqualTo("hogarId", hogarId).observar { d ->
            val caduca = d.getTimestamp("caduca").aInstant() ?: return@observar null
            if (!ES_CODIGO.matches(d.id) || caduca.isBefore(Instant.now())) null else Invitacion(d.id, caduca)
        }

    /** Nombre de cada hogar de la lista (para cambiar de hogar). */
    suspend fun nombresDe(ids: List<String>): List<HogarResumen> = ids.mapNotNull { id ->
        runCatching { hogares.document(id).get().await() }.getOrNull()
            ?.takeIf { it.exists() }
            ?.let { HogarResumen(it.id, it.getString("nombre") ?: "Hogar") }
    }

    suspend fun duenoDe(hogarId: String): String? =
        runCatching { hogares.document(hogarId).get().await().getString("ownerId") }.getOrNull()

    // ─── crear / unirse ───

    /** Crea un hogar con el usuario como admin, le pone las secciones por defecto y lo activa. */
    suspend fun crearHogar(nombre: String, uid: String): String {
        val ref = hogares.document()
        val ahora = FieldValue.serverTimestamp()
        // El documento del hogar debe existir antes de añadir el miembro admin (lo exigen las reglas).
        withTimeout(TIEMPO) { ref.set(mapOf("nombre" to nombre.trim(), "ownerId" to uid, "createdAt" to ahora)).await() }
        withTimeout(TIEMPO) { ref.collection("members").document(uid).set(mapOf("role" to "admin", "joinedAt" to ahora)).await() }
        val batch = db.batch()
        SECCIONES_POR_DEFECTO.forEachIndexed { i, (id, nombreSeccion, icono) ->
            batch.set(ref.collection("secciones").document(id), mapOf("nombre" to nombreSeccion, "icono" to icono, "orden" to i, "creado" to ahora))
        }
        batch.commit().sinEsperar("secciones por defecto ${ref.id}")
        activar(uid, ref.id)
        return ref.id
    }

    /** Une al usuario al hogar del código. Necesita conexión para comprobar el código. */
    suspend fun unirse(codigoEscrito: String, uid: String): String {
        val codigo = codigoEscrito.trim().uppercase()
        if (!ES_CODIGO.matches(codigo)) throw ErrorInvitacion("El código tiene 6 letras o números.")
        val inv = try {
            withTimeout(TIEMPO) { invitaciones.document(codigo).get().await() }
        } catch (e: Exception) {
            throw ErrorInvitacion("No se pudo comprobar el código. ¿Hay conexión?")
        }
        val hogarId = inv.getString("hogarId")
        val caduca = inv.getTimestamp("caduca").aInstant()
        if (!inv.exists() || hogarId == null) throw ErrorInvitacion("Ese código no existe.")
        if (caduca == null || caduca.isBefore(Instant.now())) throw ErrorInvitacion("Ese código ha caducado. Pide uno nuevo.")

        withTimeout(TIEMPO) {
            hogares.document(hogarId).collection("members").document(uid)
                .set(mapOf("role" to "member", "joinedAt" to FieldValue.serverTimestamp(), "codigo" to codigo), SetOptions.merge())
                .await()
        }
        activar(uid, hogarId)
        return hogarId
    }

    /** Genera un código de invitación válido 48 h. */
    suspend fun crearInvitacion(hogarId: String, uid: String): Invitacion {
        val caduca = Instant.now().plusSeconds(48 * 3600)
        repeat(5) {
            val codigo = (1..6).map { ALFABETO[Random.nextInt(ALFABETO.length)] }.joinToString("")
            val ref = invitaciones.document(codigo)
            val existe = runCatching { withTimeout(TIEMPO) { ref.get().await().exists() } }.getOrDefault(false)
            if (!existe) {
                withTimeout(TIEMPO) {
                    ref.set(mapOf("hogarId" to hogarId, "creadoPor" to uid, "caduca" to Timestamp(Date.from(caduca)))).await()
                }
                return Invitacion(codigo, caduca)
            }
        }
        error("No se pudo generar un código libre")
    }

    fun revocar(codigo: String) = invitaciones.document(codigo).delete().sinEsperar("revocar $codigo")

    // ─── gestión ───

    fun activar(uid: String, hogarId: String) =
        usuarios.document(uid).set(
            mapOf("activeHogarId" to hogarId, "hogarIds" to FieldValue.arrayUnion(hogarId)),
            SetOptions.merge(),
        ).sinEsperar("activar hogar $hogarId")

    fun renombrar(hogarId: String, nombre: String) =
        hogares.document(hogarId).update("nombre", nombre.trim()).sinEsperar("renombrar hogar")

    /** Cambia el día y la franja en que empieza la semana del menú (solo admins, ver reglas). */
    fun cambiarInicioSemana(hogarId: String, inicio: InicioSemana) =
        hogares.document(hogarId).update("semana", inicio.aMapa()).sinEsperar("inicio de semana")

    /** Ajustes de la sección Bebé (solo admins, ver reglas: bebeValido). */
    fun cambiarBebe(hogarId: String, config: ConfigBebe) =
        hogares.document(hogarId).update("bebe", config.aMapa()).sinEsperar("ajustes del bebé")

    fun expulsar(hogarId: String, uid: String) =
        hogares.document(hogarId).collection("members").document(uid).delete().sinEsperar("expulsar $uid")

    /** Sale del hogar: borra su membresía y lo quita de su lista. Si tiene otro hogar, activa ese. */
    fun salir(hogarId: String, uid: String, otroHogarId: String?) {
        hogares.document(hogarId).collection("members").document(uid).delete().sinEsperar("salir de $hogarId")
        usuarios.document(uid).update(
            mapOf("hogarIds" to FieldValue.arrayRemove(hogarId), "activeHogarId" to otroHogarId),
        ).sinEsperar("quitar hogar $hogarId")
    }

    companion object {
        /** Sin 0/O ni 1/I para que el código no se lea mal. */
        private const val ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val ES_CODIGO = Regex("^[A-Z0-9]{6}$")
        private const val TIEMPO = 15_000L

        /** Secciones con las que nace un hogar nuevo (id, nombre, icono). */
        val SECCIONES_POR_DEFECTO = listOf(
            Triple("frescos", "Frescos", "fresco"),
            Triple("carniceria", "Carnicería", "carne"),
            Triple("pescaderia", "Pescadería", "pescado"),
            Triple("lacteos", "Lácteos", "lacteo"),
            Triple("panaderia", "Panadería", "pan"),
            Triple("conservas", "Conservas", "conserva"),
            Triple("bebida", "Bebida", "bebida"),
            Triple("limpieza", "Limpieza", "limpieza"),
            Triple("medicamentos", "Medicamentos", "farmacia"),
            Triple("varios", "Varios", "varios"),
        )
    }
}
