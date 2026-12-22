package com.juangarciaoro.elpalomar.ui.recetas

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.data.modelo.Momento
import com.juangarciaoro.elpalomar.data.modelo.Receta
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.CampoTexto
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Opcion
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.juangarciaoro.elpalomar.ui.components.SinFoto
import com.juangarciaoro.elpalomar.ui.components.decodificarBase64
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

@Composable
fun RecetasScreen(cab: DatosCabecera, hogarId: String, onAbrir: (String) -> Unit, onNueva: () -> Unit) {
    val vm: RecetasViewModel = viewModel(key = "recetas-$hogarId", factory = RecetasViewModel.factory(hogarId))
    val e by vm.estado.collectAsStateWithLifecycle()
    val fotos by vm.fotos.collectAsStateWithLifecycle()
    // El texto vive aquí (no en el ViewModel): si el campo esperase al estado asíncrono se perderían letras.
    var texto by rememberSaveable { mutableStateOf(e.busqueda) }

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal).imePadding()) {
        Cabecera(
            titulo = "Recetas",
            subtitulo = cab.subtitulo,
            accion = {
                if (e.todas.isNotEmpty()) {
                    Text(
                        "${e.todas.size}",
                        style = PalomarType.Numero.copy(fontSize = 34.sp, lineHeight = 34.sp),
                        color = PalomarColors.SobreAlbero,
                        modifier = Modifier.rotate(-2f).background(PalomarColors.Albero).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            },
        )
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            CampoTexto(texto, { texto = it; vm.buscar(it) }, "Busca por nombre o ingrediente")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FiltroRecetas.entries.forEach { f -> Opcion(f.etiqueta, e.filtro == f, onClick = { vm.filtrar(f) }) }
                Spacer(Modifier.weight(1f))
                // Nueva receta
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp).background(PalomarColors.Cobalto)
                        .semantics { contentDescription = "Nueva receta" }
                        .clickable(role = Role.Button, onClick = onNueva),
                ) { Iconos.Mas(PalomarColors.Cal) }
            }
        }

        if (!e.cargando && e.visibles.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (e.todas.isEmpty()) "Todavía no hay recetas." else "Ninguna receta con «${e.busqueda}».",
                    style = PalomarType.Cuerpo, color = PalomarColors.Secundario,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(e.visibles, key = { it.id }) { r ->
                    // La foto grande se pide solo cuando la tarjeta aparece en pantalla.
                    LaunchedEffect(r.id) { vm.pedirFoto(r) }
                    TarjetaReceta(r, fotos[r.id], onClick = { onAbrir(r.id) })
                }
            }
        }
    }
}

@Composable
private fun TarjetaReceta(r: Receta, foto: ImageBitmap?, onClick: () -> Unit) {
    val miniatura = remember(r.miniatura) { decodificarBase64(r.miniatura) }
    val imagen = foto ?: miniatura
    Column(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            if (imagen != null) Image(imagen, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else SinFoto(Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(6.dp))
        Text(
            r.nombre, style = PalomarType.Cuerpo.copy(fontSize = 16.sp, lineHeight = 20.sp), color = PalomarColors.Tinta,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(metaReceta(r), style = PalomarType.Etiqueta.copy(fontSize = 12.sp), color = PalomarColors.Secundario)
    }
}

/** "ALMUERZO · 5 INGREDIENTES" */
fun metaReceta(r: Receta): String {
    val n = r.ingredientes.size
    val ingr = if (n == 1) "1 ingrediente" else "$n ingredientes"
    return (if (r.momento == Momento.AMBOS) ingr else "${r.momento.etiqueta} · $ingr").uppercase()
}
