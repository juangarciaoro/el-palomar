package com.juangarciaoro.elpalomar.ui.inicio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.data.modelo.DiaMenu
import com.juangarciaoro.elpalomar.data.modelo.Franja
import com.juangarciaoro.elpalomar.data.modelo.Receta
import com.juangarciaoro.elpalomar.data.modelo.TipoHueco
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.menu.TarjetaHueco
import com.juangarciaoro.elpalomar.ui.menu.repite
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import java.time.format.TextStyle

/**
 * Inicio: el menú de hoy y de mañana (comida y cena con su foto) y lo que queda por comprar.
 * Pulsar una receta la abre; pulsar un hueco que no es receta lleva al Menú para cambiarlo.
 */
@Composable
fun InicioScreen(
    cab: DatosCabecera,
    hogarId: String,
    onAbrirAjustes: () -> Unit,
    onAbrirReceta: (String) -> Unit,
    onIrAlMenu: () -> Unit,
    onIrALaCompra: () -> Unit,
) {
    val vm: InicioViewModel = viewModel(key = "inicio-$hogarId", factory = InicioViewModel.factory(hogarId))
    val e by vm.estado.collectAsStateWithLifecycle()
    val fotos by vm.fotos.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal)) {
        Cabecera(
            titulo = "Hola, ${cab.nombreUsuario.split(' ').firstOrNull().orEmpty()}".trimEnd(',', ' '),
            subtitulo = cab.subtitulo,
            accion = {
                // Baldosa con las iniciales: abre Ajustes.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .rotate(-2f)
                        .size(52.dp)
                        .background(PalomarColors.Albero)
                        .semantics { contentDescription = "Ajustes" }
                        .clickable(onClick = onAbrirAjustes),
                ) {
                    Text(cab.iniciales, style = PalomarType.Numero.copy(fontSize = 24.sp), color = PalomarColors.Tinta)
                }
            },
        )
        if (e.cargando) return@Column
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Dia("Hoy", e.hoy, e.ayer, destacado = true, e.recetas, fotos, onAbrirReceta, onIrAlMenu)
            Dia("Mañana", e.manana, e.hoy, destacado = false, e.recetas, fotos, onAbrirReceta, onIrAlMenu)
            Compra(e.pendientes, onIrALaCompra)
        }
    }
}

/** Un día: «HOY · MIÉRCOLES 16» y debajo comida y cena, como en el Menú. */
@Composable
private fun Dia(
    titulo: String,
    dia: DiaMenu,
    anterior: DiaMenu,
    destacado: Boolean,
    recetas: Map<String, Receta>,
    fotos: Map<String, ImageBitmap>,
    onAbrirReceta: (String) -> Unit,
    onIrAlMenu: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                titulo.uppercase(),
                style = PalomarType.Etiqueta.copy(fontSize = 16.sp),
                color = if (destacado) PalomarColors.Tinta else PalomarColors.Cal,
                modifier = Modifier.rotate(-2f)
                    .background(if (destacado) PalomarColors.Albero else PalomarColors.Cobalto)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            val nombre = dia.fecha.dayOfWeek.getDisplayName(TextStyle.FULL, DatosCabecera.ES).uppercase()
            Text("$nombre ${dia.fecha.dayOfMonth}", style = PalomarType.Seccion.copy(fontSize = 22.sp), color = PalomarColors.Cobalto)
            Box(Modifier.weight(1f).height(2.dp).background(if (destacado) PalomarColors.Albero else PalomarColors.Linea))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (franja in Franja.entries) {
                val hueco = if (franja == Franja.COMIDA) dia.comida else dia.cena
                val receta = hueco?.takeIf { it.tipo == TipoHueco.RECETA }?.recetaId?.let { recetas[it] }
                TarjetaHueco(
                    franja = franja,
                    hueco = hueco,
                    receta = receta,
                    foto = receta?.let { fotos[it.id] },
                    repite = repite(hueco, if (franja == Franja.COMIDA) anterior.comida else anterior.cena),
                    onClick = { if (receta != null) onAbrirReceta(receta.id) else onIrAlMenu() },
                    accion = if (receta != null) "Ver la receta" else "Ir al menú",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Lo que queda por coger: el número grande y los primeros productos. Lleva a Compra. */
@Composable
private fun Compra(pendientes: List<String>, onIrALaCompra: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("COMPRA", style = PalomarType.Seccion.copy(fontSize = 22.sp), color = PalomarColors.Cobalto)
            Box(Modifier.weight(1f).height(2.dp).background(PalomarColors.Linea))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
                .background(PalomarColors.Cobalto)
                .clickable(role = Role.Button, onClickLabel = "Ir a la compra", onClick = onIrALaCompra)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (pendientes.isNotEmpty()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${pendientes.size}", style = PalomarType.Numero.copy(fontSize = 34.sp, lineHeight = 34.sp), color = PalomarColors.Albero)
                    Text("POR COGER", style = PalomarType.Etiqueta.copy(fontSize = 11.sp), color = PalomarColors.Cal)
                }
            }
            Text(
                if (pendientes.isEmpty()) "No falta nada. Apunta lo que se vaya acabando."
                else pendientes.joinToString(" · "),
                style = PalomarType.Cuerpo.copy(fontSize = 16.sp, lineHeight = 21.sp),
                color = PalomarColors.Cal,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Iconos.Volver(PalomarColors.Cal, Modifier.size(20.dp).rotate(180f))
        }
    }
}
