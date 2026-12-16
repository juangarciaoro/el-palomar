package com.juangarciaoro.elpalomar.data.modelo

/**
 * Al compartir desde TikTok, Instagram, un blog… llega un texto que suele llevar algo más que el enlace
 * ("Mira este vídeo de @x https://vm.tiktok.com/abc/"). Aquí se saca el primer enlace http(s).
 */
object EnlaceCompartido {
    private val URL = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)

    /** El primer enlace del texto, sin puntuación pegada al final; null si no hay ninguno. */
    fun extraer(texto: String?): String? {
        if (texto.isNullOrBlank()) return null
        return URL.find(texto)?.value?.trimEnd('.', ',', ';', ':', ')', '!', '?', '»')
    }
}
