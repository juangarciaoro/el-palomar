package com.juangarciaoro.elpalomar.ui.bebe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.data.modelo.Sueno
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

private val zona: ZoneId get() = ZoneId.systemDefault()

/** Cambia la hora (no el día) de un instante. Si la hora elegida aún no ha llegado hoy, se queda en el día de antes. */
private fun conHora(base: Instant, h: Int, m: Int): Instant {
    val dt = base.atZone(zona).toLocalDate().atTime(h, m).atZone(zona).toInstant()
    return if (dt.isAfter(Instant.now())) dt.minusSeconds(24 * 3600) else dt
}

/** Reloj para elegir una hora. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogoHora(titulo: String, inicial: Instant, onGuardar: (Instant) -> Unit, onCerrar: () -> Unit) {
    val local = inicial.atZone(zona).toLocalTime()
    val estado = rememberTimePickerState(local.hour, local.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onCerrar,
        shape = RectangleShape,
        containerColor = PalomarColors.Cal,
        title = { Text(titulo.uppercase(), style = PalomarType.Seccion, color = PalomarColors.Tinta) },
        text = {
            TimePicker(
                state = estado,
                colors = TimePickerDefaults.colors(
                    clockDialSelectedContentColor = PalomarColors.Cal,
                    selectorColor = PalomarColors.Cobalto,
                    timeSelectorSelectedContainerColor = PalomarColors.Cobalto,
                    timeSelectorSelectedContentColor = PalomarColors.Cal,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onGuardar(conHora(inicial, estado.hour, estado.minute)); onCerrar() }) {
                Text("GUARDAR", style = PalomarType.Boton, color = PalomarColors.Cobalto)
            }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("CANCELAR", style = PalomarType.Boton, color = PalomarColors.Secundario) } },
    )
}

/** Escribir los ml de una toma (vacío = sin cantidad). */
@Composable
fun DialogoMl(inicial: Int?, onGuardar: (Int?) -> Unit, onCerrar: () -> Unit) {
    var texto by remember { mutableStateOf(inicial?.toString().orEmpty()) }
    val valor = texto.toIntOrNull()?.takeIf { it in 1..999 }
    AlertDialog(
        onDismissRequest = onCerrar,
        shape = RectangleShape,
        containerColor = PalomarColors.Cal,
        title = { Text("CANTIDAD", style = PalomarType.Seccion, color = PalomarColors.Tinta) },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it.filter(Char::isDigit).take(3) },
                    label = { Text("ml", style = PalomarType.Nota) },
                    singleLine = true,
                    shape = RectangleShape,
                    textStyle = PalomarType.Cuerpo,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = texto.isEmpty() || valor != null, onClick = { onGuardar(valor); onCerrar() }) {
                Text("GUARDAR", style = PalomarType.Boton, color = PalomarColors.Cobalto)
            }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("CANCELAR", style = PalomarType.Boton, color = PalomarColors.Secundario) } },
    )
}

/** Corregir cuándo empezó y acabó un sueño. Cada hora se cambia con el reloj. */
@Composable
fun DialogoSueno(s: Sueno, onGuardar: (Instant, Instant?) -> Unit, onCerrar: () -> Unit) {
    var inicio by remember { mutableStateOf(s.inicio) }
    var fin by remember { mutableStateOf(s.fin) }
    var eligiendo by remember { mutableStateOf<String?>(null) }
    val valido = fin == null || fin!!.isAfter(inicio)
    AlertDialog(
        onDismissRequest = onCerrar,
        shape = RectangleShape,
        containerColor = PalomarColors.Cal,
        title = { Text("HORAS DEL SUEÑO", style = PalomarType.Seccion, color = PalomarColors.Tinta) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CampoHora("Empezó", textoHora(inicio)) { eligiendo = "inicio" }
                if (fin != null) CampoHora("Acabó", textoHora(fin!!)) { eligiendo = "fin" }
                else Text("Sigue durmiendo: el final se pone al pulsar «Se ha despertado».", style = PalomarType.Nota, color = PalomarColors.Secundario)
                if (!valido) Text("Tiene que acabar después de empezar.", style = PalomarType.Nota, color = PalomarColors.Almagra)
            }
        },
        confirmButton = {
            TextButton(enabled = valido, onClick = { onGuardar(inicio, fin); onCerrar() }) {
                Text("GUARDAR", style = PalomarType.Boton, color = PalomarColors.Cobalto)
            }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("CANCELAR", style = PalomarType.Boton, color = PalomarColors.Secundario) } },
    )
    when (eligiendo) {
        "inicio" -> DialogoHora("Empezó a las", inicio, onGuardar = { inicio = it }, onCerrar = { eligiendo = null })
        "fin" -> DialogoHora("Acabó a las", fin ?: Instant.now(), onGuardar = { nuevo ->
            // Si el final queda antes del inicio, es que acabó al día siguiente (una noche).
            fin = if (nuevo.isAfter(inicio)) nuevo else nuevo.plusSeconds(24 * 3600).takeIf { !it.isAfter(Instant.now()) } ?: nuevo
        }, onCerrar = { eligiendo = null })
    }
}

private fun textoHora(i: Instant): String {
    val dt: LocalDateTime = i.atZone(zona).toLocalDateTime()
    val hoy = java.time.LocalDate.now()
    val dia = when (dt.toLocalDate()) {
        hoy -> "hoy"
        hoy.minusDays(1) -> "ayer"
        else -> dt.toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("d/M"))
    }
    return "${dt.toLocalTime().format(BebeViewModel.HORA)} · $dia"
}

@Composable
private fun CampoHora(etiqueta: String, valor: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().border(2.dp, PalomarColors.Cobalto).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(etiqueta.uppercase(), style = PalomarType.Etiqueta, color = PalomarColors.Secundario, modifier = Modifier.weight(1f))
        Text(valor, style = PalomarType.Numero, color = PalomarColors.Cobalto)
    }
}

/** Papelera de trazo, como el resto de iconos propios (rejilla 24×24). */
@Composable
fun IconoPapelera(color: Color, modifier: Modifier = Modifier) {
    val ruta = remember { PathParser().parsePathString("M4 7 H20 M9 7 V4 H15 V7 M6 7 L7 20 H17 L18 7 M10 11 V17 M14 11 V17").toPath() }
    Canvas(modifier.size(20.dp)) {
        val k = size.minDimension / 24f
        scale(k, k, pivot = Offset.Zero) {
            drawPath(ruta, color, style = Stroke(width = 2f, cap = StrokeCap.Round))
        }
    }
}
