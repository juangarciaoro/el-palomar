package com.juangarciaoro.elpalomar.data.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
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

    // ─── inicio configurable ───

    private val lunesCena = InicioSemana(DayOfWeek.MONDAY, Franja.CENA)
    private val lunesComida = InicioSemana(DayOfWeek.MONDAY, Franja.COMIDA)
    private val lunes14 = LocalDate.of(2026, 12, 14)

    @Test fun `empezando el lunes en la cena va de lunes a lunes (8 dias)`() {
        val s = SemanaMenu.de(LocalDate.of(2026, 12, 16), lunesCena)
        assertEquals(lunes14, s.inicio)
        assertEquals(8, s.dias.size)
        assertFalse(s.tieneComida(lunes14))
        assertTrue(s.tieneCena(lunes14))
        assertTrue(s.tieneComida(s.fin))
        assertFalse(s.tieneCena(s.fin))
        assertEquals(s.fin, s.siguiente().inicio)
    }

    @Test fun `empezando el lunes en la comida va de lunes a domingo completos (7 dias)`() {
        val s = SemanaMenu.de(LocalDate.of(2026, 12, 20), lunesComida)
        assertEquals(lunes14, s.inicio)
        assertEquals(7, s.dias.size)
        assertEquals(LocalDate.of(2026, 12, 20), s.fin)
        assertTrue(s.dias.all { s.tieneComida(it) && s.tieneCena(it) })
        assertEquals(s.fin.plusDays(1), s.siguiente().inicio)
    }

    @Test fun `el final es la franja anterior al siguiente inicio`() {
        assertEquals(DayOfWeek.MONDAY, lunesCena.finDia); assertEquals(Franja.COMIDA, lunesCena.finFranja)
        assertEquals(DayOfWeek.SUNDAY, lunesComida.finDia); assertEquals(Franja.CENA, lunesComida.finFranja)
        assertEquals("del lunes (cena) al lunes siguiente (comida)", lunesCena.describir())
        assertEquals("del lunes (comida) al domingo (cena)", lunesComida.describir())
    }

    @Test fun `cada comida cae en una sola semana`() {
        // Recorre 3 semanas seguidas con cada configuración y cuenta cuántas veces sale cada franja.
        for (config in listOf(InicioSemana.PREDETERMINADA, lunesCena, lunesComida, InicioSemana(DayOfWeek.SUNDAY, Franja.COMIDA))) {
            val primera = SemanaMenu.de(lunes14, config)
            val semanas = listOf(primera, primera.siguiente(), primera.siguiente().siguiente())
            val desde = primera.siguiente().inicio; val hasta = desde.plusDays(6)
            var f = desde
            while (f <= hasta) {
                assertEquals("comida $f con $config", 1, semanas.count { it.tieneComida(f) })
                assertEquals("cena $f con $config", 1, semanas.count { it.tieneCena(f) })
                f = f.plusDays(1)
            }
        }
    }

    @Test fun `sin configuracion o con datos raros se usa martes cena`() {
        assertEquals(InicioSemana.PREDETERMINADA, InicioSemana.desdeMapa(null))
        assertEquals(InicioSemana.PREDETERMINADA, InicioSemana.desdeMapa(mapOf("dia" to 9, "franja" to "cena")))
        assertEquals(lunesComida, InicioSemana.desdeMapa(lunesComida.aMapa()))
        assertEquals(lunesCena, InicioSemana.desdeMapa(mapOf("dia" to 1L, "franja" to "cena")))
    }
}
