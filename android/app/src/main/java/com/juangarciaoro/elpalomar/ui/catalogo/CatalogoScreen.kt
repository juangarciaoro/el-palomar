package com.juangarciaoro.elpalomar.ui.catalogo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.data.modelo.Producto
import com.juangarciaoro.elpalomar.data.modelo.Seccion
import com.juangarciaoro.elpalomar.ui.compra.CabeceraSeccion
import com.juangarciaoro.elpalomar.ui.components.BotonPrincipal
import com.juangarciaoro.elpalomar.ui.components.BotonSecundario
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.CampoTexto
import com.juangarciaoro.elpalomar.ui.components.DialogoConfirmar
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Opcion
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

/** Catálogo del hogar: buscar productos y cambiarles el nombre, la sección o borrarlos. */
@Composable
fun CatalogoScreen(hogarId: String, onVolver: () -> Unit) {
    val vm: CatalogoViewModel = viewModel(key = "catalogo-$hogarId", factory = CatalogoViewModel.factory(hogarId))
    val e by vm.estado.collectAsStateWithLifecycle()
    // El texto vive aquí (no en el ViewModel) para no perder letras al escribir deprisa.
    var busqueda by rememberSaveable { mutableStateOf("") }
    var editandoId by rememberSaveable { mutableStateOf<String?>(null) }
    val grupos = remember(e, busqueda) { e.grupos(busqueda) }

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal).imePadding()) {
        Cabecera(
            titulo = "Catálogo",
            subtitulo = "Compra",
            navegacion = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "Volver" }
                        .clickable(role = Role.Button, onClick = onVolver),
                ) { Iconos.Volver(PalomarColors.Cal) }
            },
            accion = { if (!e.cargando) Contador(e.catalogo.size) },
        )
        CampoTexto(
            busqueda, { busqueda = it.take(40) }, "Busca un producto",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (!e.cargando && grupos.isEmpty()) {
                item { Text("No hay ningún producto así.", style = PalomarType.Cuerpo, color = PalomarColors.Secundario, modifier = Modifier.padding(16.dp)) }
            }
            grupos.forEach { (seccion, productos) ->
                item(key = "s-${seccion.id}") { CabeceraSeccion(seccion, productos.size) }
                items(productos, key = { it.id }) { p -> FilaProducto(p, onClick = { editandoId = p.id }) }
            }
        }
    }

    editandoId?.let { id ->
        // Se busca el producto actual para reflejar los cambios mientras la hoja está abierta.
        val actual = e.catalogo.firstOrNull { it.id == id }
        if (actual == null) LaunchedEffect(id) { if (!e.cargando) editandoId = null }
        else HojaProducto(actual, e.secciones, vm, onCerrar = { editandoId = null })
    }
}

@Composable
private fun Contador(n: Int) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.rotate(-2f).background(PalomarColors.Albero).padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text("$n", style = PalomarType.Numero.copy(fontSize = 38.sp, lineHeight = 36.sp), color = PalomarColors.Tinta)
        Text("PRODUCTOS", style = PalomarType.Etiqueta.copy(fontSize = 11.sp), color = PalomarColors.Tinta)
    }
}

@Composable
private fun FilaProducto(p: Producto, onClick: () -> Unit) {
    Column {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.fillMaxWidth().height(52.dp)
                .clickable(role = Role.Button, onClickLabel = "Editar", onClick = onClick)
                .padding(horizontal = 16.dp),
        ) {
            Text(p.nombre, style = PalomarType.Cuerpo, color = PalomarColors.Tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Separador(Modifier.padding(start = 16.dp))
    }
}

/** Hoja inferior para editar un producto: nombre, sección y borrar. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HojaProducto(p: Producto, secciones: List<Seccion>, vm: CatalogoViewModel, onCerrar: () -> Unit) {
    var nombre by rememberSaveable(p.id) { mutableStateOf(p.nombre) }
    var error by remember(p.id) { mutableStateOf<String?>(null) }
    var confirmarBorrar by remember { mutableStateOf(false) }
    val cambiado = nombre.trim() != p.nombre

    ModalBottomSheet(
        onDismissRequest = onCerrar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(0.dp),
        containerColor = PalomarColors.Cal,
        dragHandle = null,
    ) {
        Box(Modifier.fillMaxWidth().height(6.dp).background(PalomarColors.Cobalto))
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 16.dp)) {
            Text(p.nombre.uppercase(), style = PalomarType.Seccion.copy(fontSize = 24.sp), color = PalomarColors.Tinta)

            Text("NOMBRE", style = PalomarType.Etiqueta, color = PalomarColors.Cobalto, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
            CampoTexto(nombre, { nombre = it.take(60); error = null }, "Nombre del producto", onListo = { if (cambiado) error = vm.renombrar(p, nombre) })
            error?.let { Text(it, style = PalomarType.Nota, color = PalomarColors.Almagra, modifier = Modifier.padding(top = 6.dp)) }
            if (cambiado) {
                Spacer(Modifier.height(8.dp))
                BotonPrincipal("Guardar nombre", onClick = { error = vm.renombrar(p, nombre) }, modifier = Modifier.fillMaxWidth())
            }

            Text("SECCIÓN", style = PalomarType.Etiqueta, color = PalomarColors.Cobalto, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                secciones.forEach { s -> Opcion(s.nombre, s.id == p.seccionId, onClick = { vm.mover(p, s.id) }) }
            }

            Spacer(Modifier.height(24.dp))
            BotonSecundario("Borrar del catálogo", color = PalomarColors.Almagra, modifier = Modifier.fillMaxWidth(), onClick = { confirmarBorrar = true })
        }
    }
    if (confirmarBorrar) {
        DialogoConfirmar(
            "Borrar producto",
            "«${p.nombre}» dejará de salir al escribir en la compra. Lo que ya esté en la lista no se toca.",
            "Borrar",
            onConfirmar = { vm.borrar(p); onCerrar() },
            onCancelar = { confirmarBorrar = false },
        )
    }
}
