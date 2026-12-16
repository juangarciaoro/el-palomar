package com.juangarciaoro.elpalomar.data.modelo

import java.time.DayOfWeek
import java.time.LocalDate

/** Un plato del menú que lleva un producto de la compra, con los días en que toca. */
data class PlatoDeCompra(val recetaId: String, val nombre: String, val dias: List<LocalDate>) {
    /** "Lentejas (jue)" · "Puchero (mié, jue, vie)" */
    val etiqueta: String get() = "$nombre (${dias.joinToString(", ") { PlatosCompra.diaCorto(it.dayOfWeek) }})"
}

/**
 * Para qué platos del menú es cada producto de la lista de la compra.
 * Solo cuentan los huecos con receta; el texto libre, "fuera" y "sobras" no.
 */
object PlatosCompra {

    /** ¿Este ingrediente de receta es este elemento de la lista? (por producto del catálogo o por nombre). */
    fun casa(ing: Ingrediente, item: ItemLista): Boolean =
        (ing.productoId != null && ing.productoId == item.productoId) ||
            Normalizacion.clave(ing.nombre) == Normalizacion.clave(item.nombre)

    /**
     * Platos de los huecos de `semana` desde `desde` (incluido) que llevan cada elemento de la lista.
     * Devuelve id del elemento → platos, en el orden en que aparecen en el menú.
     */
    fun calcular(
        items: List<ItemLista>,
        dias: List<DiaMenu>,
        recetas: Map<String, Receta>,
        semana: SemanaMenu,
        desde: LocalDate,
    ): Map<String, List<PlatoDeCompra>> {
        // Recetas del menú en orden, con sus días (una receta repetida se junta en una sola entrada).
        val diasPorReceta = linkedMapOf<String, MutableList<LocalDate>>()
        dias.filter { it.fecha >= desde }.sortedBy { it.fecha }.forEach { dia ->
            val huecos = listOfNotNull(
                dia.comida?.takeIf { semana.tieneComida(dia.fecha) },
                dia.cena?.takeIf { semana.tieneCena(dia.fecha) },
            )
            huecos.filter { it.tipo == TipoHueco.RECETA }.mapNotNull { it.recetaId }.forEach { id ->
                val lista = diasPorReceta.getOrPut(id) { mutableListOf() }
                if (dia.fecha !in lista) lista += dia.fecha
            }
        }
        val platos = diasPorReceta.mapNotNull { (id, fechas) -> recetas[id]?.let { it to fechas } }

        return items.associate { item ->
            item.id to platos
                .filter { (receta, _) -> receta.ingredientes.any { casa(it, item) } }
                .map { (receta, fechas) -> PlatoDeCompra(receta.id, receta.nombre, fechas) }
        }.filterValues { it.isNotEmpty() }
    }

    private val DIAS = mapOf(
        DayOfWeek.MONDAY to "lun", DayOfWeek.TUESDAY to "mar", DayOfWeek.WEDNESDAY to "mié",
        DayOfWeek.THURSDAY to "jue", DayOfWeek.FRIDAY to "vie", DayOfWeek.SATURDAY to "sáb", DayOfWeek.SUNDAY to "dom",
    )

    fun diaCorto(d: DayOfWeek): String = DIAS.getValue(d)
}
