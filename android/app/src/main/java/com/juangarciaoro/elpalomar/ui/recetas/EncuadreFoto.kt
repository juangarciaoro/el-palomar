package com.juangarciaoro.elpalomar.ui.recetas

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.juangarciaoro.elpalomar.ui.components.BotonPrincipal
import com.juangarciaoro.elpalomar.ui.components.BotonSecundario
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pantalla para encuadrar la foto de una receta (como la foto de perfil de WhatsApp):
 * la foto se mueve con el dedo y se acerca pellizcando; se queda lo que hay dentro del marco cuadrado.
 */
@Composable
fun EncuadreFoto(imagen: Bitmap, onUsar: (Recorte) -> Unit, onCancelar: () -> Unit) {
    Dialog(
        onDismissRequest = onCancelar,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(Modifier.fillMaxSize().background(PalomarColors.Barra).windowInsetsPadding(WindowInsets.safeDrawing)) {
            Text("ENCUADRA LA FOTO", style = PalomarType.Seccion, color = PalomarColors.SobreMarca, modifier = Modifier.padding(start = 16.dp, top = 16.dp))
            Text(
                "Mueve la foto con el dedo y pellizca para acercarla.",
                style = PalomarType.Nota, color = PalomarColors.SobreMarcaSuave,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            // Último recorte calculado (no es estado: solo se lee al pulsar «Usar foto»).
            val recorte = remember { arrayOfNulls<Recorte>(1) }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val margen = with(LocalDensity.current) { 16.dp.toPx() }
                val ancho = constraints.maxWidth.toFloat()
                val alto = constraints.maxHeight.toFloat()
                // Marco cuadrado centrado, lo más grande que quepa.
                val lado = min(ancho, alto) - 2 * margen
                val marco = Marco((ancho - lado) / 2, (alto - lado) / 2, lado)
                val w = imagen.width.toFloat()
                val h = imagen.height.toFloat()
                val escalaMin = Encuadre.escalaMinima(w, h, lado)

                // Estado: escala de la foto (px de pantalla por px de foto) y cuánto se ha movido su centro
                // respecto al centro del marco (relativo: así no se descoloca si cambia el tamaño de la pantalla,
                // p. ej. cuando se aplican los márgenes de las barras del sistema tras el primer pintado).
                var escala by remember(lado) { mutableFloatStateOf(escalaMin) }
                var desvio by remember(lado) { mutableStateOf(Offset.Zero) }
                val centroMarco = Offset(marco.left + lado / 2, marco.top + lado / 2)
                val centro = centroMarco + desvio
                recorte[0] = Encuadre.recorte(w, h, escala, centro.x, centro.y, marco)

                val bitmap = remember(imagen) { imagen.asImageBitmap() }
                val velo = PalomarColors.Tinta.copy(alpha = 0.7f)
                Canvas(
                    Modifier.fillMaxSize().pointerInput(marco) {
                        detectTransformGestures { foco, desplazamiento, zoom, _ ->
                            val nueva = (escala * zoom).coerceIn(escalaMin, escalaMin * Encuadre.ZOOM_MAXIMO)
                            // El zoom se hace alrededor de los dedos; luego se suma el desplazamiento.
                            val actual = centroMarco + desvio
                            val c = foco + (actual - foco) * (nueva / escala) + desplazamiento
                            val (cx, cy) = Encuadre.limitar(c.x, c.y, w, h, nueva, marco)
                            escala = nueva
                            desvio = Offset(cx, cy) - centroMarco
                        }
                    },
                ) {
                    val dw = w * escala
                    val dh = h * escala
                    drawImage(
                        bitmap,
                        dstOffset = IntOffset((centro.x - dw / 2).roundToInt(), (centro.y - dh / 2).roundToInt()),
                        dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
                    )
                    // Fuera del marco, oscurecido (cuatro bandas alrededor).
                    drawRect(velo, Offset.Zero, Size(size.width, marco.top))
                    drawRect(velo, Offset(0f, marco.top + marco.lado), Size(size.width, size.height - marco.top - marco.lado))
                    drawRect(velo, Offset(0f, marco.top), Size(marco.left, marco.lado))
                    drawRect(velo, Offset(marco.left + marco.lado, marco.top), Size(size.width - marco.left - marco.lado, marco.lado))
                    drawRect(PalomarColors.Cal, Offset(marco.left, marco.top), Size(marco.lado, marco.lado), style = Stroke(2.dp.toPx()))
                }
            }

            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonSecundario("Cancelar", onClick = onCancelar, color = PalomarColors.Cal, modifier = Modifier.weight(1f))
                BotonPrincipal(
                    "Usar foto", onClick = { recorte[0]?.let(onUsar) },
                    fondo = PalomarColors.Albero, contenido = PalomarColors.SobreAlbero, modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Parte de la foto que se queda, en píxeles de la foto (derecha y abajo excluidos). */
data class Recorte(val izquierda: Int, val arriba: Int, val derecha: Int, val abajo: Int)

/** Marco cuadrado del encuadre, en píxeles de pantalla. */
data class Marco(val left: Float, val top: Float, val lado: Float)

/** Cálculos del encuadre (puros, sin Android, para poder probarlos). */
object Encuadre {
    /** Cuánto se puede acercar respecto a la foto entera. */
    const val ZOOM_MAXIMO = 5f

    /** Escala con la que la foto cubre justo el marco (no se deja alejar más: nunca quedan huecos). */
    fun escalaMinima(w: Float, h: Float, lado: Float) = max(lado / w, lado / h)

    /** Corrige el centro de la foto para que siempre cubra el marco entero. */
    fun limitar(cx: Float, cy: Float, w: Float, h: Float, escala: Float, m: Marco): Pair<Float, Float> {
        val medioAncho = w * escala / 2
        val medioAlto = h * escala / 2
        val x = cx.coerceIn(m.left + m.lado - medioAncho, m.left + medioAncho)
        val y = cy.coerceIn(m.top + m.lado - medioAlto, m.top + medioAlto)
        return x to y
    }

    /** Parte de la foto (en sus píxeles) que queda dentro del marco. */
    fun recorte(w: Float, h: Float, escala: Float, cx: Float, cy: Float, m: Marco): Recorte {
        val izquierda = (m.left - (cx - w * escala / 2)) / escala
        val arriba = (m.top - (cy - h * escala / 2)) / escala
        val ladoFoto = m.lado / escala
        val l = izquierda.roundToInt().coerceIn(0, w.toInt() - 1)
        val t = arriba.roundToInt().coerceIn(0, h.toInt() - 1)
        val r = (izquierda + ladoFoto).roundToInt().coerceIn(l + 1, w.toInt())
        val b = (arriba + ladoFoto).roundToInt().coerceIn(t + 1, h.toInt())
        return Recorte(l, t, r, b)
    }
}
