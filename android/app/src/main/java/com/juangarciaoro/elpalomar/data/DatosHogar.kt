package com.juangarciaoro.elpalomar.data

import com.google.firebase.firestore.FirebaseFirestore

/**
 * Repositorios con los datos de UN hogar (el activo). Se crea en AppContainer.datosDe(hogarId).
 *
 * Nombres de colección v2 distintos de los de la v1 (secciones/catalogo/lista/recetario/fotos/menu
 * frente a categorias/productos/compra/recetas/comidas) para que la v1 siga funcionando hasta publicar.
 */
class DatosHogar(db: FirebaseFirestore, val hogarId: String, uidActual: () -> String?) {
    private val hogar = db.collection("hogares").document(hogarId)

    val compra = CompraRepository(
        secciones = hogar.collection("secciones"),
        catalogo = hogar.collection("catalogo"),
        lista = hogar.collection("lista"),
        uidActual = uidActual,
    )
    val recetas = RecetasRepository(hogar.collection("recetario"), hogar.collection("fotos"), uidActual)
    val menu = MenuRepository(hogar.collection("menu"), uidActual)
    val bebe = BebeRepository(hogar.collection("bebeTomas"), hogar.collection("bebeSueno"), hogar.collection("bebeAlimentos"), uidActual)
}
