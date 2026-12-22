package com.juangarciaoro.elpalomar.ui.bebe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juangarciaoro.elpalomar.ui.components.Opcion
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Periodos rápidos del informe; «Otra fecha» abre el calendario. */
private enum class Periodo(val texto: String) { DOS_SEMANAS("2 semanas"), MES("1 mes"), TRES_MESES("3 meses"), OTRA("Otra fecha") }

private fun desdeDe(p: Periodo, hoy: LocalDate): LocalDate = when (p) {
    Periodo.DOS_SEMANAS -> hoy.minusDays(13)
    Periodo.MES -> hoy.minusMonths(1).plusDays(1)
    Periodo.TRES_MESES -> hoy.minusMonths(3).plusDays(1)
    Periodo.OTRA -> hoy.minusDays(13)
}

/**
 * «Informe en PDF»: elegir desde cuándo (hasta hoy), crearlo y abrir «Compartir».
 * Sin fecha de nacimiento, el calendario deja ir hasta un año atrás.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogoInforme(
    vm: BebeViewModel,
    titulo: String,
    edad: String?,
    nacimiento: LocalDate?,
    estado: EstadoInforme,
    onCerrar: () -> Unit,
) {
    val context = LocalContext.current
    val hoy = remember { LocalDate.now() }
    val primero = nacimiento?.takeIf { it.isBefore(hoy) } ?: hoy.minusYears(1)
    var periodo by remember { mutableStateOf(Periodo.DOS_SEMANAS) }
    var otra by remember { mutableStateOf(hoy.minusDays(13)) }
    var calendario by remember { mutableStateOf(false) }
    val desde = (if (periodo == Periodo.OTRA) otra else desdeDe(periodo, hoy)).coerceAtLeast(primero)
    val creando = estado == EstadoInforme.Creando

    // En cuanto está hecho, se comparte y se cierra el diálogo.
    LaunchedEffect(estado) {
        if (estado is EstadoInforme.Listo) {
            InformePdf.compartir(context, estado.fichero, titulo)
            vm.informeAtendido()
            onCerrar()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!creando) { vm.informeAtendido(); onCerrar() } },
        shape = RectangleShape,
        containerColor = PalomarColors.Cal,
        title = { Text("INFORME EN PDF", style = PalomarType.Seccion, color = PalomarColors.Tinta) },
        text = {
            Column {
                Text(
                    "Gráficas de tomas y sueño, la franja de cada día y los alimentos nuevos. Se comparte por WhatsApp, correo…",
                    style = PalomarType.Nota, color = PalomarColors.Secundario,
                )
                Spacer(Modifier.height(14.dp))
                Text("¿DESDE CUÁNDO?", style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
                Spacer(Modifier.height(6.dp))
                Periodo.entries.chunked(2).forEach { fila ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        fila.forEach { p ->
                            Opcion(p.texto, seleccionada = p == periodo, onClick = {
                                periodo = p
                                if (p == Periodo.OTRA) calendario = true
                            }, modifier = Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Text(InformePdf.periodo(desde, hoy), style = PalomarType.Cuerpo, color = PalomarColors.Tinta)
                when (estado) {
                    EstadoInforme.Creando -> Text("Preparando el informe…", style = PalomarType.Nota, color = PalomarColors.Cobalto)
                    EstadoInforme.Error -> Text("No se pudo crear el informe. Prueba otra vez.", style = PalomarType.Nota, color = PalomarColors.Almagra)
                    else -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !creando, onClick = { vm.crearInforme(desde, titulo, edad) }) {
                Text("CREAR Y COMPARTIR", style = PalomarType.Boton, color = if (creando) PalomarColors.Apagado else PalomarColors.Cobalto)
            }
        },
        dismissButton = {
            TextButton(enabled = !creando, onClick = { vm.informeAtendido(); onCerrar() }) {
                Text("CANCELAR", style = PalomarType.Boton, color = PalomarColors.Secundario)
            }
        },
    )

    if (calendario) {
        // El DatePicker trabaja en milisegundos UTC a medianoche.
        fun aMs(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val limites = remember(primero) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis in aMs(primero)..aMs(hoy)
                override fun isSelectableYear(year: Int): Boolean = year in primero.year..hoy.year
            }
        }
        val estadoFecha = rememberDatePickerState(initialSelectedDateMillis = aMs(otra), selectableDates = limites)
        val colores = DatePickerDefaults.colors(
            containerColor = PalomarColors.Cal,
            selectedDayContainerColor = PalomarColors.Cobalto,
            selectedDayContentColor = PalomarColors.Cal,
            todayDateBorderColor = PalomarColors.Cobalto,
            todayContentColor = PalomarColors.Cobalto,
        )
        DatePickerDialog(
            onDismissRequest = { calendario = false },
            shape = RectangleShape,
            colors = colores,
            confirmButton = {
                TextButton(onClick = {
                    estadoFecha.selectedDateMillis?.let { otra = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    calendario = false
                }) { Text("ELEGIR", style = PalomarType.Boton, color = PalomarColors.Cobalto) }
            },
            dismissButton = {
                TextButton(onClick = { calendario = false }) { Text("CANCELAR", style = PalomarType.Boton, color = PalomarColors.Secundario) }
            },
        ) {
            DatePicker(
                state = estadoFecha,
                colors = colores,
                title = { Text("DESDE EL…", style = PalomarType.Seccion, color = PalomarColors.Tinta, modifier = Modifier.padding24()) },
                headline = { Text(otraTexto(estadoFecha.selectedDateMillis), style = PalomarType.Seccion.copy(fontSize = 28.sp), color = PalomarColors.Tinta, modifier = Modifier.padding24()) },
                showModeToggle = false,
            )
        }
    }
}

private fun Modifier.padding24() = this.then(Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp))

private fun otraTexto(ms: Long?): String =
    ms?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().format(DateTimeFormatter.ofPattern("d 'de' MMMM", DatosCabecera.ES)) } ?: "—"
