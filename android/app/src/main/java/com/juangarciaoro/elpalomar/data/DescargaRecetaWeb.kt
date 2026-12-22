package com.juangarciaoro.elpalomar.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.juangarciaoro.elpalomar.data.modelo.LectorRecetaWeb
import com.juangarciaoro.elpalomar.data.modelo.RecetaWeb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Descarga la página de una receta y su foto (plan v2.2, punto 17). La lectura en sí está en
 * [LectorRecetaWeb]. Sin librerías: `HttpURLConnection` de Java.
 */
object DescargaRecetaWeb {
    /** Redes donde la receta va en un vídeo: no se intenta leer nada. */
    private val REDES = listOf("tiktok.com", "instagram.com", "youtube.com", "youtu.be", "facebook.com", "fb.watch", "pinterest.")

    private const val MAX_PAGINA = 3 * 1024 * 1024
    private const val MAX_FOTO = 8 * 1024 * 1024
    private const val LADO_FOTO = 1600

    /** ¿Merece la pena intentar leer este enlace? (http/https y no es una red de vídeos). */
    fun sePuedeLeer(enlace: String): Boolean {
        val host = runCatching { URI(enlace.trim()).host }.getOrNull()?.lowercase() ?: return false
        return enlace.trim().startsWith("http", ignoreCase = true) && REDES.none { host.contains(it) }
    }

    /** La receta de la página, o null si no se pudo descargar o no trae receta. */
    suspend fun receta(enlace: String): RecetaWeb? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = descargar(enlace.trim(), MAX_PAGINA) ?: return@runCatching null
            LectorRecetaWeb.leer(String(bytes.first, bytes.second))
        }.getOrNull()
    }

    /** La foto, ya reducida a ~1600 px; null si falla. */
    suspend fun foto(enlace: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = descargar(enlace, MAX_FOTO)?.first ?: return@runCatching null
            val tam = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, tam)
            var muestra = 1
            while (maxOf(tam.outWidth, tam.outHeight) / (muestra * 2) >= LADO_FOTO) muestra *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = muestra })
        }.getOrNull()
    }

    /** Descarga (siguiendo hasta 5 redirecciones) y devuelve los bytes y su juego de caracteres. */
    private fun descargar(enlace: String, maximo: Int): Pair<ByteArray, java.nio.charset.Charset>? {
        var url = URL(enlace)
        repeat(5) {
            val con = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                // Algunas webs no responden a clientes sin nombre de navegador.
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36")
                setRequestProperty("Accept-Language", "es-ES,es;q=0.9")
            }
            try {
                when (con.responseCode) {
                    in 300..399 -> {
                        val destino = con.getHeaderField("Location") ?: return null
                        url = URL(url, destino)
                        return@repeat
                    }
                    in 200..299 -> {
                        val juego = Regex("charset=([^;\\s]+)", RegexOption.IGNORE_CASE)
                            .find(con.contentType.orEmpty())?.groupValues?.get(1)
                            ?.let { runCatching { charset(it.trim('"')) }.getOrNull() } ?: Charsets.UTF_8
                        val bytes = con.inputStream.use { entrada ->
                            val salida = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val n = entrada.read(buffer)
                                if (n < 0 || salida.size() > maximo) break
                                salida.write(buffer, 0, n)
                            }
                            salida.toByteArray()
                        }
                        return bytes to juego
                    }
                    else -> return null
                }
            } finally {
                con.disconnect()
            }
        }
        return null
    }
}
