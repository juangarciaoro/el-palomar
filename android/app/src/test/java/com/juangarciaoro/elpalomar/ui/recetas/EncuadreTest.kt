package com.juangarciaoro.elpalomar.ui.recetas

import org.junit.Assert.assertEquals
import org.junit.Test

class EncuadreTest {
    // Foto apaisada de 2000×1000 y marco de 500 px en (100, 300).
    private val marco = Marco(100f, 300f, 500f)
    private val w = 2000f
    private val h = 1000f

    @Test
    fun `la escala minima hace que el lado corto cubra el marco`() {
        assertEquals(0.5f, Encuadre.escalaMinima(w, h, 500f), 0.0001f)
    }

    @Test
    fun `centrada y sin zoom se queda el cuadrado del medio`() {
        val e = Encuadre.escalaMinima(w, h, 500f)
        val r = Encuadre.recorte(w, h, e, 350f, 550f, marco) // centro del marco
        assertEquals(Recorte(500, 0, 1500, 1000), r)
    }

    @Test
    fun `no se puede mover la foto dejando huecos en el marco`() {
        val e = Encuadre.escalaMinima(w, h, 500f)
        // Se intenta llevar la foto muy a la derecha y abajo: se queda pegada al borde izquierdo/superior del marco.
        val (cx, cy) = Encuadre.limitar(5000f, 5000f, w, h, e, marco)
        assertEquals(100f + 500f, cx, 0.01f) // medio ancho (500) desde el borde izquierdo
        assertEquals(300f + 250f, cy, 0.01f) // en vertical no hay margen: centrada
        assertEquals(Recorte(0, 0, 1000, 1000), Encuadre.recorte(w, h, e, cx, cy, marco))
    }

    @Test
    fun `con zoom el recorte es mas pequeno`() {
        val e = Encuadre.escalaMinima(w, h, 500f) * 2
        val r = Encuadre.recorte(w, h, e, 350f, 550f, marco)
        assertEquals(Recorte(750, 250, 1250, 750), r)
    }
}
