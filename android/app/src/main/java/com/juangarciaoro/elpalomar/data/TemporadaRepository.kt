package com.juangarciaoro.elpalomar.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.juangarciaoro.elpalomar.data.firestore.observar
import com.juangarciaoro.elpalomar.data.firestore.texto
import com.juangarciaoro.elpalomar.data.modelo.CategoriaTemporada
import com.juangarciaoro.elpalomar.data.modelo.ProductoTemporada
import kotlinx.coroutines.flow.Flow

/**
 * Catálogo global de productos de temporada (colección raíz productos-temporada).
 * Es común a todos los hogares y solo se lee: se mantiene con scripts.
 */
class TemporadaRepository(db: FirebaseFirestore) {
    private val coleccion = db.collection("productos-temporada")

    fun observar(): Flow<List<ProductoTemporada>> = coleccion.observar { d ->
        ProductoTemporada(
            id = d.id,
            nombre = d.texto("nombre"),
            categoria = CategoriaTemporada.de(d.getString("categoria")),
            meses = d.meses("meses"),
            optimo = d.meses("optimo"),
        )
    }

    private fun DocumentSnapshot.meses(campo: String): Set<Int> =
        (get(campo) as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toInt() }.filter { it in 1..12 }.toSet()
}
