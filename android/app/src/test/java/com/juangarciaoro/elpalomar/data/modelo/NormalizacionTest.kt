package com.juangarciaoro.elpalomar.data.modelo

import com.juangarciaoro.elpalomar.data.modelo.Normalizacion.clave
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion.limpiar
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion.normalizar
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion.slug
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Mismos casos que scripts/migracion-v2/normalizacion.test.js: ambas implementaciones deben coincidir. */
class NormalizacionTest {
    @Test fun emojis() {
        assertEquals("Lechuga", limpiar("Lechuga 🥬"))
        assertEquals("Mayonesa", limpiar("Mayonesa 🫙⚪"))
        assertEquals("Bebida", limpiar("🍶​ Bebida"))
    }

    @Test fun acentosYPlurales() {
        assertEquals(clave("Brocoli"), clave("Brócoli"))
        assertEquals(clave("berenjena"), clave("Berenjenas"))
        assertEquals(clave("Huevo"), clave("Huevos"))
        assertEquals(clave("tomate"), clave("Tomates"))
        assertEquals(clave("Limón"), clave("Limones"))
        assertNotEquals(clave("Pasta"), clave("Pasas"))
    }

    @Test fun conectores() {
        assertEquals(clave("Caldo pescado"), clave("Caldo de pescado"))
        assertEquals(clave("Pimientos del piquillo"), clave("Pimientos de piquillo"))
    }

    @Test fun slugsComoEnLaMigracion() {
        assertEquals("cebolla-roja", slug("Cebolla roja"))
        assertEquals("carniceria", slug("Carnicería"))
        assertEquals("brocoli", normalizar("Brócoli"))
    }
}
