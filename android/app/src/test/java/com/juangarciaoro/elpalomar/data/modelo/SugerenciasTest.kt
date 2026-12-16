package com.juangarciaoro.elpalomar.data.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SugerenciasTest {
    private val hoy = LocalDate.of(2026, 12, 17) // diciembre

    private fun t(nombre: String, meses: IntRange, optimo: Set<Int> = emptySet()) =
        ProductoTemporada(nombre.lowercase(), nombre, CategoriaTemporada.VERDURAS, meses.toSet(), optimo)
    private fun t(nombre: String, meses: Set<Int>, optimo: Set<Int> = emptySet()) =
        ProductoTemporada(nombre.lowercase(), nombre, CategoriaTemporada.VERDURAS, meses, optimo)

    private val temporada = listOf(
        t("Alcachofa", setOf(11, 12, 1, 2, 3, 4), optimo = setOf(12, 1)),
        t("Puerro", setOf(10, 11, 12, 1, 2, 3)),
        t("Tomate", 6..9, optimo = setOf(7, 8)),
        t("Pepino", 5..9),
        t("Repollo", setOf(10, 11, 12, 1, 2, 3)),
        t("Cebolla", 1..12),
        t("Limón", setOf(11, 12, 1, 2, 3, 4, 5, 6), optimo = setOf(12)),
    )

    private fun receta(id: String, momento: Momento = Momento.AMBOS, usosComida: Int = 0, vararg ings: String) =
        Receta(id, id.replaceFirstChar { it.uppercase() }, "", momento, ings.map { Ingrediente(it, "", null) }, null, false, null, null, usosComida = usosComida)

    private val alcachofas = receta("alcachofas", ings = arrayOf("Alcachofas", "Jamón"))
    private val gazpacho = receta("gazpacho", ings = arrayOf("Tomate pera", "Pepino", "Ajo"))
    private val lentejas = receta("lentejas", usosComida = 9, ings = arrayOf("Lentejas", "Cebolla"))
    private val cocido = receta("cocido", ings = arrayOf("Col", "Garbanzos"))
    private val ensalada = receta("ensalada", momento = Momento.CENA, ings = arrayOf("Puerro"))

    private fun hueco(id: String) = Hueco(TipoHueco.RECETA, id, id)

    @Test fun `la temporada suma lo que esta en su punto y resta lo que esta fuera`() {
        assertEquals(TemporadaReceta(listOf("alcachofas"), emptyList(), emptyList()), Sugerencias.temporadaDe(alcachofas, temporada, 12))
        val g = Sugerencias.temporadaDe(gazpacho, temporada, 12)
        assertEquals(listOf("tomate pera", "pepino"), g.fuera)
        assertEquals(-4, g.puntos)
        // En julio: tomate en su punto (+2) y pepino en temporada (+1); el ajo no está en el catálogo.
        assertEquals(3, Sugerencias.temporadaDe(gazpacho, temporada, 7).puntos)
    }

    @Test fun `lo que hay todo el año y los condimentos no cuentan, y los alias casan`() {
        assertEquals(0, Sugerencias.temporadaDe(lentejas, temporada, 12).puntos)
        assertEquals(0, Sugerencias.temporadaDe(receta("bizcocho", ings = arrayOf("Limón", "Harina")), temporada, 12).puntos)
        assertEquals(listOf("col"), Sugerencias.temporadaDe(cocido, temporada, 12).enTemporada)
    }

    @Test fun `primero lo de temporada, luego la costumbre, y lo de fuera al final`() {
        val orden = Sugerencias.ordenar(listOf(gazpacho, lentejas, alcachofas, cocido), hoy, Franja.COMIDA, emptyList(), temporada)
        assertEquals(listOf("alcachofas", "cocido", "lentejas", "gazpacho"), orden.map { it.receta.id })
    }

    @Test fun `lo comido hace menos de dos semanas baja y no se sugiere`() {
        val historial = listOf(DiaMenu(hoy.minusDays(5), hueco("alcachofas"), null))
        val orden = Sugerencias.ordenar(listOf(alcachofas, lentejas), hoy, Franja.COMIDA, historial, temporada)
        assertEquals(listOf("lentejas", "alcachofas"), orden.map { it.receta.id })
        assertTrue(orden.last().reciente)
        assertEquals(listOf("lentejas"), Sugerencias.sugerencias(orden, Franja.COMIDA).map { it.receta.id })
        assertTrue(orden.last().motivo.contains("hace 5 días"))
    }

    @Test fun `el propio hueco no cuenta como repetido`() {
        val historial = listOf(DiaMenu(hoy, hueco("alcachofas"), null))
        val orden = Sugerencias.ordenar(listOf(alcachofas), hoy, Franja.COMIDA, historial, temporada)
        assertFalse(orden.single().reciente)
    }

    @Test fun `tambien cuenta si ya esta planificada unos dias despues`() {
        val historial = listOf(DiaMenu(hoy.plusDays(3), null, hueco("alcachofas")))
        assertTrue(Sugerencias.ordenar(listOf(alcachofas), hoy, Franja.COMIDA, historial, temporada).single().reciente)
    }

    @Test fun `las que no encajan con la franja van al final y no se sugieren`() {
        val orden = Sugerencias.ordenar(listOf(ensalada, lentejas), hoy, Franja.COMIDA, emptyList(), temporada)
        assertEquals("ensalada", orden.last().receta.id)
        assertEquals(listOf("lentejas"), Sugerencias.sugerencias(orden, Franja.COMIDA).map { it.receta.id })
    }

    @Test fun `el motivo explica por que sale`() {
        val historial = listOf(DiaMenu(hoy.minusDays(42), hueco("alcachofas"), null))
        val orden = Sugerencias.ordenar(listOf(alcachofas, lentejas, gazpacho), hoy, Franja.COMIDA, historial, temporada)
        val porId = orden.associateBy { it.receta.id }
        assertEquals("de temporada: alcachofas · hace 6 semanas", porId.getValue("alcachofas").motivo)
        assertEquals("la hacéis a menudo en comida", porId.getValue("lentejas").motivo)
        assertEquals("fuera de temporada: tomate pera, pepino", porId.getValue("gazpacho").motivo)
    }

    @Test fun `cuando fue`() {
        assertEquals("ayer", Sugerencias.cuandoFue(1))
        assertEquals("hace 9 días", Sugerencias.cuandoFue(9))
        assertEquals("hace 3 semanas", Sugerencias.cuandoFue(21))
    }
}
