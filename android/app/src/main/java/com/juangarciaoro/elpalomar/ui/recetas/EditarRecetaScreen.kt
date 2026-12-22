package com.juangarciaoro.elpalomar.ui.recetas

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.data.modelo.Momento
import com.juangarciaoro.elpalomar.ui.components.BotonPrincipal
import com.juangarciaoro.elpalomar.ui.components.BotonSecundario
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.CampoTexto
import com.juangarciaoro.elpalomar.ui.components.DialogoConfirmar
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Opcion
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.components.SinFoto
import com.juangarciaoro.elpalomar.ui.components.TituloSeccion
import com.juangarciaoro.elpalomar.ui.components.decodificarBase64
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

/**
 * Alta o edición de una receta.
 * @param onGuardada recibe el id de la receta guardada.
 * @param onBorrada se llama tras borrar la receta.
 */
@Composable
fun EditarRecetaScreen(
    hogarId: String,
    recetaId: String?,
    enlaceInicial: String?,
    onVolver: () -> Unit,
    onGuardada: (String) -> Unit,
    onBorrada: () -> Unit,
) {
    val vm: EditarRecetaViewModel = viewModel(
        key = "editar-$hogarId-${recetaId ?: "nueva"}",
        factory = EditarRecetaViewModel.factory(hogarId, recetaId, enlaceInicial),
    )
    val fotos by vm.fotos.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmarBorrar by remember { mutableStateOf(false) }
    var confirmarDescartar by remember { mutableStateOf(false) }

    // "Atrás" con cambios sin guardar: se pregunta antes de perderlos.
    val salir = { if (vm.hayCambios()) confirmarDescartar = true else onVolver() }
    BackHandler(onBack = salir)

    // Galería: selector de fotos del sistema (no necesita permisos).
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::elegirFoto) }
    // Cámara: la app de cámara guarda la foto en una Uri nuestra.
    var uriCamara by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) uriCamara?.let(vm::elegirFoto) }

    // Foto recién elegida: primero se encuadra.
    vm.fotoAEncuadrar?.let { EncuadreFoto(it, onUsar = vm::usarEncuadre, onCancelar = vm::cancelarEncuadre) }

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal).windowInsetsPadding(WindowInsets.navigationBars).imePadding()) {
        Cabecera(
            titulo = if (recetaId == null) "Nueva receta" else "Editar",
            subtitulo = if (recetaId == null) "Recetas" else vm.original?.nombre ?: "Recetas",
            navegacion = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "Volver sin guardar" }
                        .clickable(role = Role.Button, onClick = salir),
                ) { Iconos.Volver(PalomarColors.SobreMarca) }
            },
        )
        if (vm.cargando) {
            Text("Cargando…", style = PalomarType.Cuerpo, color = PalomarColors.Secundario, modifier = Modifier.padding(16.dp))
            return@Column
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            // ─── Foto ───
            Box(Modifier.fillMaxWidth().aspectRatio(1.3f)) {
                val miniatura = remember(vm.original?.miniatura) { decodificarBase64(vm.original?.miniatura) }
                val imagen = vm.fotoNuevaImagen ?: vm.original?.id?.let { fotos[it] } ?: miniatura
                if (imagen != null) Image(imagen, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else SinFoto(Modifier.fillMaxSize(), tamIcono = 44.dp)
                if (vm.procesandoFoto) {
                    Text(
                        "PREPARANDO FOTO…", style = PalomarType.Etiqueta, color = PalomarColors.SobreAlbero,
                        modifier = Modifier.align(Alignment.Center).background(PalomarColors.Albero).padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonSecundario("Galería", onClick = {
                    galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, modifier = Modifier.weight(1f))
                BotonSecundario("Cámara", onClick = {
                    val uri = Fotos.uriParaCamara(context)
                    uriCamara = uri
                    camara.launch(uri)
                }, modifier = Modifier.weight(1f))
            }

            // ─── Datos ───
            TituloSeccion("Receta")
            CampoTexto(vm.nombre, { vm.nombre = it.take(100) }, "Nombre")
            Spacer(Modifier.height(10.dp))
            Text("¿PARA CUÁNDO?", style = PalomarType.Etiqueta, color = PalomarColors.Cobalto)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Momento.entries.forEach { m -> Opcion(m.etiqueta, vm.momento == m, onClick = { vm.momento = m }) }
            }
            Spacer(Modifier.height(10.dp))
            CampoTexto(vm.enlace, { vm.enlace = it.take(500) }, "Enlace (TikTok, blog…)")
            // Webs de recetas: leer de la página nombre, ingredientes y foto (plan v2.2, punto 17).
            if (vm.leyendoEnlace) {
                Text("Leyendo la receta de la página…", style = PalomarType.Nota, color = PalomarColors.Secundario, modifier = Modifier.padding(top = 8.dp))
            } else if (vm.enlaceLegible()) {
                Spacer(Modifier.height(8.dp))
                BotonSecundario("Rellenar desde el enlace", onClick = vm::rellenarDesdeEnlace, modifier = Modifier.fillMaxWidth())
            }
            vm.avisoEnlace?.let { Text(it, style = PalomarType.Nota, color = PalomarColors.Secundario, modifier = Modifier.padding(top = 8.dp)) }

            // ─── Ingredientes ───
            TituloSeccion("Ingredientes")
            vm.ingredientes.forEachIndexed { i, ing ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(ing.nombre, style = PalomarType.Cuerpo, color = PalomarColors.Tinta, modifier = Modifier.weight(1f))
                    if (ing.cantidad.isNotBlank()) Text(ing.cantidad, style = PalomarType.Nota, color = PalomarColors.Secundario, modifier = Modifier.padding(end = 8.dp))
                    Text(
                        "QUITAR", style = PalomarType.Etiqueta, color = PalomarColors.Almagra,
                        modifier = Modifier.clickable(role = Role.Button) { vm.quitarIngrediente(i) }.padding(12.dp),
                    )
                }
                Separador()
            }
            NuevoIngrediente(vm)

            vm.error?.let { Text(it, style = PalomarType.Cuerpo, color = PalomarColors.Almagra, modifier = Modifier.padding(top = 12.dp)) }
            Spacer(Modifier.height(20.dp))
            BotonPrincipal(
                "Guardar", enabled = !vm.procesandoFoto, modifier = Modifier.fillMaxWidth(),
                onClick = { vm.guardar()?.let(onGuardada) },
            )
            if (recetaId != null) {
                Spacer(Modifier.height(12.dp))
                BotonSecundario("Borrar receta", color = PalomarColors.Almagra, onClick = { confirmarBorrar = true }, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    if (confirmarDescartar) {
        DialogoConfirmar(
            "Descartar cambios", "Hay cambios sin guardar en la receta. Si sales ahora se perderán.", "Descartar",
            onConfirmar = onVolver, onCancelar = { confirmarDescartar = false },
        )
    }
    if (confirmarBorrar) {
        DialogoConfirmar(
            "Borrar receta", "Se borrará «${vm.nombre}» con su foto. Los menús que la usaban mantendrán el nombre.", "Borrar",
            onConfirmar = { vm.borrar(); onBorrada() }, onCancelar = { confirmarBorrar = false },
        )
    }
}

/** Fila para añadir un ingrediente: nombre (con sugerencias del catálogo) y cantidad opcional. */
@Composable
private fun NuevoIngrediente(vm: EditarRecetaViewModel) {
    var nombre by rememberSaveable { mutableStateOf("") }
    var cantidad by rememberSaveable { mutableStateOf("") }
    val sugerencias = remember(nombre) { vm.sugerencias(nombre) }
    fun anadir() {
        vm.anadirIngrediente(nombre, cantidad)
        nombre = ""; cantidad = ""
    }

    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        CampoTexto(nombre, { nombre = it.take(60) }, "Ingrediente", modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        CampoTexto(cantidad, { cantidad = it.take(20) }, "Cantidad", modifier = Modifier.width(110.dp), onListo = { anadir() })
    }
    // Sugerencias del catálogo mientras se escribe (si no es ya exactamente un producto).
    sugerencias.filter { it.nombre != nombre }.forEach { p ->
        Text(
            p.nombre, style = PalomarType.Cuerpo, color = PalomarColors.Cobalto,
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { nombre = p.nombre }.padding(vertical = 10.dp),
        )
    }
    Spacer(Modifier.height(8.dp))
    BotonSecundario("Añadir ingrediente", onClick = { anadir() }, modifier = Modifier.fillMaxWidth())
}
