package com.juangarciaoro.elpalomar.data.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class BebeTest {
    private val zona = ZoneId.of("Europe/Madrid")
    private val hoy = LocalDate.of(2026, 12, 19)

    /** Instante a las hh:mm del día `d` (por defecto hoy; -1 = ayer). */
    private fun a(hhmm: String, d: Long = 0): Instant {
        val (h, m) = hhmm.split(":").map { it.toInt() }
        return hoy.plusDays(d).atTime(h, m).atZone(zona).toInstant()
    }

    private fun toma(hhmm: String, d: Long = 0, ml: Int? = null) = Toma("t$hhmm$d", a(hhmm, d), "u", "Juan", ml)
    private fun sueno(id: String, ini: Instant, fin: Instant?) = Sueno(id, ini, fin, "u", "Laura")

    // ─── Ajustes ───

    @Test fun configPorDefectoApagadaYSeLlamaBebe() {
        val c = ConfigBebe.desdeMapa(null)
        assertFalse(c.activo)
        assertFalse(c.ml)
        assertEquals("Bebé", c.titulo)
    }

    @Test fun configIdaYVuelta() {
        val c = ConfigBebe(true, "Lucía", LocalDate.of(2026, 6, 10), ml = true)
        assertEquals(c, ConfigBebe.desdeMapa(c.aMapa()))
        assertEquals("Lucía", c.titulo)
        assertEquals("Bebé", ConfigBebe(true, "  ").titulo)
    }

    @Test fun edad() {
        val n = LocalDate.of(2026, 6, 10)
        assertEquals("1 día", ConfigBebe.edad(n, n.plusDays(1)))
        assertEquals("3 semanas", ConfigBebe.edad(n, n.plusDays(22)))
        assertEquals("1 mes", ConfigBebe.edad(n, n.plusMonths(1)))
        assertEquals("6 meses", ConfigBebe.edad(n, hoy))
        assertEquals("1 año", ConfigBebe.edad(n, n.plusYears(1)))
        assertEquals("1 año y 2 meses", ConfigBebe.edad(n, n.plusYears(1).plusMonths(2)))
        assertNull(ConfigBebe.edad(n, n.minusDays(1)))
    }

    // ─── Tomas ───

    @Test fun estadisticasDelDiaCuentanDesdeLaUltimaDeAyer() {
        val tomas = listOf(toma("21:30", -1), toma("00:50"), toma("04:10"), toma("07:30"), toma("11:20"), toma("14:00"))
        val d = EstadisticasTomas.dia(hoy, tomas, zona)
        assertEquals(5, d.numero)
        assertEquals(listOf(200L, 200L, 200L, 230L, 160L), d.intervalos)
        assertEquals(198L, d.media)
        assertEquals(230L, d.masLarga)
    }

    @Test fun tomasDeOtrosDiasNoCuentan() {
        val tomas = listOf(toma("10:00", -1), toma("23:59", -1), toma("00:00", 1))
        val d = EstadisticasTomas.dia(hoy, tomas, zona)
        assertEquals(0, d.numero)
        assertNull(d.media)
    }

    @Test fun intervalosDeMasDeDoceHorasNoCuentan() {
        val d = EstadisticasTomas.dia(hoy, listOf(toma("08:00", -1), toma("09:00"), toma("12:00")), zona)
        assertEquals(listOf(180L), d.intervalos)
    }

    @Test fun semanaDeSieteDiasEnOrden() {
        val s = EstadisticasTomas.semana(hoy, listOf(toma("10:00"), toma("10:00", -6), toma("10:00", -7)), zona)
        assertEquals(7, s.size)
        assertEquals(hoy.minusDays(6), s.first().fecha)
        assertEquals(1, s.first().numero)
        assertEquals(1, s.last().numero)
    }

    @Test fun mlTotal() {
        assertEquals(210, EstadisticasTomas.dia(hoy, listOf(toma("08:00", ml = 90), toma("11:00", ml = 120), toma("14:00")), zona).mlTotal)
    }

    // ─── Sueño ───

    private val ahora = a("16:40")
    private val suenos = listOf(
        sueno("noche", a("21:40", -1), a("07:10")),
        sueno("s1", a("08:30"), a("09:15")),
        sueno("s2", a("11:45"), a("13:05")),
        sueno("curso", a("15:10"), null),
    )

    @Test fun totalDelDiaPartidoAMedianocheYConElSuenoEnCurso() {
        val d = EstadisticasSueno.dia(hoy, suenos, ahora, zona)
        // 7 h 10 (desde las 00:00) + 45 min + 1 h 20 + 1 h 30 en curso = 10 h 45
        assertEquals(645L, d.total)
        assertEquals(570L, d.masLargo) // la noche entera: 9 h 30
        // s1 (8:30–9:15) toca la franja de noche: es noche, no siesta. Siestas: s2 y la que está en curso.
        assertEquals(2, d.siestas)
        assertEquals(setOf("noche", "s1"), d.nocturnos)
        assertEquals(listOf("noche", "s1"), d.noche?.suenos?.map { it.id })
        assertEquals(570L + 45L, d.noche?.minutos) // la suma de sus sueños enteros
    }

    @Test fun laNocheQueEmpiezaHoyCuentaParaMananaYNoEsSiesta() {
        val conNoche = suenos.map { if (it.id == "curso") it.copy(fin = a("16:00")) else it } +
            sueno("nocheHoy", a("21:00"), a("06:30", 1))
        val hoyD = EstadisticasSueno.dia(hoy, conNoche, a("12:00", 1), zona)
        assertEquals(2, hoyD.siestas) // s2 y la de las 15:10; ni la noche de ayer, ni s1, ni la de esta noche
        assertTrue("nocheHoy" in hoyD.nocturnos)
        assertEquals(645L - 40 + 180, hoyD.total) // la siesta acabó a las 16:00 y de 21:00 a 24:00 son 3 h
        val manana = EstadisticasSueno.dia(hoy.plusDays(1), conNoche, a("12:00", 1), zona)
        assertEquals(listOf("nocheHoy"), manana.noche?.suenos?.map { it.id })
        assertEquals(570L, manana.noche?.minutos)
        assertEquals(0, manana.siestas)
    }

    @Test fun franjaDeNocheDe22A9() {
        fun deNoche(ini: Instant, fin: Instant) = EstadisticasSueno.nocheDe(sueno("x", ini, fin), ahora, zona)
        assertNull(deNoche(a("21:00"), a("21:55"))) // no llega a las 22:00
        assertNull(deNoche(a("21:00"), a("22:00"))) // acabar justo a las 22:00 no la toca
        assertEquals(hoy.plusDays(1), deNoche(a("21:30"), a("22:10"))) // la toca por poco: noche de mañana
        assertEquals(hoy.plusDays(1), deNoche(a("21:50"), a("22:05")))
        assertEquals(hoy, deNoche(a("08:59"), a("10:00"))) // empieza antes de las 9:00
        assertNull(deNoche(a("09:00"), a("10:00"))) // empezar justo a las 9:00 no la toca
        assertEquals(hoy, deNoche(a("03:10"), a("04:00"))) // un despertar en mitad de la noche
        assertEquals(hoy.plusDays(1), deNoche(a("20:30"), a("23:00"))) // empiece cuando empiece
        assertNull(deNoche(a("13:00"), a("15:00")))
    }

    @Test fun variosTrozosSonUnaSolaNoche() {
        val trozos = listOf(
            sueno("a", a("20:45", -1), a("02:00")), // 5 h 15
            sueno("b", a("02:40"), a("06:10")), // 3 h 30
            sueno("c", a("06:50"), a("08:15")), // 1 h 25
            sueno("siesta", a("10:00"), a("11:00")),
        )
        val n = EstadisticasSueno.noche(hoy, trozos, ahora, zona)
        assertEquals(listOf("a", "b", "c"), n?.suenos?.map { it.id })
        assertEquals(315L + 210L + 85L, n?.minutos) // sin los ratos despierto
        assertEquals(2, n?.despertares) // a las 2:00 y a las 6:10; el de las 8:15 es levantarse
        assertEquals(1, EstadisticasSueno.dia(hoy, trozos, ahora, zona).siestas)
    }

    @Test fun elSuenoEnCursoDeNocheYaCuenta() {
        val enCurso = listOf(sueno("curso", a("21:30"), null))
        val ahoraNoche = a("23:00")
        assertEquals(hoy.plusDays(1), EstadisticasSueno.nocheDe(enCurso[0], ahoraNoche, zona))
        assertEquals(90L, EstadisticasSueno.noche(hoy.plusDays(1), enCurso, ahoraNoche, zona)?.minutos)
        assertEquals(0, EstadisticasSueno.noche(hoy.plusDays(1), enCurso, ahoraNoche, zona)?.despertares) // un solo sueño: ninguno
        assertEquals(0, EstadisticasSueno.dia(hoy, enCurso, ahoraNoche, zona).siestas)
        // A las 21:45 aún no ha tocado la franja: de momento, siesta.
        assertNull(EstadisticasSueno.nocheDe(enCurso[0], a("21:45"), zona))
    }

    @Test fun unaSiestaLargaAMediodiaNoEsNoche() {
        val s = listOf(sueno("larga", a("09:00"), a("13:00")))
        assertNull(EstadisticasSueno.noche(hoy, s, ahora, zona))
        assertEquals(1, EstadisticasSueno.dia(hoy, s, ahora, zona).siestas)
    }

    @Test fun enCurso() {
        assertEquals("curso", EstadisticasSueno.enCurso(suenos)?.id)
        assertNull(EstadisticasSueno.enCurso(suenos.filter { it.fin != null }))
    }

    // ─── Alimentos ───

    @Test fun alergenos() {
        assertTrue(Alergenos.esAlergeno("Huevo"))
        assertTrue(Alergenos.esAlergeno("Yema cocida"))
        assertTrue(Alergenos.esAlergeno("Pan de trigo"))
        assertTrue(Alergenos.esAlergeno("Salmón"))
        assertTrue(Alergenos.esAlergeno("Frutos secos"))
        assertTrue(Alergenos.esAlergeno("Yogures"))
        assertFalse(Alergenos.esAlergeno("Calabacín"))
        assertFalse(Alergenos.esAlergeno("Panceta"))
        assertFalse(Alergenos.esAlergeno("Plátano"))
    }

    @Test fun alimentoUltimaPruebaYVigilar() {
        val al = Alimento(
            "huevo", "Huevo", true,
            listOf(
                Prueba("a", LocalDate.of(2026, 12, 12), Cara.NEUTRA),
                Prueba("b", LocalDate.of(2026, 12, 18), Cara.NEUTRA, reaccion = true),
                Prueba("c", LocalDate.of(2026, 12, 16), Cara.ALEGRE),
            ),
        )
        assertEquals("b", al.ultima?.id)
        assertEquals(listOf("b", "c", "a"), al.historial.map { it.id })
        assertTrue(al.vigilar)
        assertFalse(al.porProbar)
        assertTrue(Alimento("x", "Mango", false, emptyList()).porProbar)
    }

    @Test fun pruebaIdaYVuelta() {
        val p = Prueba("x1", hoy, Cara.ENFADADA, true, "Rojeces")
        assertEquals(p, Prueba.desdeMapa(p.aMapa()))
        assertEquals(Cara.NEUTRA, Cara.de("rara"))
    }

    @Test fun formatoDuracion() {
        assertEquals("45 min", formatoDuracion(45))
        assertEquals("2 h 05", formatoDuracion(125))
        assertEquals("10 h 45", formatoDuracion(645))
    }
}
