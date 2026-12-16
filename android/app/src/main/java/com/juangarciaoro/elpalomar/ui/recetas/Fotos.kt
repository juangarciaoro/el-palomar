package com.juangarciaoro.elpalomar.ui.recetas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

/** Foto de receta lista para guardar: JPEG en base64, grande (~800 px) y miniatura (~200 px). */
data class FotoPreparada(val foto: String, val miniatura: String)

/**
 * Procesado de fotos de recetas (se guardan en Firestore como base64, así que deben ser pequeñas).
 */
object Fotos {
    private const val LADO_FOTO = 800
    private const val LADO_MINIATURA = 200

    /** Uri temporal donde la app de cámara dejará la foto (ver res/xml/rutas_fotos.xml). */
    fun uriParaCamara(context: Context): Uri {
        val carpeta = File(context.cacheDir, "fotos").apply { mkdirs() }
        val archivo = File(carpeta, "camara.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fotos", archivo)
    }

    /** Lado máximo de la imagen que se carga para encuadrar (suficiente para hacer zoom sin gastar mucha memoria). */
    private const val LADO_ENCUADRE = 1600

    /**
     * Lee la imagen, la endereza según su EXIF y la reduce a ~1600 px para la pantalla de encuadre.
     * Devuelve null si no se puede leer. Llamar fuera del hilo principal.
     */
    fun cargar(context: Context, uri: Uri): Bitmap? = runCatching {
        val resolver = context.contentResolver
        // 1. Tamaño original, para decodificar ya reducida y no gastar memoria.
        val opciones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opciones) }
        var muestra = 1
        while (maxOf(opciones.outWidth, opciones.outHeight) / (muestra * 2) >= LADO_ENCUADRE) muestra *= 2
        val leida = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestra })
        } ?: return null

        // 2. Girarla según la orientación EXIF (las fotos de cámara suelen venir "tumbadas").
        val grados = resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (grados == 0f) leida
        else Bitmap.createBitmap(leida, 0, 0, leida.width, leida.height, Matrix().apply { postRotate(grados) }, true)
    }.getOrNull()

    /** Recorta la parte encuadrada (`recorte`, en píxeles de `imagen`) y prepara foto y miniatura. Fuera del hilo principal. */
    fun preparar(imagen: Bitmap, recorte: Recorte): FotoPreparada {
        val l = recorte.izquierda.coerceIn(0, imagen.width - 1)
        val t = recorte.arriba.coerceIn(0, imagen.height - 1)
        val r = recorte.derecha.coerceIn(l + 1, imagen.width)
        val b = recorte.abajo.coerceIn(t + 1, imagen.height)
        val recortada = Bitmap.createBitmap(imagen, l, t, r - l, b - t)
        return FotoPreparada(
            foto = aBase64(reducir(recortada, LADO_FOTO), calidad = 80),
            miniatura = aBase64(reducir(recortada, LADO_MINIATURA), calidad = 70),
        )
    }

    private fun reducir(b: Bitmap, lado: Int): Bitmap {
        val escala = lado.toFloat() / maxOf(b.width, b.height)
        if (escala >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * escala).toInt(), (b.height * escala).toInt(), true)
    }

    private fun aBase64(b: Bitmap, calidad: Int): String {
        val salida = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.JPEG, calidad, salida)
        return Base64.encodeToString(salida.toByteArray(), Base64.NO_WRAP)
    }
}
