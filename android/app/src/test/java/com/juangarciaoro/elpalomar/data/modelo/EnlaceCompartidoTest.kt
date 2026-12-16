package com.juangarciaoro.elpalomar.data.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EnlaceCompartidoTest {

    @Test
    fun soloEnlace() =
        assertEquals("https://vm.tiktok.com/ZGabc123/", EnlaceCompartido.extraer("https://vm.tiktok.com/ZGabc123/"))

    @Test
    fun enlaceDentroDeTexto() = assertEquals(
        "https://www.instagram.com/reel/C1x2y3/?igsh=abc",
        EnlaceCompartido.extraer("Mira esta receta de @cocina https://www.instagram.com/reel/C1x2y3/?igsh=abc qué buena"),
    )

    @Test
    fun quitaPuntuacionFinal() =
        assertEquals("https://blog.ejemplo.es/lentejas", EnlaceCompartido.extraer("Receta: https://blog.ejemplo.es/lentejas."))

    @Test
    fun primerEnlaceSiHayVarios() =
        assertEquals("http://a.es/1", EnlaceCompartido.extraer("http://a.es/1 y https://b.es/2"))

    @Test
    fun sinEnlace() {
        assertNull(EnlaceCompartido.extraer("Lentejas de la abuela"))
        assertNull(EnlaceCompartido.extraer(null))
        assertNull(EnlaceCompartido.extraer("  "))
    }
}
