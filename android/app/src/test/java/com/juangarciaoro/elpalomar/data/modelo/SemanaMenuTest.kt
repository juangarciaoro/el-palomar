package com.juangarciaoro.elpalomar.data.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SemanaMenuTest {
    private val martes15 = LocalDate.of(2026, 12, 15)

    @Test fun `un martes empieza su propia semana`() =
        assertEquals(martes15, SemanaMenu.de(martes15).inicio)

    @Test fun `el lunes pertenece a la semana del martes anterior`() =
        assertEquals(martes15, SemanaMenu.de(LocalDate.of(2026, 12, 21)).inicio)

    @Test fun `el domingo tambien`() =
        assertEquals(martes15, SemanaMenu.de(LocalDate.of(2026, 12, 20)).inicio)

    @Test fun `la semana tiene 8 dias de martes a martes`() {
        val dias = SemanaMenu.de(martes15).dias
        assertEquals(8, dias.size)
        assertEquals(martes15, dias.first())
        assertEquals(LocalDate.of(2026, 12, 22), dias.last())
    }

    @Test fun `el primer martes solo tiene cena y el ultimo solo comida`() {
        val s = SemanaMenu.de(martes15)
        assertFalse(s.tieneComida(martes15))
        assertTrue(s.tieneCena(martes15))
        assertTrue(s.tieneComida(s.fin))
        assertFalse(s.tieneCena(s.fin))
        assertTrue(s.tieneComida(martes15.plusDays(3)) && s.tieneCena(martes15.plusDays(3)))
    }

    @Test fun `semanas consecutivas comparten el martes`() {
        val s = SemanaMenu.de(martes15)
        assertEquals(s.fin, s.siguiente().inicio)
    }
}
