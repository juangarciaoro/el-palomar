package com.juangarciaoro.elpalomar.ui.recetas

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.ui.components.AvisoDeshacer
import com.juangarciaoro.elpalomar.ui.components.BotonPrincipal
import com.juangarciaoro.elpalomar.ui.components.BotonSecundario
import com.juangarciaoro.elpalomar.ui.components.FranjaAzulejo
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.components.SinFoto
import com.juangarciaoro.elpalomar.ui.components.TituloSeccion
import com.juangarciaoro.elpalomar.ui.components.decodificarBase64
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

/** Detalle de una receta: foto grande, enlace e ingredientes (con "añadir a la compra"). */
@Composable
fun RecetaDetalleScreen(hogarId: String, recetaId: String, onVolver: () -> Unit, onEditar: () -> Unit) {
    val vm: RecetasViewModel = viewModel(key = "receta-$hogarId", factory = RecetasViewModel.factory(hogarId))
    val e by vm.estado.collectAsStateWithLifecycle()
    val compra by vm.compraActual.collectAsStateWithLifecycle()
    val fotos by vm.fotos.collectAsStateWithLifecycle()
    val receta = e.todas.firstOrNull { it.id == recetaId }
    val abrirEnlace = LocalUriHandler.current

    // Si cambia la miniatura (se ha puesto una foto nueva al editar), se vuelve a cargar la foto grande.
    LaunchedEffect(receta?.id, receta?.miniatura) { receta?.let(vm::recargarFoto) }
    var ponerEnMenu by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(PalomarColors.Cal).verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.1f)) {
            val miniatura = remember(receta?.miniatura) { decodificarBase64(receta?.miniatura) }
            val imagen = receta?.id?.let { fotos[it] } ?: miniatura
            if (imagen != null) Image(imagen, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else SinFoto(Modifier.fillMaxSize(), tamIcono = 48.dp)
            // Botón volver sobre la foto, bajo la barra de estado.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(12.dp).size(48.dp)
                    .background(PalomarColors.Cobalto)
                    .semantics { contentDescription = "Volver" }
                    .clickable(role = Role.Button, onClick = onVolver),
            ) { Iconos.Volver(PalomarColors.Cal) }
        }
        FranjaAzulejo()

        if (receta == null) {
            Text(if (e.cargando) "Cargando…" else "Esta receta ya no existe.", style = PalomarType.Cuerpo, color = PalomarColors.Secundario, modifier = Modifier.padding(16.dp))
            return@Column
        }

        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(metaReceta(receta), style = PalomarType.Etiqueta, color = PalomarColors.Cobalto)
            Text(receta.nombre.uppercase(), style = PalomarType.TituloPantalla.copy(fontSize = 38.sp, lineHeight = 38.sp), color = PalomarColors.Tinta, modifier = Modifier.padding(top = 4.dp))

            val enlace = receta.enlace.trim()
            if (enlace.isNotEmpty()) {
                val url = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(enlace)) enlace else "https://$enlace"
                val sitio = runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull() ?: "enlace"
                Spacer(Modifier.height(14.dp))
                BotonSecundario("Ver receta en $sitio", onClick = { runCatching { abrirEnlace.openUri(url) } }, modifier = Modifier.fillMaxWidth())
            }

            if (receta.ingredientes.isNotEmpty()) {
                TituloSeccion("Ingredientes")
                receta.ingredientes.forEach { ing ->
                    val ya = remember(compra.items, ing) { vm.enLaCompra(ing) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                            .clickable(enabled = !ya, role = Role.Button, onClickLabel = "Añadir a la compra") { vm.anadirALaCompra(listOf(ing)) },
                    ) {
                        Text(ing.nombre, style = PalomarType.Cuerpo, color = PalomarColors.Tinta, modifier = Modifier.weight(1f))
                        if (ing.cantidad.isNotBlank()) Text(ing.cantidad, style = PalomarType.Numero.copy(fontSize = 16.sp), color = PalomarColors.Secundario, modifier = Modifier.padding(end = 12.dp))
                        if (ya) Text("EN LA COMPRA", style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
                        else Iconos.Mas(PalomarColors.Cobalto, tam = 20.dp)
                    }
                    Separador()
                }
                val faltan = receta.ingredientes.count { !vm.enLaCompra(it) }
                Spacer(Modifier.height(14.dp))
                if (faltan > 0) BotonPrincipal("Añadir $faltan a la compra", onClick = { vm.anadirALaCompra(receta.ingredientes) }, modifier = Modifier.fillMaxWidth())
                else Text("Todo está ya en la compra.", style = PalomarType.Nota, color = PalomarColors.Secundario)
            }
            Spacer(Modifier.height(24.dp))
            BotonSecundario("Poner en el menú", onClick = { ponerEnMenu = true }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            BotonSecundario("Editar receta", onClick = onEditar, modifier = Modifier.fillMaxWidth())
            // Hueco para que el aviso de «Deshacer» no tape los botones.
            Spacer(Modifier.height(64.dp))
        }
    }
    AvisoDeshacer(vm.deshacer, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars))
    }

    if (ponerEnMenu && receta != null) HojaPonerEnMenu(receta, vm, onCerrar = { ponerEnMenu = false })
}
