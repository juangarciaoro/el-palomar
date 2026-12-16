package com.juangarciaoro.elpalomar.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.juangarciaoro.elpalomar.R

/** Barlow Condensed: títulos, etiquetas y números (estilo cartel de mercado). */
val Barlow = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
    Font(R.font.barlow_condensed_extrabold, FontWeight.ExtraBold),
)

/** Archivo: texto corrido y nombres de elementos. */
val Archivo = FontFamily(
    Font(R.font.archivo_regular, FontWeight.Normal),
    Font(R.font.archivo_medium, FontWeight.Medium),
    Font(R.font.archivo_semibold, FontWeight.SemiBold),
)

/**
 * Estilos de texto de la app. Los de Barlow se muestran en MAYÚSCULAS:
 * aplicar `.uppercase()` al texto (Compose no tiene text-transform).
 */
object PalomarType {
    /** Título grande de cada pantalla, en la cabecera cobalto. */
    val TituloPantalla = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.ExtraBold, fontSize = 52.sp, lineHeight = 48.sp)

    /** Cabecera de sección (categoría, grupo). */
    val Seccion = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 19.sp, letterSpacing = 0.04.em)

    /** Etiquetas pequeñas: "COMIDA", "CENA", pestañas. */
    val Etiqueta = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.06.em)

    /** Pestañas de la barra inferior. */
    val Pestana = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.04.em)

    /** Números destacados (unidades, contadores, día del mes). */
    val Numero = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 20.sp)

    /** Botones. */
    val Boton = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 0.04.em)

    /** Texto principal de un elemento de lista. */
    val Cuerpo = TextStyle(fontFamily = Archivo, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 22.sp)

    /** Texto secundario, notas. */
    val Nota = TextStyle(fontFamily = Archivo, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)

    /** Subtítulo en la cabecera ("El Palomar · martes 15"). */
    val Subtitulo = TextStyle(fontFamily = Archivo, fontWeight = FontWeight.Medium, fontSize = 13.sp)
}
