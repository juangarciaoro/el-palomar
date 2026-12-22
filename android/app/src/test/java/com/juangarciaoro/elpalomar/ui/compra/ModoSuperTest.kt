package com.juangarciaoro.elpalomar.ui.compra

import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Seccion
import org.junit.Assert.assertEquals
import org.junit.Test

/** Modo «en el súper»: lo que falta por secciones y lo cogido, todo junto al final. */
class ModoSuperTest {
    private fun item(id: String, seccion: String, cogido: Boolean) =
        ItemLista(id, id, null, seccion, 1, cogido, null, null)

    private val fruta = Seccion("fruta", "Fruta", "fresco", 1)
    private val limpieza = Seccion("limpieza", "Limpieza", "limpieza", 2)

    @Test
    fun loCogidoVaAlFinalYLasSeccionesSinPendientesDesaparecen() {
        val grupos = listOf(
            GrupoCompra(fruta, listOf(item("manzanas", "fruta", false), item("platanos", "fruta", true))),
            GrupoCompra(limpieza, listOf(item("lejia", "limpieza", true))),
        )
        val r = gruposEnSuper(grupos)
        assertEquals(listOf("fruta", "_cogido"), r.map { it.seccion.id })
        assertEquals(listOf("manzanas"), r[0].items.map { it.id })
        assertEquals(listOf("platanos", "lejia"), r[1].items.map { it.id })
        assertEquals("Cogido", r[1].seccion.nombre)
    }

    @Test
    fun sinNadaCogidoNoHayBloqueCogido() {
        val grupos = listOf(GrupoCompra(fruta, listOf(item("manzanas", "fruta", false))))
        assertEquals(listOf("fruta"), gruposEnSuper(grupos).map { it.seccion.id })
    }
}
