package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

/**
 * Cabecera cobalto de cada pantalla, seguida de la franja de azulejo.
 * Se dibuja bajo la barra de estado (edge-to-edge) y añade su propio margen superior.
 *
 * @param navegacion hueco opcional encima del subtítulo (p. ej. botón "volver").
 * @param accion hueco opcional a la derecha del título (contador, avatar…).
 */
@Composable
fun Cabecera(
    titulo: String,
    subtitulo: String,
    modifier: Modifier = Modifier,
    navegacion: (@Composable () -> Unit)? = null,
    accion: (@Composable () -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(PalomarColors.Marca)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 20.dp, end = 20.dp, top = if (navegacion != null) 4.dp else 22.dp, bottom = 16.dp),
        ) {
            if (navegacion != null) {
                Box(Modifier.padding(start = 0.dp)) { navegacion() }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(subtitulo, style = PalomarType.Subtitulo, color = PalomarColors.SobreMarcaSuave)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        titulo.uppercase(),
                        style = PalomarType.TituloPantalla,
                        color = PalomarColors.SobreMarca,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                if (accion != null) accion()
            }
        }
        FranjaAzulejo()
    }
}

/**
 * Franja ajedrezada de 10 dp que separa la cabecera del contenido: el "azulejo" de la marca.
 */
@Composable
fun FranjaAzulejo(
    modifier: Modifier = Modifier,
    color: Color = PalomarColors.Cobalto,
    fondo: Color = PalomarColors.Cal,
) {
    Canvas(
        modifier
            .fillMaxWidth()
            .height(10.dp)
            .background(fondo),
    ) {
        val lado = size.height / 2f
        val columnas = (size.width / lado).toInt() + 1
        for (fila in 0..1) {
            for (col in 0 until columnas) {
                if ((col + fila) % 2 == 0) {
                    drawRect(color, topLeft = Offset(col * lado, fila * lado), size = Size(lado, lado))
                }
            }
        }
    }
}

/** Ajedrezado de azulejo muy tenue: fondo para platos sin foto. */
@Composable
fun AzulejoSuave(modifier: Modifier = Modifier) {
    Canvas(modifier.clipToBounds()) {
        val lado = 14.dp.toPx()
        val color = PalomarColors.Cobalto.copy(alpha = 0.06f)
        for (fila in 0..(size.height / lado).toInt()) {
            for (col in 0..(size.width / lado).toInt()) {
                if ((fila + col) % 2 == 0) drawRect(color, topLeft = Offset(col * lado, fila * lado), size = Size(lado, lado))
            }
        }
    }
}

/** Baldosa para una receta sin foto: gris claro, azulejo suave y el rombo de la marca. */
@Composable
fun SinFoto(modifier: Modifier = Modifier, tamIcono: androidx.compose.ui.unit.Dp = 30.dp) {
    Box(modifier.background(PalomarColors.Linea), contentAlignment = Alignment.Center) {
        AzulejoSuave(Modifier.matchParentSize())
        Iconos.Seccion("varios", PalomarColors.Cobalto.copy(alpha = 0.55f), tam = tamIcono)
    }
}

/** Rombo decorativo pequeño (marcador de sección). */
@Composable
fun Rombo(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp).background(color)) {
        val c = size.width / 2f
        val r = size.width * 0.22f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(c, c - r); lineTo(c + r, c); lineTo(c, c + r); lineTo(c - r, c); close()
        }
        drawPath(path, PalomarColors.Cal)
    }
}

/** Separador horizontal fino. */
@Composable
fun Separador(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(PalomarColors.Linea))
}

/** Espacio horizontal de conveniencia. */
@Composable
fun EspacioH(dp: Int) = Spacer(Modifier.width(dp.dp))
