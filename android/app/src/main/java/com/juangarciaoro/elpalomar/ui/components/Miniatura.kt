package com.juangarciaoro.elpalomar.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors

/**
 * Decodifica un JPEG en base64. Si `maxLado` > 0, lo reduce al decodificar para no gastar memoria
 * de más (las fotos grandes de recetas son de ~800 px). Devuelve null si no es válido.
 */
fun decodificarBase64(base64: String?, maxLado: Int = 0): ImageBitmap? = runCatching {
    val bytes = Base64.decode(base64 ?: return null, Base64.DEFAULT)
    val opciones = BitmapFactory.Options()
    if (maxLado > 0) {
        opciones.inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opciones)
        var muestra = 1
        while (maxOf(opciones.outWidth, opciones.outHeight) / (muestra * 2) >= maxLado) muestra *= 2
        opciones.inJustDecodeBounds = false
        opciones.inSampleSize = muestra
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opciones)?.asImageBitmap()
}.getOrNull()

/**
 * Foto pequeña y cuadrada de una receta. Sin foto, una baldosa con el rombo de la marca.
 */
@Composable
fun Miniatura(base64: String?, modifier: Modifier = Modifier, tam: Dp = 44.dp) {
    val imagen = remember(base64) { decodificarBase64(base64) }
    if (imagen != null) {
        Image(imagen, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.size(tam))
    } else {
        Box(modifier.size(tam).background(PalomarColors.Linea), contentAlignment = Alignment.Center) {
            Iconos.Seccion("varios", PalomarColors.Cobalto.copy(alpha = 0.4f), tam = tam * 0.4f)
        }
    }
}
