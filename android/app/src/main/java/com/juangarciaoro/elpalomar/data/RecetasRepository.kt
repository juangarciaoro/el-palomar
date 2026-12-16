package com.juangarciaoro.elpalomar.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.juangarciaoro.elpalomar.data.firestore.aInstant
import com.juangarciaoro.elpalomar.data.firestore.leer
import com.juangarciaoro.elpalomar.data.firestore.observar
import com.juangarciaoro.elpalomar.data.firestore.sinEsperar
import com.juangarciaoro.elpalomar.data.firestore.snapshots
import com.juangarciaoro.elpalomar.data.firestore.texto
import com.juangarciaoro.elpalomar.data.modelo.Ingrediente
import com.juangarciaoro.elpalomar.data.modelo.Momento
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Receta
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Foto grande de una receta, tal cual se guarda (base64). */
data class FotoReceta(val base64: String, val mime: String)

/**
 * Recetario y fotos de un hogar. Colecciones: hogares/{h}/recetario y hogares/{h}/fotos.
 * La foto grande está en su propio documento para no descargar todas al listar recetas.
 */
class RecetasRepository(
    private val recetario: CollectionReference,
    private val fotos: CollectionReference,
    private val uidActual: () -> String?,
) {
    fun observarRecetas(): Flow<List<Receta>> =
        recetario.orderBy("creado", Query.Direction.DESCENDING).observar(::aReceta)

    /** Lectura de una vez de una receta (widget del menú de hoy). */
    suspend fun leerReceta(id: String): Receta? = recetario.document(id).leer()?.let(::aReceta)

    fun observarFoto(recetaId: String): Flow<FotoReceta?> =
        fotos.document(recetaId).snapshots().map { d ->
            d?.getString("datos")?.let { FotoReceta(it, d.getString("mime") ?: "image/jpeg") }
        }

    /** Crea o actualiza una receta. Devuelve su id. La foto se guarda aparte con [guardarFoto]. */
    fun guardar(receta: Receta): String {
        val doc = if (receta.id.isEmpty()) recetario.document() else recetario.document(receta.id)
        val datos = mutableMapOf<String, Any?>(
            "nombre" to Normalizacion.capitalizar(Normalizacion.limpiar(receta.nombre)),
            "enlace" to receta.enlace.trim(),
            "momento" to receta.momento.clave,
            "ingredientes" to receta.ingredientes.map {
                mapOf("nombre" to it.nombre, "cantidad" to it.cantidad, "productoId" to it.productoId)
            },
        )
        if (receta.id.isEmpty()) {
            datos["creadoPor"] = uidActual()
            datos["creado"] = FieldValue.serverTimestamp()
            datos["tieneFoto"] = false
            datos["miniatura"] = null
        }
        doc.set(datos, com.google.firebase.firestore.SetOptions.merge()).sinEsperar("guardar receta ${doc.id}")
        return doc.id
    }

    /** Guarda la foto grande y su miniatura (ambas JPEG en base64, ya redimensionadas). */
    fun guardarFoto(recetaId: String, fotoBase64: String, miniaturaBase64: String) {
        val batch = recetario.firestore.batch()
        batch.set(fotos.document(recetaId), mapOf("datos" to fotoBase64, "mime" to "image/jpeg", "actualizado" to FieldValue.serverTimestamp()))
        batch.update(recetario.document(recetaId), mapOf("miniatura" to miniaturaBase64, "tieneFoto" to true))
        batch.commit().sinEsperar("foto $recetaId")
    }

    fun borrar(recetaId: String) {
        val batch = recetario.firestore.batch()
        batch.delete(recetario.document(recetaId))
        batch.delete(fotos.document(recetaId))
        batch.commit().sinEsperar("borrar receta $recetaId")
    }

    @Suppress("UNCHECKED_CAST")
    private fun aReceta(d: DocumentSnapshot) = Receta(
        id = d.id,
        nombre = d.texto("nombre"),
        enlace = d.texto("enlace"),
        momento = Momento.de(d.getString("momento")),
        ingredientes = (d.get("ingredientes") as? List<Map<String, Any?>>).orEmpty().map {
            Ingrediente(
                nombre = it["nombre"] as? String ?: "",
                cantidad = it["cantidad"] as? String ?: "",
                productoId = it["productoId"] as? String,
            )
        },
        miniatura = d.getString("miniatura"),
        tieneFoto = d.getBoolean("tieneFoto") ?: false,
        creadoPor = d.getString("creadoPor"),
        creado = d.getTimestamp("creado").aInstant(),
        usosComida = d.getLong("usosComida")?.toInt() ?: 0,
        usosCena = d.getLong("usosCena")?.toInt() ?: 0,
    )

    /** Suma un uso de la receta en el menú (comida o cena). */
    /** Suma (o resta, con `cuanto` = -1, al deshacer) un uso de la receta en esa franja. */
    fun contarUso(recetaId: String, franja: com.juangarciaoro.elpalomar.data.modelo.Franja, cuanto: Long = 1) {
        val campo = if (franja == com.juangarciaoro.elpalomar.data.modelo.Franja.COMIDA) "usosComida" else "usosCena"
        recetario.document(recetaId).update(campo, FieldValue.increment(cuanto)).sinEsperar("uso $recetaId")
    }
}
