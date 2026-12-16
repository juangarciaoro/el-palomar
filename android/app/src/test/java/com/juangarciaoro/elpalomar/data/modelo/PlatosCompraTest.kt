package com.juangarciaoro.elpalomar.data.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PlatosCompraTest {
    private val martes15 = LocalDate.of(2026, 12, 15)
    private val semana = SemanaMenu.de(martes15) // martes cena → martes 22 comida

    private fun ing(nombre: String, productoId: String? = null) = Ingrediente(nombre, "", productoId)
    private fun receta(id: String, nombre: String, vararg ings: Ingrediente) =
        Receta(id, nombre, "", Momento.AMBOS, ings.toList(), null, false, null, null)
    private fun item(id: String, nombre: String, productoId: String? = null) =
        ItemLista(id, nombre, productoId, "varios", 1, false, null, null)
    private fun r(id: String) = Hueco(TipoHueco.RECETA, id, "")
    private fun dia(d: Int, comida: Hueco? = null, cena: Hueco? = null) = DiaMenu(LocalDate.of(2026, 12, d), comida, cena)

    private val recetas = listOf(
        receta("lentejas", "Lentejas", ing("Cebolla"), ing("Lentejas")),
        receta("arroz", "Arroz campero", ing("Cebollas"), ing("Arroz", "arroz-redondo")),
        receta("puchero", "Puchero", ing("Garbanzos")),
    ).associateBy { it.id }

    @Test fun `un producto muestra los platos que lo llevan con su dia`() {
        val dias = listOf(dia(17, comida = r("lentejas")), dia(19, cena = r("arroz")))
        val res = PlatosCompra.calcular(listOf(item("i1", "Cebolla")), dias, recetas, semana, martes15)
        assertEquals(listOf("Lentejas (jue)", "Arroz campero (sáb)"), res["i1"]!!.map { it.etiqueta })
    }

    @Test fun `un plato repetido sale una vez con todos sus dias`() {
        val dias = listOf(dia(16, cena = r("puchero")), dia(17, cena = r("puchero")), dia(18, cena = r("puchero")))
        val res = PlatosCompra.calcular(listOf(item("g", "Garbanzos")), dias, recetas, semana, martes15)
        assertEquals(listOf("Puchero (mié, jue, vie)"), res["g"]!!.map { it.etiqueta })
    }

    @Test fun `casa por producto del catalogo aunque el nombre sea distinto`() {
        val dias = listOf(dia(17, comida = r("arroz")))
        val res = PlatosCompra.calcular(listOf(item("a", "Arroz bomba", "arroz-redondo")), dias, recetas, semana, martes15)
        assertEquals(listOf("Arroz campero"), res["a"]!!.map { it.nombre })
    }

    @Test fun `los dias anteriores a hoy no cuentan`() {
        val dias = listOf(dia(16, comida = r("lentejas")), dia(18, comida = r("arroz")))
        val res = PlatosCompra.calcular(listOf(item("i1", "Cebolla")), dias, recetas, semana, LocalDate.of(2026, 12, 17))
        assertEquals(listOf("Arroz campero"), res["i1"]!!.map { it.nombre })
    }

    @Test fun `solo cuentan los huecos con receta y dentro de la semana`() {
        val dias = listOf(
            dia(17, comida = Hueco(TipoHueco.TEXTO, null, "Lentejas"), cena = Hueco(TipoHueco.SOBRAS, null, "")),
            dia(22, cena = r("lentejas")), // la cena del último martes ya es de la semana siguiente
        )
        val res = PlatosCompra.calcular(listOf(item("i1", "Cebolla")), dias, recetas, semana, martes15)
        assertNull(res["i1"])
    }

    @Test fun `un producto que no lleva ningun plato no aparece`() {
        val dias = listOf(dia(17, comida = r("lentejas")))
        val res = PlatosCompra.calcular(listOf(item("x", "Lejía")), dias, recetas, semana, martes15)
        assertTrue(res.isEmpty())
    }
}
