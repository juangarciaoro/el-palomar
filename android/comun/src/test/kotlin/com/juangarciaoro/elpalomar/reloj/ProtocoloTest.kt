package com.juangarciaoro.elpalomar.reloj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProtocoloTest {
    private val estado = EstadoReloj(
        hogar = "El Palomar",
        compra = listOf(
            SeccionReloj("Fruta", listOf(ProductoReloj("a", "Plátanos", 2, false), ProductoReloj("b", "Kiwis", 1, true))),
            SeccionReloj("Varios", listOf(ProductoReloj("c", "Pañales «talla 3»", 1, false))),
        ),
        bebe = BebeReloj("El Silve", ultimaToma = 1_766_000_000_000, dormidoDesde = null, despiertoDesde = 1_766_000_600_000),
        hora = 1_766_001_000_000,
    )

    @Test
    fun idaYVuelta() {
        assertEquals(estado, Protocolo.deJson(Protocolo.aJson(estado)))
        val sinBebe = estado.copy(bebe = null)
        assertEquals(sinBebe, Protocolo.deJson(Protocolo.aJson(sinBebe)))
        val conProblema = EstadoReloj(problema = Problema.SIN_HOGAR)
        assertEquals(conProblema, Protocolo.deJson(Protocolo.aJson(conProblema)))
    }

    @Test
    fun pendientes() {
        assertEquals(2, estado.pendientes)
        assertEquals(listOf("Plátanos", "Pañales «talla 3»"), estado.nombresPendientes)
    }

    @Test
    fun textoRotoEsError() {
        assertEquals(Problema.ERROR, Protocolo.deJson("no es json").problema)
    }

    @Test
    fun marcar() {
        assertEquals(Marcar("x", true), Protocolo.marcarDeJson(Protocolo.aJson(Marcar("x", true))))
        assertNull(Protocolo.marcarDeJson("{}"))
    }

    @Test
    fun textos() {
        assertEquals("45 min", TextosReloj.duracion(45))
        assertEquals("2 h 05", TextosReloj.duracion(125))
        assertEquals("Ahora mismo", TextosReloj.hace(0, 30_000))
        assertEquals("Hace 1 h 00", TextosReloj.hace(0, 3_600_000))
    }
}
