package com.juangarciaoro.elpalomar.data.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class InformeBebeTest {
    private val zona = ZoneId.of("Europe/Madrid")
    private val d1 = LocalDate.of(2026, 12, 20)
    private val d2 = LocalDate.of(2026, 12, 21)
    private fun i(fecha: LocalDate, h: Int, m: Int = 0): Instant = fecha.atTime(h, m).atZone(zona).toInstant()
    private fun toma(id: String, fecha: LocalDate, h: Int, m: Int = 0, ml: Int? = null) = Toma(id, i(fecha, h, m), "u", "Juan", ml)
    private fun sueno(id: String, ini: Instant, fin: Instant?) = Sueno(id, ini, fin, "u", "Juan")
    private val ahora = i(d2, 23, 0)

    @Test
    fun cuentaTomasSuenoYFranja() {
        val tomas = listOf(
            toma("0", d1.minusDays(1), 23), // la víspera: da el primer intervalo
            toma("a", d1, 2), toma("b", d1, 5, ml = 120), toma("c", d1, 8, ml = 150),
            toma("d", d2, 9),
        )
        val suenos = listOf(
            sueno("n", i(d1.minusDays(1), 21), i(d1, 7)), // noche del 20
            sueno("s1", i(d1, 13), i(d1, 14, 30)), // siesta
            sueno("s2", i(d1, 17), i(d1, 17, 45)), // siesta
        )
        val inf = InformeBebe.calcular(d1, d2, tomas, suenos, emptyList(), ahora, zona)
        val dia = inf.dias[0]
        assertEquals(3, dia.tomas)
        assertEquals(180L, dia.mediaEntreTomas)
        assertEquals(270, dia.ml)
        assertEquals(600L, dia.noche)
        assertEquals(0, dia.despertares)
        assertEquals(135L, dia.siestas)
        assertEquals(2, dia.numeroSiestas)
        assertEquals(listOf(0..420, 780..870, 1020..1065), dia.dormido)
        assertEquals(listOf(120, 300, 480), dia.horasTomas)
        // El 21 solo una toma (25 h después: no cuenta como intervalo) y nada de sueño.
        assertEquals(1, inf.dias[1].tomas)
        assertNull(inf.dias[1].mediaEntreTomas)
        // Las medias solo con días que tienen algo apuntado.
        assertEquals(2.0, inf.tomasAlDia!!, 0.001)
        assertEquals(735L, inf.suenoAlDia)
        assertEquals(270, inf.mlAlDia)
        // El 21 no tiene noche: no cuenta para la media de despertares.
        assertNull(inf.dias[1].despertares)
        assertEquals(0.0, inf.despertaresPorNoche!!, 0.001)
    }

    @Test
    fun mediaDeDespertares() {
        val suenos = listOf(
            sueno("a", i(d1.minusDays(1), 21), i(d1, 2)), sueno("b", i(d1, 3), i(d1, 5)), sueno("c", i(d1, 5, 30), i(d1, 8)), // 2
            sueno("d", i(d1, 21), i(d2, 4)), sueno("e", i(d2, 4, 20), i(d2, 7)), // 1
        )
        val inf = InformeBebe.calcular(d1, d2, emptyList(), suenos, emptyList(), ahora, zona)
        assertEquals(listOf(2, 1), inf.dias.map { it.despertares })
        assertEquals(1.5, inf.despertaresPorNoche!!, 0.001)
    }

    @Test
    fun empiezaEnElPrimerDiaConDatos() {
        val inf = InformeBebe.calcular(d1.minusDays(5), d2, listOf(toma("a", d2, 10)), emptyList(), emptyList(), ahora, zona)
        assertEquals(d2, inf.desde)
        assertEquals(listOf(d2), inf.dias.map { it.fecha })
        // Sin nada apuntado, se queda el periodo pedido.
        assertEquals(d1, InformeBebe.calcular(d1, d2, emptyList(), emptyList(), emptyList(), ahora, zona).desde)
    }

    @Test
    fun alimentosNuevosYReacciones() {
        val antes = Alimento("pera", "Pera", false, listOf(Prueba("1", d1.minusDays(10), Cara.ALEGRE), Prueba("2", d2, Cara.NEUTRA, reaccion = true, nota = "granitos")))
        val nuevo = Alimento("huevo", "Huevo", true, listOf(Prueba("3", d1, Cara.ENFADADA)))
        val porProbar = Alimento("kiwi", "Kiwi", false, emptyList())
        val inf = InformeBebe.calcular(d1, d2, emptyList(), emptyList(), listOf(antes, nuevo, porProbar), ahora, zona)
        assertEquals(listOf("Huevo"), inf.nuevos.map { it.alimento.nombre })
        assertEquals(listOf("granitos"), inf.reacciones.map { it.prueba.nota })
        assertNull(inf.tomasAlDia)
    }
}
