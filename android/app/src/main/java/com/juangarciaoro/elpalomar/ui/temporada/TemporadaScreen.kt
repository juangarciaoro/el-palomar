package com.juangarciaoro.elpalomar.ui.temporada

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.data.modelo.CategoriaTemporada
import com.juangarciaoro.elpalomar.data.modelo.EstadoTemporada
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Opcion
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import java.time.Month
import java.time.format.TextStyle

/** Qué fruta, verdura y pescado hay cada mes; desde aquí se puede apuntar a la compra. */
@Composable
fun TemporadaScreen(hogarId: String, onVolver: () -> Unit) {
    val vm: TemporadaViewModel = viewModel(key = "temporada-$hogarId", factory = TemporadaViewModel.factory(hogarId))
    val e by vm.estado.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal)) {
        Cabecera(
            titulo = "Temporada",
            subtitulo = "Compra",
            navegacion = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "Volver" }
                        .clickable(role = Role.Button, onClick = onVolver),
                ) { Iconos.Volver(PalomarColors.SobreMarca) }
            },
            accion = { if (!e.cargando) Contador(e.total) },
        )

        SelectorMes(e.mes, vm::mesAnterior, vm::mesSiguiente)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Opcion("Todo", e.categoria == null, onClick = { vm.filtrar(null) })
            CategoriaTemporada.entries.forEach { c -> Opcion(c.etiqueta, e.categoria == c, onClick = { vm.filtrar(c) }) }
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (!e.cargando && e.grupos.isEmpty()) {
                item { Text("Nada de temporada este mes.", style = PalomarType.Cuerpo, color = PalomarColors.Secundario, modifier = Modifier.padding(16.dp)) }
            }
            e.grupos.forEach { (estado, filas) ->
                item(key = "g-$estado") { CabeceraGrupo(estado, filas.size) }
                items(filas, key = { it.producto.id }) { f ->
                    FilaProducto(f, e.mes, mostrarTipo = e.categoria == null, onAnadir = { vm.anadirALaCompra(f.producto) })
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun Contador(n: Int) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.rotate(-2f).background(PalomarColors.Albero).padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text("$n", style = PalomarType.Numero.copy(fontSize = 38.sp, lineHeight = 36.sp), color = PalomarColors.SobreAlbero)
        Text("PRODUCTOS", style = PalomarType.Etiqueta.copy(fontSize = 11.sp), color = PalomarColors.SobreAlbero)
    }
}

/** ‹ DICIEMBRE › — por defecto el mes actual. */
@Composable
private fun SelectorMes(mes: Int, onAnterior: () -> Unit, onSiguiente: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Mes anterior" }.clickable(role = Role.Button, onClick = onAnterior),
        ) { Iconos.Volver(PalomarColors.Cobalto) }
        Text(
            nombreMes(mes).uppercase(),
            style = PalomarType.Seccion.copy(fontSize = 26.sp),
            color = PalomarColors.Tinta,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Mes siguiente" }.clickable(role = Role.Button, onClick = onSiguiente),
        ) { Iconos.Volver(PalomarColors.Cobalto, Modifier.rotate(180f)) }
    }
}

@Composable
private fun CabeceraGrupo(estado: EstadoTemporada, n: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 4.dp),
    ) {
        Box(Modifier.size(14.dp).background(colorEstado(estado)))
        Text(estado.etiqueta.uppercase(), style = PalomarType.Seccion, color = PalomarColors.Cobalto)
        Box(Modifier.weight(1f).height(2.dp).background(PalomarColors.Linea))
        Text("$n", style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
    }
}

@Composable
private fun FilaProducto(f: FilaTemporada, mes: Int, mostrarTipo: Boolean, onAnadir: () -> Unit) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(f.producto.nombre, style = PalomarType.Cuerpo, color = PalomarColors.Tinta, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (mostrarTipo) Text(f.producto.categoria.etiqueta.uppercase(), style = PalomarType.Etiqueta.copy(fontSize = 11.sp), color = PalomarColors.Secundario)
                }
                Spacer(Modifier.height(6.dp))
                BarraMeses(f.producto.meses, f.producto.optimo, mes)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(start = 12.dp).size(width = 64.dp, height = 48.dp)
                    .semantics { contentDescription = if (f.enLista) "Ya está en la compra" else "Añadir ${f.producto.nombre} a la compra" }
                    .clickable(enabled = !f.enLista, role = Role.Button, onClick = onAnadir),
            ) {
                if (f.enLista) Text("EN LA\nCOMPRA", style = PalomarType.Etiqueta.copy(fontSize = 11.sp, lineHeight = 12.sp), color = PalomarColors.Almagra)
                else Iconos.Mas(PalomarColors.Cobalto)
            }
        }
        Separador(Modifier.padding(start = 16.dp))
    }
}

/** Los 12 meses en una tira: lleno = en su punto, claro = hay, gris = no hay; el mes mostrado, más alto. */
@Composable
private fun BarraMeses(meses: Set<Int>, optimo: Set<Int>, mesActual: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth().height(10.dp)) {
        for (m in 1..12) {
            val color: Color = when (m) {
                in optimo -> PalomarColors.Cobalto
                in meses -> PalomarColors.CobaltoClaro
                else -> PalomarColors.Linea
            }
            Box(Modifier.weight(1f).height(if (m == mesActual) 10.dp else 5.dp).background(color))
        }
    }
}

private fun colorEstado(e: EstadoTemporada): Color = when (e) {
    EstadoTemporada.OPTIMO -> PalomarColors.Cobalto
    EstadoTemporada.ENTRANDO, EstadoTemporada.PLENA -> PalomarColors.CobaltoClaro
    EstadoTemporada.SALIENDO -> PalomarColors.Albero
}

private fun nombreMes(mes: Int): String = Month.of(mes).getDisplayName(TextStyle.FULL_STANDALONE, DatosCabecera.ES)
