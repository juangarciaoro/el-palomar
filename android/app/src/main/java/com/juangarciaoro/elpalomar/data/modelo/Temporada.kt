package com.juangarciaoro.elpalomar.data.modelo

/*
 * Productos de temporada: catálogo global (colección raíz productos-temporada, solo lectura),
 * el mismo que usaba la v1. Cada producto indica en qué meses hay y en cuáles está en su mejor momento.
 */

enum class CategoriaTemporada(val clave: String, val etiqueta: String) {
    FRUTAS("frutas", "Fruta"),
    VERDURAS("verduras", "Verdura"),
    PESCADOS("pescados", "Pescado");

    companion object {
        fun de(clave: String?) = entries.firstOrNull { it.clave == clave } ?: VERDURAS
    }
}

/** Cómo está un producto en un mes concreto. El orden es el de la pantalla (lo mejor primero). */
enum class EstadoTemporada(val etiqueta: String) {
    OPTIMO("En su punto"),
    ENTRANDO("Entrando"),
    PLENA("En temporada"),
    SALIENDO("Saliendo"),
}

data class ProductoTemporada(
    val id: String,
    val nombre: String,
    val categoria: CategoriaTemporada,
    /** Meses (1-12) en los que hay. */
    val meses: Set<Int>,
    /** Meses (1-12) en los que está en su mejor momento. */
    val optimo: Set<Int>,
) {
    /** Estado en el mes indicado (1-12); null si ese mes no es temporada. Misma lógica que la v1. */
    fun estadoEn(mes: Int): EstadoTemporada? {
        if (mes !in meses) return null
        if (mes in optimo) return EstadoTemporada.OPTIMO
        val anterior = if (mes == 1) 12 else mes - 1
        val siguiente = if (mes == 12) 1 else mes + 1
        return when {
            anterior !in meses -> EstadoTemporada.ENTRANDO
            siguiente !in meses -> EstadoTemporada.SALIENDO
            else -> EstadoTemporada.PLENA
        }
    }
}
