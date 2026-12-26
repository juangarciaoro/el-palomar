package com.juangarciaoro.elpalomar.reloj

import com.juangarciaoro.elpalomar.data.modelo.ConfigBebe
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Seccion
import com.juangarciaoro.elpalomar.data.modelo.Sueno
import com.juangarciaoro.elpalomar.data.modelo.Toma
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class EstadoParaRelojTest {
    private fun item(id: String, seccion: String, cogido: Boolean = false) = ItemLista(id, id.uppercase(), null, seccion, 1, cogido, null, null)

    @Test
    fun compraAgrupadaComoEnLaApp() {
        val secciones = listOf(Seccion("varios", "Varios", "varios", 9), Seccion("fruta", "Fruta", "fresco", 1), Seccion("carne", "Carne", "carne", 2))
        val items = listOf(item("a", "varios"), item("b", "fruta", cogido = true), item("c", "fruta"), item("d", "borrada"))
        val compra = EstadoParaReloj.compra(secciones, items)
        assertEquals(listOf("Fruta", "Varios", "Otros"), compra.map { it.nombre })
        assertEquals(listOf("c", "b"), compra[0].productos.map { it.id }) // pendiente antes que cogido
        assertEquals(true, compra[0].productos[1].cogido)
    }

    @Test
    fun bebe() {
        val config = ConfigBebe(activo = true, nombre = "El Silve")
        val t = Instant.parse("2026-12-26T10:00:00Z")
        val tomas = listOf(Toma("1", t, "u", "Juan"), Toma("2", t.plusSeconds(3600), "u", "Juan"))
        val dormido = listOf(Sueno("s1", t, t.plusSeconds(600), "u", "J"), Sueno("s2", t.plusSeconds(7200), null, "u", "J"))
        val b = EstadoParaReloj.bebe(config, tomas, dormido)
        assertEquals("El Silve", b.nombre)
        assertEquals(t.plusSeconds(3600).toEpochMilli(), b.ultimaToma)
        assertEquals(t.plusSeconds(7200).toEpochMilli(), b.dormidoDesde)
        assertNull(b.despiertoDesde)
        val despierto = EstadoParaReloj.bebe(config, tomas, dormido.take(1))
        assertNull(despierto.dormidoDesde)
        assertEquals(t.plusSeconds(600).toEpochMilli(), despierto.despiertoDesde)
        // Sin la sección Bebé no se manda.
        assertNull(EstadoParaReloj.crear("H", emptyList(), emptyList(), ConfigBebe(), tomas, dormido, 0).bebe)
    }
}
