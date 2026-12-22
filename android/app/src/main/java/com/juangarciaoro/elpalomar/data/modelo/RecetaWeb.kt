package com.juangarciaoro.elpalomar.data.modelo

import org.json.JSONArray
import org.json.JSONObject

/**
 * Receta leída de una página web (plan v2.2, punto 17).
 *
 * Casi todas las webs de recetas llevan, escondida en el HTML, la receta en el formato estándar
 * schema.org `Recipe` (un bloque `<script type="application/ld+json">`): nombre, ingredientes, foto…
 * Aquí se busca ese bloque y se saca lo que usa la app. TikTok, Instagram y páginas sin ese
 * formato devuelven null (se rellena a mano, como siempre).
 */
data class RecetaWeb(
    val nombre: String,
    val ingredientes: List<Ingrediente>,
    /** Dirección de la foto, si la página la trae. */
    val foto: String?,
)

object LectorRecetaWeb {
    private val BLOQUE = Regex(
        """<script[^>]*type\s*=\s*["']application/ld\+json["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    /** La receta de la página, o null si no trae ninguna en formato schema.org. */
    fun leer(html: String): RecetaWeb? {
        for (bloque in BLOQUE.findAll(html)) {
            val json = runCatching { aJson(bloque.groupValues[1].trim()) }.getOrNull() ?: continue
            val receta = buscarReceta(json) ?: continue
            val nombre = texto(receta.opt("name")).let(::limpiarTexto).let(::nombreCorto)
            val ingredientes = lista(receta.opt("recipeIngredient") ?: receta.opt("ingredients"))
                .map(::limpiarTexto).filter { it.isNotBlank() }
                .map(Ingredientes::separar)
                .filter { it.nombre.isNotBlank() }
            if (nombre.isBlank() && ingredientes.isEmpty()) continue
            return RecetaWeb(nombre, ingredientes, foto(receta.opt("image")))
        }
        return null
    }

    /**
     * Las webs alargan el nombre para los buscadores: «Bacalao al ajoarriero. Receta tradicional paso a paso»,
     * «Receta de lentejas con chorizo | Blog». Se deja solo el plato.
     */
    internal fun nombreCorto(nombre: String): String {
        var n = nombre
        for (corte in listOf(". ", " | ", " – ", " — ", " - ")) {
            val i = n.indexOf(corte)
            if (i >= 3) n = n.substring(0, i)
        }
        n = n.trim().trimEnd('.')
        val sinReceta = Regex("^receta (de |del )?", RegexOption.IGNORE_CASE).replace(n, "")
        if (sinReceta.length >= 3) n = sinReceta.replaceFirstChar { it.uppercase() }
        return n
    }

    private fun aJson(texto: String): Any = if (texto.startsWith("[")) JSONArray(texto) else JSONObject(texto)

    /** Busca, en profundidad, el primer objeto cuyo `@type` sea (o incluya) `Recipe`. */
    private fun buscarReceta(nodo: Any?): JSONObject? = when (nodo) {
        is JSONObject -> {
            val tipo = nodo.opt("@type")
            val esReceta = when (tipo) {
                is String -> tipo.equals("Recipe", ignoreCase = true)
                is JSONArray -> (0 until tipo.length()).any { tipo.optString(it).equals("Recipe", ignoreCase = true) }
                else -> false
            }
            if (esReceta) nodo
            else nodo.keys().asSequence().map { buscarReceta(nodo.opt(it)) }.firstOrNull { it != null }
        }
        is JSONArray -> (0 until nodo.length()).asSequence().map { buscarReceta(nodo.opt(it)) }.firstOrNull { it != null }
        else -> null
    }

    private fun texto(v: Any?): String = when (v) {
        is String -> v
        is JSONArray -> if (v.length() > 0) texto(v.opt(0)) else ""
        else -> ""
    }

    private fun lista(v: Any?): List<String> = when (v) {
        is JSONArray -> (0 until v.length()).map { texto(v.opt(it)) }
        is String -> listOf(v)
        else -> emptyList()
    }

    /** `image` puede ser un texto, una lista o un objeto `ImageObject` con `url`. */
    private fun foto(v: Any?): String? = when (v) {
        is String -> v.takeIf { it.startsWith("http") }
        is JSONArray -> (0 until v.length()).asSequence().mapNotNull { foto(v.opt(it)) }.firstOrNull()
        is JSONObject -> foto(v.opt("url") ?: v.opt("contentUrl"))
        else -> null
    }

    private val ENTIDADES = mapOf(
        "&amp;" to "&", "&quot;" to "\"", "&#39;" to "'", "&apos;" to "'", "&nbsp;" to " ",
        "&lt;" to "<", "&gt;" to ">", "&frac12;" to "½", "&frac14;" to "¼", "&frac34;" to "¾",
    )

    /** Quita etiquetas HTML y entidades (`&amp;`, `&#8217;`…) y deja un solo espacio entre palabras. */
    internal fun limpiarTexto(t: String): String {
        var s = t.replace(Regex("<[^>]+>"), " ")
        ENTIDADES.forEach { (k, v) -> s = s.replace(k, v, ignoreCase = true) }
        s = Regex("&#(x?)([0-9a-fA-F]+);").replace(s) { m ->
            val n = m.groupValues[2].toIntOrNull(if (m.groupValues[1].isNotEmpty()) 16 else 10)
            n?.let { String(Character.toChars(it)) } ?: m.value
        }
        return s.replace(Regex("\\s+"), " ").trim()
    }
}

/** Separar «200 g de garbanzos» en cantidad («200 g») y nombre («Garbanzos»). */
object Ingredientes {
    /** Número: 2 · 1,5 · 1.5 · 1/2 · ½ · 1 ½ · 2-3 · también «un», «una», «media», «dos»… */
    private const val NUMERO =
        """(?:\d+\s*/\s*\d+|\d+(?:[.,]\d+)?(?:\s*[½¼¾⅓⅔])?|[½¼¾⅓⅔]|(?:un|una|uno|medio|media|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|doce)\b)"""

    private val UNIDADES = listOf(
        "kilogramos", "kilogramo", "kilos", "kilo", "kg", "gramos", "gramo", "grs", "gr", "g",
        "mililitros", "mililitro", "ml", "centilitros", "cl", "decilitros", "dl", "litros", "litro", "l",
        "cucharadas soperas", "cucharada sopera", "cucharadas", "cucharada", "cucharaditas", "cucharadita",
        "cdas", "cda", "cdtas", "cdta", "cs", "cc",
        "tazas", "taza", "vasos", "vaso", "copas", "copa", "pizcas", "pizca", "puñados", "puñado",
        "chorritos", "chorrito", "chorros", "chorro", "dientes", "diente", "latas", "lata", "botes", "bote",
        "sobres", "sobre", "unidades", "unidad", "uds", "ud", "rodajas", "rodaja", "lonchas", "loncha",
        "rebanadas", "rebanada", "ramitas", "ramita", "ramas", "rama", "hojas", "hoja", "manojos", "manojo",
        "paquetes", "paquete", "tarrinas", "tarrina", "piezas", "pieza", "filetes", "filete", "trozos", "trozo",
        "cucharones", "cucharón", "tbsp", "tsp", "cups", "cup", "oz", "lb",
    )

    private val PATRON = Regex(
        "^(" + NUMERO + "(?:\\s*(?:-|a)\\s*" + NUMERO + ")?" +
            "(?:\\s*(?:" + UNIDADES.joinToString("|") { Regex.escape(it) } + ")\\.?(?=\\s|$))?" +
            ")\\s*(?:de\\s+|del\\s+)?(.+)$",
        RegexOption.IGNORE_CASE,
    )

    fun separar(texto: String): Ingrediente {
        val t = texto.trim().trimStart('-', '•', '*', '·').trim()
        val m = PATRON.find(t)
        val (cantidad, resto) = if (m != null && m.groupValues[2].isNotBlank()) m.groupValues[1].trim() to m.groupValues[2] else "" to t
        // Lo que va tras una coma o entre paréntesis es preparación («picada», «(opcional)»): fuera del nombre,
        // para que case con el catálogo y la compra.
        val nombre = resto.substringBefore(",").replace(Regex("\\([^)]*\\)"), " ")
            .let { Normalizacion.capitalizar(Normalizacion.limpiar(it)) }
        return Ingrediente(nombre.take(60), cantidad.take(30), null)
    }
}
