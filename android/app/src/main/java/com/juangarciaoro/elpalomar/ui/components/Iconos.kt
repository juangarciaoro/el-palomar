package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

/**
 * Iconos propios de trazo. No usamos emojis ni la librería de iconos de Material:
 * los iconos se dibujan aquí con el mismo grosor y remates para que formen un juego.
 */
object Iconos {
    /** Flecha "volver" (chevron izquierdo). */
    @Composable
    fun Volver(color: Color, modifier: Modifier = Modifier) {
        Canvas(modifier.size(24.dp)) {
            val w = size.width
            val trazo = 2.5.dp.toPx()
            drawLine(color, Offset(w * 0.62f, w * 0.2f), Offset(w * 0.3f, w * 0.5f), trazo, StrokeCap.Square)
            drawLine(color, Offset(w * 0.3f, w * 0.5f), Offset(w * 0.62f, w * 0.8f), trazo, StrokeCap.Square)
        }
    }
}
