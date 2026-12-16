package com.juangarciaoro.elpalomar.data.modelo

import org.junit.Assert.assertEquals
import org.junit.Test

class LoDeSiempreTest {
    private fun p(id: String, usos: Int) = Producto(id, id.replaceFirstChar { it.uppercase() }, id, "frescos", usos)
    private fun item(productoId: String?, nombre: String, cogido: Boolean = false) =
        ItemLista("i-$nombre", nombre, productoId, "frescos", 1, cogido, null, null)

    @Test fun ordenaPorUsosYDesempataPorNombre() {
        val r = LoDeSiempre.elegir(listOf(p("leche", 5), p("pan", 9), p("huevos", 5)), emptyList())
        assertEquals(listOf("pan", "huevos", "leche"), r.map { it.id })
    }

    @Test fun descartaLosPocoUsados() {
        val r = LoDeSiempre.elegir(listOf(p("leche", 1), p("pan", 0), p("huevos", 2)), emptyList())
        assertEquals(listOf("huevos"), r.map { it.id })
    }

    @Test fun descartaLoPendientePeroNoLoCogido() {
        val catalogo = listOf(p("leche", 5), p("pan", 5), p("huevos", 5))
        val items = listOf(item("leche", "Leche"), item(null, "Pan"), item("huevos", "Huevos", cogido = true))
        assertEquals(listOf("huevos"), LoDeSiempre.elegir(catalogo, items).map { it.id })
    }

    @Test fun comoMaximoDiez() {
        val r = LoDeSiempre.elegir((1..15).map { p("p$it", 3) }, emptyList())
        assertEquals(LoDeSiempre.MAXIMO, r.size)
    }
}
