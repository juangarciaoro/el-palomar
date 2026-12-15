package com.juangarciaoro.elpalomar.ui.menu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.juangarciaoro.elpalomar.data.modelo.Hueco
import com.juangarciaoro.elpalomar.data.modelo.Receta
import com.juangarciaoro.elpalomar.data.modelo.SemanaMenu
import com.juangarciaoro.elpalomar.data.modelo.TipoHueco
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.decodificarBase64
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import java.time.LocalDate
import java.time.format.TextStyle

private val MESES = listOf("ENE", "FEB", "MAR", "ABR", "MAY", "JUN", "JUL", "AGO", "SEP", "OCT", "NOV", "DIC")

/** "15–22 DIC" o "29 DIC–5 ENE". */
fun etiquetaSemana(s: SemanaMenu): String =
    if (s.inicio.month == s.fin.month) "${s.inicio.dayOfMonth}–${s.fin.dayOfMonth} ${MESES[s.fin.monthValue - 1]}"
    else "${s.inicio.dayOfMonth} ${MESES[s.inicio.monthValue - 1]}–${s.fin.dayOfMonth} ${MESES[s.fin.monthValue - 1]}"

/** Hueco que se está editando en la hoja inferior. */
data class Edicion(val fecha: LocalDate, val franja: Franja)

@Composable
fun MenuScreen(cab: DatosCabecera, hogarId: String) {
    val vm: MenuViewModel = viewModel(key = "menu-$hogarId", factory = MenuViewModel.factory(hogarId))
    val e by vm.estado.collectAsStateWithLifecycle()
    val compra by vm.compraActual.collectAsStateWithLifecycle()
    val fotos by vm.fotos.collectAsStateWithLifecycle()
    var editando by remember { mutableStateOf<Edicion?>(null) }
    val hoy = LocalDate.now()
    val lista = rememberLazyListState()

    // Al abrir (o volver a esta semana), se coloca el día de hoy arriba.
    LaunchedEffect(e.semana, e.dias.isNotEmpty()) {
        val i = e.dias.indexOfFirst { it.fecha == hoy }
        if (i >= 0) lista.scrollToItem(i)
    }

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal)) {
        Cabecera(
            titulo = "Menú",
            subtitulo = cab.subtitulo,
            accion = {
                SelectorSemana(
                    etiqueta = etiquetaSemana(e.semana),
                    onAnterior = vm::semanaAnterior,
                    onSiguiente = vm::semanaSiguiente,
                    onHoy = vm::irAHoy,
                )
            },
        )
        LazyColumn(state = lista, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(e.dias, key = { it.fecha.toString() }) { dia ->
                TarjetaDia(dia, e.semana, hoy, e.recetas, fotos, vm, onEditar = { editando = Edicion(dia.fecha, it) })
            }
        }
    }

    editando?.let { ed ->
        val dia = e.dias.firstOrNull { it.fecha == ed.fecha }
        val hueco = if (ed.franja == Franja.COMIDA) dia?.comida else dia?.cena
        HojaHueco(
            edicion = ed,
            hueco = hueco,
            anterior = vm.anterior(ed.fecha, ed.franja),
            recetas = e.recetas,
            vm = vm,
            compraVersion = compra.items.size,
            onCerrar = { editando = null },
        )
    }
}

@Composable
private fun SelectorSemana(etiqueta: String, onAnterior: () -> Unit, onSiguiente: () -> Unit, onHoy: () -> Unit) {
    Row(Modifier.background(PalomarColors.Albero), verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(44.dp).semantics { contentDescription = "Semana anterior" }.clickable(role = Role.Button, onClick = onAnterior),
        ) { Iconos.Volver(PalomarColors.Tinta, Modifier.size(18.dp)) }
        Text(
            etiqueta,
            style = PalomarType.Etiqueta.copy(fontSize = 16.sp),
            color = PalomarColors.Tinta,
            modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Ir a esta semana", onClick = onHoy).padding(vertical = 12.dp),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(44.dp).semantics { contentDescription = "Semana siguiente" }.clickable(role = Role.Button, onClick = onSiguiente),
        ) { Iconos.Volver(PalomarColors.Tinta, Modifier.size(18.dp).rotate(180f)) } // chevron "volver" girado = "siguiente"
    }
}

/**
 * Un día: cabecera con el nombre y, debajo, comida y cena una al lado de la otra,
 * cada una con su foto grande y el nombre del plato.
 */
@Composable
private fun TarjetaDia(
    dia: DiaMenu,
    semana: SemanaMenu,
    hoy: LocalDate,
    recetas: Map<String, Receta>,
    fotos: Map<String, ImageBitmap>,
    vm: MenuViewModel,
    onEditar: (Franja) -> Unit,
) {
    val esHoy = dia.fecha == hoy
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val nombre = dia.fecha.dayOfWeek.getDisplayName(TextStyle.FULL, DatosCabecera.ES).uppercase()
            Text("$nombre ${dia.fecha.dayOfMonth}", style = PalomarType.Seccion.copy(fontSize = 22.sp), color = PalomarColors.Cobalto)
            if (esHoy) {
                Text(
                    "HOY", style = PalomarType.Etiqueta, color = PalomarColors.Tinta,
                    modifier = Modifier.rotate(-2f).background(PalomarColors.Albero).padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Box(Modifier.weight(1f).height(2.dp).background(if (esHoy) PalomarColors.Albero else PalomarColors.Linea))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (franja in Franja.entries) {
                val activa = if (franja == Franja.COMIDA) semana.tieneComida(dia.fecha) else semana.tieneCena(dia.fecha)
                val hueco = if (franja == Franja.COMIDA) dia.comida else dia.cena
                if (activa) {
                    TarjetaHueco(
                        franja = franja,
                        hueco = hueco,
                        receta = hueco?.recetaId?.let { recetas[it] },
                        foto = hueco?.recetaId?.let { fotos[it] },
                        repite = repite(hueco, vm.diaAnteriorMismaFranja(dia.fecha, franja)),
                        onClick = { onEditar(franja) },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    // El primer martes no tiene comida y el último no tiene cena: hueco en blanco.
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** La misma receta que el día anterior en la misma franja: "repite" (p. ej. el puchero varias noches). */
private fun repite(h: Hueco?, anterior: Hueco?) =
    h?.tipo == TipoHueco.RECETA && h.recetaId != null && anterior?.tipo == TipoHueco.RECETA && anterior.recetaId == h.recetaId

@Composable
private fun TarjetaHueco(
    franja: Franja,
    hueco: Hueco?,
    receta: Receta?,
    foto: ImageBitmap?,
    repite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Mientras llega la foto grande se enseña la miniatura.
    val miniatura = remember(receta?.miniatura) { decodificarBase64(receta?.miniatura) }
    val imagen = foto ?: miniatura

    Column(modifier.clickable(role = Role.Button, onClickLabel = "Editar ${franja.etiqueta.lowercase()}", onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.2f)) {
            when {
                // Vacío: blanco con borde y "+", para distinguirlo de un plato sin foto.
                hueco == null -> Box(
                    Modifier.fillMaxSize().border(2.dp, PalomarColors.Linea),
                    contentAlignment = Alignment.Center,
                ) { Iconos.Mas(PalomarColors.Cobalto.copy(alpha = 0.5f), tam = 28.dp) }
                hueco.tipo == TipoHueco.FUERA -> Relleno(PalomarColors.Almagra) {
                    Text("FUERA", style = PalomarType.TituloPantalla.copy(fontSize = 30.sp, lineHeight = 30.sp), color = PalomarColors.Cal)
                }
                imagen != null -> Image(imagen, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                // Plato sin foto: azulejo suave con el rombo de la marca.
                else -> Box(Modifier.fillMaxSize().background(PalomarColors.Linea), contentAlignment = Alignment.Center) {
                    AzulejoSuave(Modifier.fillMaxSize())
                    Iconos.Seccion("varios", PalomarColors.Cobalto.copy(alpha = 0.55f), tam = 30.dp)
                }
            }
            val etiqueta = when {
                hueco?.tipo == TipoHueco.SOBRAS -> "SOBRAS"
                repite -> "REPITE"
                else -> null
            }
            if (etiqueta != null) {
                Text(
                    etiqueta, style = PalomarType.Etiqueta.copy(fontSize = 12.sp), color = PalomarColors.Tinta,
                    modifier = Modifier.padding(8.dp).background(PalomarColors.Albero).padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(franja.etiqueta.uppercase(), style = PalomarType.Etiqueta.copy(fontSize = 12.sp), color = PalomarColors.Cobalto)
        Text(
            textoHueco(hueco, receta),
            style = PalomarType.Cuerpo.copy(fontSize = 16.sp, lineHeight = 20.sp),
            color = if (hueco == null) PalomarColors.Apagado else PalomarColors.Tinta,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Ajedrezado de azulejo muy tenue, de fondo para los platos sin foto. */
@Composable
private fun AzulejoSuave(modifier: Modifier) {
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

@Composable
private fun Relleno(color: Color, contenido: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(color), contentAlignment = Alignment.Center) { contenido() }
}

fun textoHueco(h: Hueco?, receta: Receta?): String = when (h?.tipo) {
    null -> "Sin planear"
    TipoHueco.RECETA -> receta?.nombre ?: h.texto
    TipoHueco.FUERA -> h.texto.ifBlank { "Fuera de casa" }
    TipoHueco.SOBRAS -> if (h.texto.isBlank()) "Sobras" else "Sobras de ${h.texto.replaceFirstChar { it.lowercase() }}"
    TipoHueco.TEXTO -> h.texto
}
