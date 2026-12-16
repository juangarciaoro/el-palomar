package com.juangarciaoro.elpalomar.data.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TemporadaTest {
    // Acelga real: enero-abril y octubre-diciembre; óptima en invierno.
    private val acelga = ProductoTemporada(
        "acelga", "Acelga", CategoriaTemporada.VERDURAS,
        meses = setOf(1, 2, 3, 4, 10, 11, 12), optimo = setOf(1, 2, 11, 12),
    )

    @Test
    fun fueraDeTemporada() = assertNull(acelga.estadoEn(7))

    @Test
    fun enSuPunto() = assertEquals(EstadoTemporada.OPTIMO, acelga.estadoEn(12))

    @Test
    fun entrando() = assertEquals(EstadoTemporada.ENTRANDO, acelga.estadoEn(10))

    @Test
    fun saliendo() = assertEquals(EstadoTemporada.SALIENDO, acelga.estadoEn(4))

    @Test
    fun plena() = assertEquals(EstadoTemporada.PLENA, acelga.estadoEn(3))

    @Test
    fun todoElAnioSinOptimoEsPlena() {
        val p = ProductoTemporada("x", "X", CategoriaTemporada.FRUTAS, (1..12).toSet(), emptySet())
        assertEquals(EstadoTemporada.PLENA, p.estadoEn(1))
        assertEquals(EstadoTemporada.PLENA, p.estadoEn(12))
    }

    @Test
    fun categoriaDesconocida() = assertEquals(CategoriaTemporada.VERDURAS, CategoriaTemporada.de("otra"))
}
