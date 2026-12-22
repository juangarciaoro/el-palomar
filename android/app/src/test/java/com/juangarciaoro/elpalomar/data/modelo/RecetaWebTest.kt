package com.juangarciaoro.elpalomar.data.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecetaWebTest {

    private fun sep(t: String) = Ingredientes.separar(t).let { it.cantidad to it.nombre }

    @Test
    fun separaCantidadYNombre() {
        assertEquals("200 g" to "Garbanzos", sep("200 g de garbanzos"))
        assertEquals("200g" to "Garbanzos", sep("200g garbanzos"))
        assertEquals("2" to "Huevos", sep("2 huevos"))
        assertEquals("1/2" to "Cebolla", sep("1/2 cebolla"))
        assertEquals("½ kg" to "Patatas", sep("½ kg de patatas"))
        assertEquals("1,5 l" to "Caldo de pollo", sep("1,5 l de caldo de pollo"))
        assertEquals("2 cucharadas" to "Aceite de oliva", sep("2 cucharadas de aceite de oliva"))
        assertEquals("una pizca" to "Sal", sep("una pizca de sal"))
        assertEquals("Media" to "Cebolla", sep("Media cebolla").let { it.first.replaceFirstChar(Char::uppercase) to it.second })
        assertEquals("3 dientes" to "Ajo", sep("3 dientes de ajo"))
        assertEquals("2-3" to "Zanahorias", sep("2-3 zanahorias"))
        assertEquals("1 lata" to "Tomate triturado", sep("1 lata de tomate triturado"))
    }

    @Test
    fun sinCantidad() {
        assertEquals("" to "Sal", sep("Sal"))
        assertEquals("" to "Aceite de oliva virgen extra", sep("Aceite de oliva virgen extra"))
        // «un» solo cuenta como cantidad si es una palabra suelta.
        assertEquals("" to "Untable de queso", sep("untable de queso"))
    }

    @Test
    fun laPreparacionNoEntraEnElNombre() {
        assertEquals("1" to "Cebolla", sep("1 cebolla, picada fina"))
        assertEquals("100 g" to "Queso rallado", sep("100 g de queso rallado (opcional)"))
        assertEquals("" to "Perejil", sep("- Perejil"))
    }

    @Test
    fun leeLaRecetaDeUnaPagina() {
        val html = """
            <html><head>
            <script type="application/ld+json">{"@context":"https://schema.org","@type":"WebSite","name":"Blog"}</script>
            <script type="application/ld+json">
            {"@context":"https://schema.org","@graph":[
              {"@type":"Organization","name":"Blog"},
              {"@type":["Recipe"],"name":"Garbanzos con espinacas &amp; bacalao",
               "image":[{"@type":"ImageObject","url":"https://ejemplo.es/foto.jpg"}],
               "recipeIngredient":["400 g de garbanzos cocidos","200 g de espinacas","1 diente de ajo","Sal"]}
            ]}
            </script></head><body></body></html>
        """.trimIndent()
        val r = LectorRecetaWeb.leer(html)!!
        assertEquals("Garbanzos con espinacas & bacalao", r.nombre)
        assertEquals("https://ejemplo.es/foto.jpg", r.foto)
        assertEquals(listOf("Garbanzos cocidos", "Espinacas", "Ajo", "Sal"), r.ingredientes.map { it.nombre })
        assertEquals(listOf("400 g", "200 g", "1 diente", ""), r.ingredientes.map { it.cantidad })
    }

    @Test
    fun fotoComoTextoYListaDeRecetas() {
        val html = """<script type='application/ld+json'>[{"@type":"Recipe","name":"Tortilla","image":"https://e.es/t.jpg","recipeIngredient":["4 huevos"]}]</script>"""
        val r = LectorRecetaWeb.leer(html)!!
        assertEquals("Tortilla", r.nombre)
        assertEquals("https://e.es/t.jpg", r.foto)
    }

    @Test
    fun paginaSinRecetaDaNull() {
        assertNull(LectorRecetaWeb.leer("<html><body>Hola</body></html>"))
        assertNull(LectorRecetaWeb.leer("""<script type="application/ld+json">{"@type":"VideoObject","name":"Vídeo"}</script>"""))
        assertNull(LectorRecetaWeb.leer("""<script type="application/ld+json">{ roto </script>"""))
    }

    @Test
    fun nombreSinColetillas() {
        assertEquals("Bacalao al ajoarriero", LectorRecetaWeb.nombreCorto("Bacalao al ajoarriero. Receta tradicional paso a paso"))
        assertEquals("Lentejas con chorizo", LectorRecetaWeb.nombreCorto("Receta de lentejas con chorizo | Mi blog"))
        assertEquals("Pollo al curry", LectorRecetaWeb.nombreCorto("Pollo al curry - fácil y rápido"))
        assertEquals("Tortilla de patatas", LectorRecetaWeb.nombreCorto("Tortilla de patatas"))
    }

    @Test
    fun limpiaEntidadesYEtiquetas() {
        assertEquals("Lentejas de la abuela’s", LectorRecetaWeb.limpiarTexto("Lentejas <b>de la</b> abuela&#8217;s"))
    }
}
