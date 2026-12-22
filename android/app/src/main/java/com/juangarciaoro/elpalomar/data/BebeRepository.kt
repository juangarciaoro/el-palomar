package com.juangarciaoro.elpalomar.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.juangarciaoro.elpalomar.data.firestore.aInstant
import com.juangarciaoro.elpalomar.data.firestore.leer
import com.juangarciaoro.elpalomar.data.firestore.observar
import com.juangarciaoro.elpalomar.data.firestore.sinEsperar
import com.juangarciaoro.elpalomar.data.firestore.texto
import com.juangarciaoro.elpalomar.data.modelo.Alergenos
import com.juangarciaoro.elpalomar.data.modelo.Alimento
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Prueba
import com.juangarciaoro.elpalomar.data.modelo.Sueno
import com.juangarciaoro.elpalomar.data.modelo.Toma
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.util.Date

/**
 * Sección Bebé de un hogar: colecciones `bebeTomas`, `bebeSueno` y `bebeAlimentos` (ver firestore.rules).
 * Como el resto de repositorios, las escrituras no esperan al servidor (funcionan sin red).
 * `quien` es el nombre de quien apunta algo; se guarda con el dato para no tener que buscarlo después.
 */
class BebeRepository(
    private val tomas: CollectionReference,
    private val suenos: CollectionReference,
    private val alimentos: CollectionReference,
    private val uidActual: () -> String?,
) {
    // ─── tomas ───

    /** Tomas desde `desde` (para hoy y la semana basta con los últimos 8 días). */
    fun observarTomas(desde: Instant): Flow<List<Toma>> = consultaTomas(desde).observar(::toma)

    /** Tomas desde `desde`, leídas una vez (para el informe). */
    suspend fun leerTomas(desde: Instant): List<Toma> = consultaTomas(desde).leer(::toma)

    private fun consultaTomas(desde: Instant) = tomas.whereGreaterThanOrEqualTo("hora", ts(desde)).orderBy("hora", Query.Direction.ASCENDING)

    private fun toma(d: DocumentSnapshot): Toma? {
        val hora = d.getTimestamp("hora").aInstant() ?: return null
        return Toma(d.id, hora, d.texto("uid"), d.texto("quien"), d.getLong("ml")?.toInt())
    }

    /** Apunta una toma y devuelve su id (para deshacer o ponerle los ml). */
    fun anadirToma(hora: Instant, quien: String, ml: Int? = null): String {
        val ref = tomas.document()
        ref.set(mapaToma(hora, uidActual().orEmpty(), quien, ml)).sinEsperar("toma")
        return ref.id
    }

    fun restaurarToma(t: Toma) = tomas.document(t.id).set(mapaToma(t.hora, t.uid, t.quien, t.ml)).sinEsperar("restaurar toma")
    fun borrarToma(id: String) = tomas.document(id).delete().sinEsperar("borrar toma")
    fun cambiarHoraToma(id: String, hora: Instant) = tomas.document(id).update("hora", ts(hora)).sinEsperar("hora de la toma")
    fun ponerMl(id: String, ml: Int?) = tomas.document(id).update("ml", ml).sinEsperar("ml de la toma")

    private fun mapaToma(hora: Instant, uid: String, quien: String, ml: Int?) =
        mapOf("hora" to ts(hora), "uid" to uid, "quien" to quien.take(40), "ml" to ml)

    // ─── sueño ───

    /** Sueños empezados desde `desde`. */
    fun observarSuenos(desde: Instant): Flow<List<Sueno>> = consultaSuenos(desde).observar(::sueno)

    /** Sueños desde `desde`, leídos una vez (para el informe). */
    suspend fun leerSuenos(desde: Instant): List<Sueno> = consultaSuenos(desde).leer(::sueno)

    private fun consultaSuenos(desde: Instant) = suenos.whereGreaterThanOrEqualTo("inicio", ts(desde)).orderBy("inicio", Query.Direction.ASCENDING)

    private fun sueno(d: DocumentSnapshot): Sueno? {
        val inicio = d.getTimestamp("inicio").aInstant() ?: return null
        return Sueno(d.id, inicio, d.getTimestamp("fin").aInstant(), d.texto("uid"), d.texto("quien"))
    }

    /** Empieza un sueño (sin fin) y devuelve su id. */
    fun dormir(inicio: Instant, quien: String): String {
        val ref = suenos.document()
        ref.set(mapaSueno(inicio, null, uidActual().orEmpty(), quien)).sinEsperar("se ha dormido")
        return ref.id
    }

    fun despertar(id: String, fin: Instant) = suenos.document(id).update("fin", ts(fin)).sinEsperar("se ha despertado")
    fun cambiarSueno(id: String, inicio: Instant, fin: Instant?) =
        suenos.document(id).update(mapOf("inicio" to ts(inicio), "fin" to fin?.let { ts(it) })).sinEsperar("horas del sueño")
    fun restaurarSueno(s: Sueno) = suenos.document(s.id).set(mapaSueno(s.inicio, s.fin, s.uid, s.quien)).sinEsperar("restaurar sueño")
    fun borrarSueno(id: String) = suenos.document(id).delete().sinEsperar("borrar sueño")

    private fun mapaSueno(inicio: Instant, fin: Instant?, uid: String, quien: String) =
        mapOf("inicio" to ts(inicio), "fin" to fin?.let { ts(it) }, "uid" to uid, "quien" to quien.take(40))

    // ─── alimentos ───

    fun observarAlimentos(): Flow<List<Alimento>> = alimentos.observar { d ->
        val nombre = d.getString("nombre") ?: return@observar null
        @Suppress("UNCHECKED_CAST")
        val pruebas = (d.get("pruebas") as? List<Map<*, *>>).orEmpty().mapNotNull { Prueba.desdeMapa(it) }
        Alimento(d.id, nombre, d.getBoolean("alergeno") ?: false, pruebas)
    }

    /** Id de documento de un alimento: su nombre normalizado, así «Plátano» y «platano» son el mismo. */
    fun idDe(nombre: String): String = Normalizacion.slug(Normalizacion.clave(nombre))

    /**
     * Apunta que ha probado un alimento. Si ya existía, añade la prueba; si no, lo crea
     * (con la marca de alérgeno puesta sola si su nombre lo es). Devuelve el id del alimento.
     */
    fun probar(existente: Alimento?, nombre: String, prueba: Prueba): String {
        if (existente != null) {
            alimentos.document(existente.id).update("pruebas", FieldValue.arrayUnion(prueba.aMapa())).sinEsperar("probar ${existente.nombre}")
            return existente.id
        }
        return crear(nombre, listOf(prueba))
    }

    /** Lo apunta en «por probar» (sin pruebas). */
    fun porProbar(nombre: String): String = crear(nombre, emptyList())

    private fun crear(nombre: String, pruebas: List<Prueba>): String {
        val limpio = Normalizacion.capitalizar(Normalizacion.limpiar(nombre)).take(60)
        val id = idDe(limpio)
        alimentos.document(id).set(
            mapOf(
                "nombre" to limpio,
                "nombreNorm" to Normalizacion.clave(limpio),
                "alergeno" to Alergenos.esAlergeno(limpio),
                "pruebas" to pruebas.map { it.aMapa() },
                "creado" to FieldValue.serverTimestamp(),
            ),
        ).sinEsperar("alimento $limpio")
        return id
    }

    fun guardarPruebas(id: String, pruebas: List<Prueba>) =
        alimentos.document(id).update("pruebas", pruebas.map { it.aMapa() }).sinEsperar("pruebas de $id")

    fun cambiarAlergeno(id: String, alergeno: Boolean) = alimentos.document(id).update("alergeno", alergeno).sinEsperar("alérgeno $id")
    fun borrarAlimento(id: String) = alimentos.document(id).delete().sinEsperar("borrar alimento $id")

    fun restaurarAlimento(a: Alimento) = alimentos.document(a.id).set(
        mapOf(
            "nombre" to a.nombre, "nombreNorm" to Normalizacion.clave(a.nombre), "alergeno" to a.alergeno,
            "pruebas" to a.pruebas.map { it.aMapa() },
        ),
    ).sinEsperar("restaurar alimento ${a.id}")

    private fun ts(i: Instant) = Timestamp(Date.from(i))
}
