package com.juangarciaoro.elpalomar.ui.bebe

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.data.modelo.EstadisticasTomas
import com.juangarciaoro.elpalomar.data.modelo.formatoDuracion
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.components.TituloSeccion
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DIA_TABLA = DateTimeFormatter.ofPattern("EEEE d", DatosCabecera.ES)
private val DIA_TITULO = DateTimeFormatter.ofPattern("EEEE d", DatosCabecera.ES)

private fun letra(d: LocalDate) = when (d.dayOfWeek) {
    DayOfWeek.MONDAY -> "L"; DayOfWeek.TUESDAY -> "M"; DayOfWeek.WEDNESDAY -> "X"; DayOfWeek.THURSDAY -> "J"
    DayOfWeek.FRIDAY -> "V"; DayOfWeek.SATURDAY -> "S"; DayOfWeek.SUNDAY -> "D"
}

private fun nombreDia(d: LocalDate, hoy: LocalDate) = if (d == hoy) "Hoy" else d.format(DIA_TABLA).replaceFirstChar { it.uppercase() }

/** Una fila de la tabla «día a día». */
private data class FilaTabla(val dia: String, val columnas: List<String>)

@Composable
fun SemanaTomasScreen(hogarId: String, quien: String, onVolver: () -> Unit) {
    val vm: BebeViewModel = viewModel(key = "bebe-$hogarId", factory = BebeViewModel.factory(hogarId, quien))
    val e by vm.estado.collectAsStateWithLifecycle()
    val semana = e.semanaTomas
    // Las medias de la semana, sin contar hoy (que va en curso).
    val cerrados = semana.dropLast(1).filter { it.numero > 0 }
    val porDia = if (cerrados.isEmpty()) "—" else "%.1f".format(DatosCabecera.ES, cerrados.sumOf { it.numero }.toDouble() / cerrados.size)
    val mejor = semana.filter { it.masLarga != null }.maxByOrNull { it.masLarga!! }
    PantallaSemana(
        subtitulo = "Del ${semana.first().fecha.format(DIA_TITULO)} al ${semana.last().fecha.format(DIA_TITULO)}",
        volverA = "Bebé",
        onVolver = onVolver,
        cifras = listOf(
            porDia to "Tomas al día",
            (EstadisticasTomas.mediaSemana(semana)?.let(::formatoDuracion) ?: "—") to "Media entre tomas",
            (mejor?.masLarga?.let(::formatoDuracion) ?: "—") to ("La más larga" + (mejor?.let { " · ${letra(it.fecha)}" } ?: "")),
        ),
        tituloBarras = "Tomas por día",
        barras = semana.map { Barra(letra(it.fecha), it.numero.toFloat(), it.numero.toString(), it.fecha == e.hoy) },
        cabeceraTabla = listOf("Tomas", "Media", "Más larga"),
        filas = semana.reversed().map { d ->
            FilaTabla(nombreDia(d.fecha, e.hoy), listOf(d.numero.toString(), d.media?.let(::formatoDuracion) ?: "—", d.masLarga?.let(::formatoDuracion) ?: "—"))
        },
        nota = "Cada día cuenta de medianoche a medianoche. Hoy va en curso.",
    )
}

@Composable
fun SemanaSuenoScreen(hogarId: String, quien: String, onVolver: () -> Unit) {
    val vm: BebeViewModel = viewModel(key = "bebe-$hogarId", factory = BebeViewModel.factory(hogarId, quien))
    val e by vm.estado.collectAsStateWithLifecycle()
    val semana = e.semanaSueno
    val cerrados = semana.dropLast(1).filter { it.total > 0 }
    val mediaDia = if (cerrados.isEmpty()) null else cerrados.sumOf { it.total } / cerrados.size
    val siestasDia = if (cerrados.isEmpty()) "—" else "%.1f".format(DatosCabecera.ES, cerrados.sumOf { it.siestas }.toDouble() / cerrados.size)
    val mejorNoche = semana.filter { it.noche != null }.maxByOrNull { it.noche!!.minutos }
    PantallaSemana(
        subtitulo = "Del ${semana.first().fecha.format(DIA_TITULO)} al ${semana.last().fecha.format(DIA_TITULO)}",
        volverA = "Sueño",
        onVolver = onVolver,
        cifras = listOf(
            (mediaDia?.let(::formatoDuracion) ?: "—") to "Dormido al día",
            siestasDia to "Siestas al día",
            (mejorNoche?.noche?.minutos?.let(::formatoDuracion) ?: "—") to ("Mejor noche" + (mejorNoche?.let { " · ${letra(it.fecha)}" } ?: "")),
        ),
        tituloBarras = "Horas dormido por día",
        barras = semana.map { Barra(letra(it.fecha), it.total.toFloat(), "${it.total / 60}h${(it.total % 60).toString().padStart(2, '0')}", it.fecha == e.hoy) },
        cabeceraTabla = listOf("Dormido", "Siestas", "Noche"),
        filas = semana.reversed().map { d ->
            FilaTabla(
                nombreDia(d.fecha, e.hoy),
                listOf(formatoDuracion(d.total), d.siestas.toString(), d.noche?.minutos?.let(::formatoDuracion) ?: "—"),
            )
        },
        nota = "«Dormido» cuenta de medianoche a medianoche. «Noche» suma los sueños que tocan la franja de 22:00 a 9:00 que acaba esa mañana, enteros y sin los ratos despierto; lo demás son siestas. Hoy va en curso.",
    )
}

private data class Barra(val letra: String, val valor: Float, val texto: String, val hoy: Boolean)

@Composable
private fun PantallaSemana(
    subtitulo: String,
    volverA: String,
    onVolver: () -> Unit,
    cifras: List<Pair<String, String>>,
    tituloBarras: String,
    barras: List<Barra>,
    cabeceraTabla: List<String>,
    filas: List<FilaTabla>,
    nota: String,
) {
    Column(Modifier.fillMaxSize().background(PalomarColors.Cal).windowInsetsPadding(WindowInsets.navigationBars)) {
        Cabecera(
            titulo = "La semana",
            subtitulo = subtitulo,
            navegacion = {
                Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onVolver).semantics { contentDescription = "Volver a $volverA" }, contentAlignment = Alignment.Center) {
                    Iconos.Volver(PalomarColors.Cal)
                }
            },
        )
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Cifras(cifras)
            TituloSeccion(tituloBarras, Modifier.padding(horizontal = 16.dp))
            Barras(barras)
            TituloSeccion("Día a día", Modifier.padding(horizontal = 16.dp))
            Tabla(cabeceraTabla, filas)
            Text(nota, style = PalomarType.Nota, color = PalomarColors.Secundario, modifier = Modifier.padding(16.dp))
        }
    }
}

@Composable
private fun Barras(barras: List<Barra>) {
    val maximo = barras.maxOfOrNull { it.valor }?.takeIf { it > 0f } ?: 1f
    val descripcion = barras.joinToString(", ") { "${it.letra}: ${it.texto}" }
    Column(Modifier.padding(horizontal = 16.dp).semantics(mergeDescendants = true) { contentDescription = descripcion }) {
        Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            barras.forEach { b ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(b.texto, style = PalomarType.Numero.copy(fontSize = 15.sp), color = PalomarColors.Tinta, maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height((110 * b.valor / maximo).dp).background(if (b.hoy) PalomarColors.Albero else PalomarColors.Cobalto))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            barras.forEach { b ->
                Text(b.letra, style = PalomarType.Etiqueta, color = if (b.hoy) PalomarColors.Tinta else PalomarColors.Secundario, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tabla(cabecera: List<String>, filas: List<FilaTabla>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text("DÍA", style = PalomarType.Etiqueta, color = PalomarColors.Secundario, modifier = Modifier.weight(1.4f))
        cabecera.forEach { Text(it.uppercase(), style = PalomarType.Etiqueta, color = PalomarColors.Secundario, textAlign = TextAlign.End, modifier = Modifier.weight(1f)) }
    }
    filas.forEach { f ->
        Separador()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(f.dia, style = PalomarType.Cuerpo.copy(fontSize = 15.sp), color = PalomarColors.Tinta, modifier = Modifier.weight(1.4f))
            f.columnas.forEach { Text(it, style = PalomarType.Cuerpo.copy(fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Normal), color = PalomarColors.Tinta, textAlign = TextAlign.End, modifier = Modifier.weight(1f)) }
        }
    }
    Separador()
}
