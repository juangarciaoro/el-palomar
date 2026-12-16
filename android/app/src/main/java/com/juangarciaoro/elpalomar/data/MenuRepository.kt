package com.juangarciaoro.elpalomar.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.juangarciaoro.elpalomar.data.firestore.observar
import com.juangarciaoro.elpalomar.data.firestore.sinEsperar
import com.juangarciaoro.elpalomar.data.modelo.DiaMenu
import com.juangarciaoro.elpalomar.data.modelo.Franja
import com.juangarciaoro.elpalomar.data.modelo.Hueco
import com.juangarciaoro.elpalomar.data.modelo.SemanaMenu
import com.juangarciaoro.elpalomar.data.modelo.TipoHueco
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * Menú semanal de un hogar. Colección hogares/{h}/menu, un documento por día con id "yyyy-MM-dd".
 */
class MenuRepository(
    private val menu: CollectionReference,
    private val uidActual: () -> String?,
) {
    /** Los 8 días de la semana (martes a martes); los días sin documento salen vacíos. */
    fun observarSemana(semana: SemanaMenu): Flow<List<DiaMenu>> = observarRango(semana.inicio, semana.fin)
        .map { dias ->
            val porFecha = dias.associateBy { it.fecha }
            semana.dias.map { porFecha[it] ?: DiaMenu(it, null, null) }
        }

    /** Días con algo planeado entre dos fechas (ambas incluidas). */
    fun observarRango(desde: LocalDate, hasta: LocalDate): Flow<List<DiaMenu>> =
        menu.whereGreaterThanOrEqualTo(FieldPath.documentId(), desde.toString())
            .whereLessThanOrEqualTo(FieldPath.documentId(), hasta.toString())
            .observar(::aDia)

    /** Pone (o borra, si `hueco` es null) la comida o la cena de un día. */
    fun guardarHueco(fecha: LocalDate, franja: Franja, hueco: Hueco?) {
        menu.document(fecha.toString()).set(
            mapOf(
                franja.clave to hueco?.let { aMapa(it) },
                "actualizadoPor" to uidActual(),
                "actualizado" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).sinEsperar("menú $fecha ${franja.clave}")
    }

    /**
     * Pone `enOrigen` en el hueco de origen y `enDestino` en el de destino, de una vez (batch).
     * Sirve para mover un plato (el origen queda vacío) o intercambiar dos.
     */
    fun mover(origen: LocalDate, franjaOrigen: Franja, enOrigen: Hueco?, destino: LocalDate, franjaDestino: Franja, enDestino: Hueco?) {
        val meta = mapOf("actualizadoPor" to uidActual(), "actualizado" to FieldValue.serverTimestamp())
        val batch = menu.firestore.batch()
        if (origen == destino) {
            batch.set(
                menu.document(origen.toString()),
                mapOf(franjaOrigen.clave to enOrigen?.let { aMapa(it) }, franjaDestino.clave to enDestino?.let { aMapa(it) }) + meta,
                SetOptions.merge(),
            )
        } else {
            batch.set(menu.document(origen.toString()), mapOf(franjaOrigen.clave to enOrigen?.let { aMapa(it) }) + meta, SetOptions.merge())
            batch.set(menu.document(destino.toString()), mapOf(franjaDestino.clave to enDestino?.let { aMapa(it) }) + meta, SetOptions.merge())
        }
        batch.commit().sinEsperar("mover $origen ${franjaOrigen.clave} → $destino ${franjaDestino.clave}")
    }

    private fun aMapa(h: Hueco) = mapOf(
        "tipo" to h.tipo.clave,
        "recetaId" to h.recetaId,
        "texto" to h.texto.trim(),
    )

    @Suppress("UNCHECKED_CAST")
    private fun aHueco(valor: Any?): Hueco? {
        val m = valor as? Map<String, Any?> ?: return null
        return Hueco(
            tipo = TipoHueco.de(m["tipo"] as? String),
            recetaId = m["recetaId"] as? String,
            texto = m["texto"] as? String ?: "",
        )
    }

    private fun aDia(d: DocumentSnapshot): DiaMenu? {
        val fecha = runCatching { LocalDate.parse(d.id) }.getOrNull() ?: return null
        return DiaMenu(fecha, aHueco(d.get("comida")), aHueco(d.get("cena")))
    }
}
