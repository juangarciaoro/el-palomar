package com.juangarciaoro.elpalomar.data.modelo

/**
 * «Lo de siempre» en la compra: los productos que más se añaden y que no están ya pendientes.
 * Cada producto del catálogo cuenta cuántas veces se ha añadido (`usos`).
 */
object LoDeSiempre {
    /** Veces que hay que haber añadido un producto para que cuente como habitual. */
    const val USOS_MINIMOS = 2
    const val MAXIMO = 10

    fun elegir(catalogo: List<Producto>, items: List<ItemLista>): List<Producto> {
        val pendientes = items.filter { !it.cogido }
        val idsPendientes = pendientes.mapNotNull { it.productoId }.toSet()
        val nombresPendientes = pendientes.map { Normalizacion.clave(it.nombre) }.toSet()
        return catalogo
            .filter { it.usos >= USOS_MINIMOS && it.id !in idsPendientes && Normalizacion.clave(it.nombre) !in nombresPendientes }
            .sortedWith(compareByDescending<Producto> { it.usos }.thenBy { it.nombreNorm })
            .take(MAXIMO)
    }
}
