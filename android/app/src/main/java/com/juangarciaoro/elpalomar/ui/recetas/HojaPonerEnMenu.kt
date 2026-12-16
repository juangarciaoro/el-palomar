package com.juangarciaoro.elpalomar.ui.recetas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juangarciaoro.elpalomar.data.modelo.Franja
import com.juangarciaoro.elpalomar.data.modelo.Hueco
import com.juangarciaoro.elpalomar.data.modelo.Momento
import com.juangarciaoro.elpalomar.data.modelo.Receta
import com.juangarciaoro.elpalomar.ui.menu.textoHueco
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import java.time.LocalDate
import java.time.format.TextStyle

/**
 * Hoja para poner una receta en el menú desde su ficha: de hoy a dos semanas, cada día con su
 * comida y su cena (lo que haya se ve, y se sustituye al tocar). La franja que no encaja con la
 * receta (p. ej. cena para una receta de almuerzo) se puede elegir igual, pero sale más apagada.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaPonerEnMenu(receta: Receta, vm: RecetasViewModel, onCerrar: () -> Unit) {
    val dias by vm.proximosDias.collectAsStateWithLifecycle()
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hoy = LocalDate.now()

    ModalBottomSheet(
        onDismissRequest = onCerrar, sheetState = estado,
        shape = RoundedCornerShape(0.dp), containerColor = PalomarColors.Cal, dragHandle = null,
    ) {
        Box(Modifier.fillMaxWidth().background(PalomarColors.Cobalto).windowInsetsPadding(WindowInsets.statusBars).height(6.dp))
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 16.dp)) {
            Text("PONER EN EL MENÚ", style = PalomarType.Etiqueta, color = PalomarColors.Cobalto)
            Text(
                receta.nombre, style = PalomarType.Seccion.copy(fontSize = 26.sp, lineHeight = 28.sp), color = PalomarColors.Tinta,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                "Toca el hueco. Si ya tiene plato, se sustituye.",
                style = PalomarType.Nota, color = PalomarColors.Secundario, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
            if (dias.isEmpty()) {
                Text("Cargando…", style = PalomarType.Cuerpo, color = PalomarColors.Secundario, modifier = Modifier.padding(vertical = 12.dp))
            }
            dias.forEach { dia ->
                val nombre = dia.fecha.dayOfWeek.getDisplayName(TextStyle.FULL, DatosCabecera.ES)
                val titulo = when (dia.fecha) {
                    hoy -> "Hoy · $nombre ${dia.fecha.dayOfMonth}"
                    hoy.plusDays(1) -> "Mañana · $nombre ${dia.fecha.dayOfMonth}"
                    else -> "$nombre ${dia.fecha.dayOfMonth}"
                }
                Text(titulo.uppercase(DatosCabecera.ES), style = PalomarType.Etiqueta, color = PalomarColors.Cobalto, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (franja in Franja.entries) {
                        val hueco = if (franja == Franja.COMIDA) dia.comida else dia.cena
                        CeldaHueco(
                            franja = franja,
                            hueco = hueco,
                            esEsta = hueco?.recetaId == receta.id,
                            encaja = receta.momento == Momento.AMBOS || (franja == Franja.COMIDA) == (receta.momento == Momento.ALMUERZO),
                            onClick = {
                                vm.ponerEnMenu(receta, dia.fecha, franja)
                                onCerrar()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** Un hueco a elegir: franja y lo que tiene ahora («Libre» si nada). */
@Composable
private fun CeldaHueco(franja: Franja, hueco: Hueco?, esEsta: Boolean, encaja: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val borde = when {
        esEsta -> PalomarColors.Albero
        encaja -> PalomarColors.Cobalto
        else -> PalomarColors.Linea
    }
    Column(
        modifier.heightIn(min = 64.dp).border(2.dp, borde)
            .clickable(role = Role.Button, onClickLabel = "Poner en la ${franja.etiqueta.lowercase()}", onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(franja.etiqueta.uppercase(), style = PalomarType.Etiqueta.copy(fontSize = 12.sp), color = if (encaja) PalomarColors.Cobalto else PalomarColors.Apagado)
        Spacer(Modifier.height(2.dp))
        Text(
            if (hueco == null) "Libre" else textoHueco(hueco, null),
            style = PalomarType.Cuerpo.copy(fontSize = 15.sp, lineHeight = 19.sp),
            color = if (hueco == null) PalomarColors.Apagado else PalomarColors.Tinta,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
