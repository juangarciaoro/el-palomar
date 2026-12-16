package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Iconos propios de trazo. No usamos emojis ni la librería de iconos de Material:
 * todos se dibujan sobre una rejilla de 24×24 con el mismo grosor y remates.
 */
object Iconos {
    /** Flecha "volver" (chevron izquierdo). */
    @Composable
    fun Volver(color: Color, modifier: Modifier = Modifier) = Trazo(VOLVER, color, modifier.size(24.dp))

    @Composable
    fun Mas(color: Color, modifier: Modifier = Modifier, tam: Dp = 24.dp) = Trazo(MAS, color, modifier.size(tam), grosor = 3f)

    @Composable
    fun Menos(color: Color, modifier: Modifier = Modifier, tam: Dp = 24.dp) = Trazo(MENOS, color, modifier.size(tam), grosor = 3f)

    @Composable
    fun Check(color: Color, modifier: Modifier = Modifier, tam: Dp = 16.dp) = Trazo(CHECK, color, modifier.size(tam), grosor = 3.5f)

    /** Engranaje (Ajustes): rueda de 8 dientes con el eje en el centro. */
    @Composable
    fun Engranaje(color: Color, modifier: Modifier = Modifier, tam: Dp = 24.dp) = Trazo(ENGRANAJE, color, modifier.size(tam))

    /** Icono de una sección de la compra según su clave (ver Seccion.icono). */
    @Composable
    fun Seccion(clave: String, color: Color, modifier: Modifier = Modifier, tam: Dp = 18.dp) =
        Trazo(SECCIONES[clave] ?: SECCIONES.getValue("varios"), color, modifier.size(tam))

    /** Claves de icono disponibles para las secciones (para elegir una al editar). */
    val CLAVES_SECCION: List<String> get() = SECCIONES.keys.toList()

    private const val VOLVER = "M15 4 L7 12 L15 20"
    private const val MAS = "M12 4 V20 M4 12 H20"
    private const val MENOS = "M4 12 H20"
    private const val CHECK = "M4 12.5 L9.5 18 L20 6"
    private const val ENGRANAJE = "M18.45 9.27 L21.36 10.39 L21.36 13.61 L18.45 14.73 L18.49 14.63 L19.76 17.48 L17.48 19.76 L14.63 18.49 L14.73 18.45 L13.61 21.36 L10.39 21.36 L9.27 18.45 L9.37 18.49 L6.52 19.76 L4.24 17.48 L5.51 14.63 L5.55 14.73 L2.64 13.61 L2.64 10.39 L5.55 9.27 L5.51 9.37 L4.24 6.52 L6.52 4.24 L9.37 5.51 L9.27 5.55 L10.39 2.64 L13.61 2.64 L14.73 5.55 L14.63 5.51 L17.48 4.24 L19.76 6.52 L18.49 9.37 Z M15 12 A3 3 0 1 1 9 12 A3 3 0 1 1 15 12 Z"

    private val SECCIONES = mapOf(
        "fresco" to "M5 19 C5 10 11 5 19 5 C19 13 13 19 5 19 Z M5 19 L13 11",
        "carne" to "M15 3.5 A5.5 5.5 0 1 1 15 14.5 A5.5 5.5 0 1 1 15 3.5 Z M11 13 L5 19 M3.5 17.5 L6.5 20.5",
        "pescado" to "M2.5 12 C6.5 6 13.5 6 17.5 12 C13.5 18 6.5 18 2.5 12 Z M17.5 12 L21.5 8 L21.5 16 Z M7.5 11 L7.6 11",
        "lacteo" to "M9 3 H15 V6 L17.5 9.5 V21 H6.5 V9.5 L9 6 Z M6.5 13 H17.5",
        "pan" to "M3.5 13 C3.5 6.5 20.5 6.5 20.5 13 V19 H3.5 Z M8 10 L10 13 M12 9.5 L14 12.5 M16 10 L18 13",
        "conserva" to "M6 6 H18 V20 H6 Z M6 9.5 H18 M6 16.5 H18",
        "limpieza" to "M7 10.5 H15 V21 H7 Z M9 10.5 V6.5 H15 L17.5 8.5 M13 6.5 V4",
        "bebida" to "M10 2.5 H14 V7.5 L16.5 11 V21.5 H7.5 V11 L10 7.5 Z M7.5 15 H16.5",
        "congelado" to "M12 3 V21 M4.2 7.5 L19.8 16.5 M4.2 16.5 L19.8 7.5",
        "farmacia" to "M9 3.5 H15 V9 H20.5 V15 H15 V20.5 H9 V15 H3.5 V9 H9 Z",
        "varios" to "M12 4 L20 12 L12 20 L4 12 Z",
    )

    @Composable
    private fun Trazo(path: String, color: Color, modifier: Modifier, grosor: Float = 2.2f) {
        val ruta = remember(path) { PathParser().parsePathString(path).toPath() }
        Canvas(modifier) {
            val escala = size.minDimension / 24f
            scale(escala, escala, pivot = Offset.Zero) {
                drawPath(ruta, color, style = Stroke(width = grosor, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
