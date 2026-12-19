package com.juangarciaoro.elpalomar.data.modelo

import java.text.Normalizer

/**
 * Normalización de nombres. Debe dar los mismos resultados que
 * scripts/migracion-v2/normalizacion.js (y que custom_components/el_palomar/normalizacion.py, la
 * de la integración de Home Assistant) para que los datos migrados, los nuevos y los de Alexa casen.
 */
object Normalizacion {
    private val EMOJI = Regex("[\\p{So}\\p{Cs}\\uFE0F\\u200B-\\u200D\\u2060]")
    private val DIACRITICOS = Regex("\\p{Mn}+")
    private val NO_ALFANUM = Regex("[^a-z0-9ñ ]")
    private val ESPACIOS = Regex("\\s+")
    private val CONECTORES = setOf("de", "del")

    /** Quita emojis y espacios sobrantes. */
    fun limpiar(s: String): String = s.replace(EMOJI, "").replace(ESPACIOS, " ").trim()

    /** Primera letra en mayúscula. */
    fun capitalizar(s: String): String = s.replaceFirstChar { it.titlecase(java.util.Locale.forLanguageTag("es-ES")) }

    /** Minúsculas, sin acentos ni signos: para buscar ("Brócoli" → "brocoli"). */
    fun normalizar(s: String): String {
        val sinAcentos = Normalizer.normalize(limpiar(s).lowercase(), Normalizer.Form.NFD)
            .replace(DIACRITICOS, "")
        return sinAcentos.replace(NO_ALFANUM, " ").replace(ESPACIOS, " ").trim()
    }

    /** Clave para detectar duplicados: además ignora plurales simples y "de"/"del". */
    fun clave(s: String): String =
        normalizar(s).split(' ').filter { it.isNotEmpty() && it !in CONECTORES }.joinToString(" ") { singular(it) }

    /** Id de documento a partir de un nombre ("Cebolla roja" → "cebolla-roja"). */
    fun slug(s: String): String = normalizar(s).replace(' ', '-').take(80).ifEmpty { "sin-nombre" }

    private fun singular(w: String): String {
        if (w.length <= 3 || !w.endsWith('s')) return w
        var r = w.dropLast(1)
        if (r.length > 4 && r.endsWith('e') && r[r.length - 2] in "lnrdz") r = r.dropLast(1)
        return r
    }
}
