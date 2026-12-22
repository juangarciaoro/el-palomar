package com.juangarciaoro.elpalomar.ui.compra

import com.juangarciaoro.elpalomar.data.modelo.InicioSemana
import com.juangarciaoro.elpalomar.data.modelo.PlatoDeCompra
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Seccion
import com.juangarciaoro.elpalomar.ui.components.AvisoDeshacer
import com.juangarciaoro.elpalomar.ui.components.BotonSecundario
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.EtiquetaPrecio
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Opcion
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

@Composable
fun CompraScreen(
    cab: DatosCabecera,
    hogarId: String,
    inicioSemana: InicioSemana,
    onTemporada: () -> Unit,
    /** Abrir con el cursor en «¿Qué falta?» (desde el «+» del widget). */
    enfocarAnadir: Boolean = false,
    onEnfocado: () -> Unit = {},
) {
    val vm: CompraViewModel = viewModel(
        key = "compra-$hogarId-${inicioSemana.dia}-${inicioSemana.franja}",
        factory = CompraViewModel.factory(hogarId, inicioSemana),
    )
    val e by vm.estado.collectAsStateWithLifecycle()
    var editando by remember { mutableStateOf<ItemLista?>(null) }
    // Modo «en el súper»: se recuerda en el móvil hasta que se apaga con su botón.
    val contexto = LocalContext.current
    var enSuper by remember { mutableStateOf(ModoSuper.leer(contexto)) }
    val cambiarSuper = { enSuper = !enSuper; ModoSuper.guardar(contexto, enSuper) }
    // En el súper, lo cogido se va al final de toda la lista (bloque «Cogido») y arriba solo queda lo que falta.
    val grupos = remember(e.grupos, enSuper) { if (enSuper) gruposEnSuper(e.grupos) else e.grupos }

    // En el súper: mientras la Compra está a la vista, la pantalla no se apaga sola.
    val vista = LocalView.current
    DisposableEffect(vista) {
        vista.keepScreenOn = true
        onDispose { vista.keepScreenOn = false }
    }

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal).imePadding()) {
        Cabecera(
            titulo = "Compra",
            subtitulo = cab.subtitulo,
            accion = { if (e.pendientes > 0) ContadorPendientes(e.pendientes) },
        )
        Accesos(onTemporada, enSuper, cambiarSuper)

        Box(Modifier.weight(1f)) {
            if (!e.cargando && e.items.isEmpty()) {
                ListaVacia()
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)) {
                    grupos.forEach { g ->
                        item(key = "s-${g.seccion.id}") { CabeceraSeccion(g.seccion, g.pendientes) }
                        items(g.items, key = { it.id }) { item ->
                            FilaItem(
                                item = item,
                                platos = e.platos[item.id].orEmpty(),
                                grande = enSuper,
                                onAlternar = { vm.alternarCogido(item) },
                                onEditar = { editando = item },
                            )
                        }
                    }
                    if (e.cogidos > 0) {
                        item(key = "limpiar") {
                            BotonSecundario(
                                "Quitar lo cogido (${e.cogidos})",
                                onClick = vm::quitarCogidos, // sin confirmar: se puede deshacer
                                color = PalomarColors.Almagra,
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                            )
                        }
                    }
                }
            }
        }

        AvisoDeshacer(vm.deshacer)
        // En el súper no se añade: sin la caja, hay más sitio para la lista.
        if (!enSuper) BarraAnadir(vm, e.secciones, e.loDeSiempre, enfocarAnadir, onEnfocado)
    }

    editando?.let { original ->
        // Se busca el elemento actual para reflejar los cambios mientras la hoja está abierta.
        val actual = e.items.firstOrNull { it.id == original.id }
        if (actual == null) LaunchedEffect(original.id) { editando = null }
        else HojaEditar(actual, e.secciones, vm, onCerrar = { editando = null })
    }
}

/**
 * Tira bajo la cabecera: «De temporada» y el botón del modo «en el súper».
 * (El catálogo está en Ajustes: es mantenimiento.) En el súper, la tira es solo el botón para salir.
 */
@Composable
private fun Accesos(onTemporada: () -> Unit, enSuper: Boolean, onSuper: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (enSuper) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize().background(PalomarColors.Albero)
                        .clickable(role = Role.Button, onClickLabel = "Salir del modo en el súper", onClick = onSuper)
                        .padding(horizontal = 16.dp),
                ) {
                    Text("EN EL SÚPER", style = PalomarType.Etiqueta, color = PalomarColors.SobreAlbero, modifier = Modifier.weight(1f))
                    Text("SALIR", style = PalomarType.Boton, color = PalomarColors.SobreAlbero)
                }
            } else {
                Acceso("De temporada", onTemporada, Modifier.weight(1f))
                Box(Modifier.width(1.dp).fillMaxHeight().background(PalomarColors.Linea))
                Acceso("En el súper", onSuper, Modifier.weight(1f))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(PalomarColors.Linea))
    }
}

/** Modo «en el súper» (plan v2.2, punto 16): se guarda en el móvil, no en el hogar (es de cada uno). */
private object ModoSuper {
    private fun prefs(c: Context) = c.getSharedPreferences("compra", Context.MODE_PRIVATE)
    fun leer(c: Context): Boolean = prefs(c).getBoolean("modoSuper", false)
    fun guardar(c: Context, activo: Boolean) = prefs(c).edit().putBoolean("modoSuper", activo).apply()
}

@Composable
private fun Acceso(texto: String, onClick: () -> Unit, modifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxSize().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
    ) {
        Text(texto.uppercase(), style = PalomarType.Etiqueta, color = PalomarColors.Cobalto, modifier = Modifier.weight(1f))
        Iconos.Volver(PalomarColors.Cobalto, Modifier.rotate(180f).size(20.dp))
    }
}

@Composable
private fun ContadorPendientes(n: Int) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .rotate(-2f)
            .background(PalomarColors.Albero)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text("$n", style = PalomarType.Numero.copy(fontSize = 38.sp, lineHeight = 36.sp), color = PalomarColors.SobreAlbero)
        Text("POR COGER", style = PalomarType.Etiqueta.copy(fontSize = 11.sp), color = PalomarColors.SobreAlbero)
    }
}

/** Cabecera de una sección: icono en cuadro cobalto, nombre y un número (pendientes, productos…). */
@Composable
internal fun CabeceraSeccion(seccion: Seccion, pendientes: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 4.dp),
    ) {
        Box(Modifier.size(26.dp).background(PalomarColors.Cobalto), contentAlignment = Alignment.Center) {
            Iconos.Seccion(seccion.icono, PalomarColors.Cal)
        }
        Text(seccion.nombre.uppercase(), style = PalomarType.Seccion, color = PalomarColors.Cobalto)
        Box(Modifier.weight(1f).height(2.dp).background(PalomarColors.Linea))
        if (pendientes > 0) Text("$pendientes", style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilaItem(item: ItemLista, platos: List<PlatoDeCompra>, grande: Boolean, onAlternar: () -> Unit, onEditar: () -> Unit) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    role = Role.Checkbox,
                    onClickLabel = if (item.cogido) "Desmarcar" else "Marcar como cogido",
                    onLongClickLabel = "Editar",
                    onClick = onAlternar,
                    onLongClick = onEditar,
                )
                .padding(start = 16.dp, end = 8.dp)
                .heightIn(min = if (grande) 72.dp else 56.dp),
        ) {
            Casilla(item.cogido, if (grande) 34.dp else 26.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    item.nombre,
                    style = PalomarType.Cuerpo.copy(
                        textDecoration = if (item.cogido) TextDecoration.LineThrough else null,
                        fontSize = if (grande) 24.sp else PalomarType.Cuerpo.fontSize,
                        lineHeight = if (grande) 28.sp else PalomarType.Cuerpo.lineHeight,
                    ),
                    color = if (item.cogido) PalomarColors.Apagado else PalomarColors.Tinta,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // Para qué platos del menú es: "Lentejas (jue) · Arroz campero (sáb)".
                if (platos.isNotEmpty()) {
                    Text(
                        platos.joinToString(" · ") { it.etiqueta },
                        style = PalomarType.Nota,
                        color = if (item.cogido) PalomarColors.Apagado else PalomarColors.Secundario,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Las unidades abren la edición (cambiar cantidad, sección o quitar).
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(56.dp).semantics { contentDescription = "${item.unidades} unidades, editar" }
                    .clickable(role = Role.Button, onClick = onEditar),
            ) {
                if (item.cogido) Text("${item.unidades}", style = PalomarType.Numero, color = PalomarColors.Apagado)
                else EtiquetaPrecio("${item.unidades}")
            }
        }
        Separador(Modifier.padding(start = 16.dp))
    }
}

@Composable
private fun Casilla(marcada: Boolean, lado: androidx.compose.ui.unit.Dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(lado).then(
            if (marcada) Modifier.background(PalomarColors.Almagra)
            else Modifier.background(PalomarColors.Cobalto).padding(2.5.dp).background(PalomarColors.Cal),
        ),
    ) {
        if (marcada) Iconos.Check(PalomarColors.Cal)
    }
}

@Composable
private fun ListaVacia() {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("NO FALTA NADA", style = PalomarType.Seccion.copy(fontSize = 26.sp), color = PalomarColors.Cobalto)
        Spacer(Modifier.height(8.dp))
        Text("Apunta abajo lo que haga falta comprar.", style = PalomarType.Cuerpo, color = PalomarColors.Secundario)
    }
}

/** Caja "¿Qué falta?" con autocompletado y, si el producto es nuevo, elección de sección. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BarraAnadir(
    vm: CompraViewModel,
    secciones: List<Seccion>,
    loDeSiempre: List<com.juangarciaoro.elpalomar.data.modelo.Producto>,
    enfocar: Boolean,
    onEnfocado: () -> Unit,
) {
    var texto by remember { mutableStateOf("") }
    var enfocado by remember { mutableStateOf(false) }
    val foco = remember { FocusRequester() }
    val teclado = LocalSoftwareKeyboardController.current
    LaunchedEffect(enfocar) {
        if (!enfocar) return@LaunchedEffect
        foco.requestFocus()
        teclado?.show()
        onEnfocado()
    }
    val sugerencias = remember(texto, secciones) { vm.sugerencias(texto) }
    val exacto = remember(texto, secciones) { vm.productoExacto(texto) }
    // Solo se pregunta la sección si lo escrito no es (ni empieza como) un producto conocido.
    val q = remember(texto) { com.juangarciaoro.elpalomar.data.modelo.Normalizacion.normalizar(texto) }
    val esNuevo = texto.isNotBlank() && exacto == null && sugerencias.none { it.producto.nombreNorm.startsWith(q) }

    /** Añade lo escrito; si es nuevo va a `seccionId` (o a Varios con el botón +). */
    fun anadirTexto(seccionId: String? = null) {
        if (texto.isBlank()) return
        vm.anadir(texto, if (exacto == null) seccionId ?: vm.seccionPorDefecto() else null)
        texto = ""
    }

    Column(Modifier.fillMaxWidth().background(PalomarColors.Cal)) {
        // «Lo de siempre»: al tocar la caja sin haber escrito, lo habitual que no está pendiente.
        if (texto.isBlank() && enfocado && loDeSiempre.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(PalomarColors.Linea))
            Text(
                "LO DE SIEMPRE",
                style = PalomarType.Etiqueta, color = PalomarColors.Cobalto,
                modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 6.dp),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                loDeSiempre.forEach { p -> Opcion(p.nombre, seleccionada = false, onClick = { vm.anadir(p) }) }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (texto.isNotBlank()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(PalomarColors.Linea))
            // Altura máxima con scroll: con el teclado abierto, la caja de texto nunca se queda sin sitio.
            Column(Modifier.heightIn(max = 250.dp).verticalScroll(rememberScrollState())) {
            sugerencias.forEach { s ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(role = Role.Button) { vm.anadir(s.producto); texto = "" }
                        .padding(horizontal = 16.dp).height(48.dp),
                ) {
                    // Nombre + marca de temporada ocupan lo que sobra; la sección queda a la derecha.
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.producto.nombre, style = PalomarType.Cuerpo, color = PalomarColors.Tinta, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // Marca de temporada: "en su punto" destaca más que el resto.
                    s.temporada?.let { t ->
                        val optimo = t == com.juangarciaoro.elpalomar.data.modelo.EstadoTemporada.OPTIMO
                        Text(
                            if (optimo) "EN SU PUNTO" else "DE TEMPORADA",
                            style = PalomarType.Etiqueta.copy(fontSize = 11.sp),
                            color = if (optimo) PalomarColors.SobreAlbero else PalomarColors.Tinta,
                            modifier = Modifier.padding(start = 8.dp).background(if (optimo) PalomarColors.Albero else PalomarColors.CobaltoClaro).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    }
                    if (s.enLista != null) Text("YA HAY ${s.enLista.unidades} · +1", style = PalomarType.Etiqueta, color = PalomarColors.Almagra)
                    else Text(s.seccion?.nombre?.uppercase().orEmpty(), style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
                }
            }
            if (esNuevo && secciones.isNotEmpty()) {
                Text(
                    "AÑADIR «${texto.trim().uppercase()}» EN…",
                    style = PalomarType.Etiqueta, color = PalomarColors.Cobalto,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 6.dp),
                )
                // Tocar una sección añade el producto en ella (un solo toque).
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    secciones.forEach { s -> Opcion(s.nombre, seleccionada = false, onClick = { anadirTexto(s.id) }) }
                }
                Spacer(Modifier.height(6.dp))
            }
            }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(PalomarColors.Cobalto))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = texto,
                onValueChange = { texto = it.take(80) },
                placeholder = { Text("¿Qué falta?", style = PalomarType.Cuerpo, color = PalomarColors.Secundario) },
                singleLine = true,
                textStyle = PalomarType.Cuerpo,
                shape = RoundedCornerShape(0.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { anadirTexto() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PalomarColors.Cobalto, unfocusedBorderColor = PalomarColors.Cobalto,
                    cursorColor = PalomarColors.Cobalto, focusedTextColor = PalomarColors.Tinta, unfocusedTextColor = PalomarColors.Tinta,
                ),
                modifier = Modifier.weight(1f).focusRequester(foco).onFocusChanged { enfocado = it.isFocused },
            )
            Spacer(Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(56.dp).background(PalomarColors.Cobalto)
                    .semantics { contentDescription = "Añadir" }
                    .clickable(role = Role.Button) { anadirTexto() },
            ) { Iconos.Mas(PalomarColors.Cal) }
        }
    }
}

/** Hoja inferior para editar un elemento: unidades, sección y quitar. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HojaEditar(item: ItemLista, secciones: List<Seccion>, vm: CompraViewModel, onCerrar: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onCerrar, shape = RoundedCornerShape(0.dp), containerColor = PalomarColors.Cal, dragHandle = null) {
        Box(Modifier.fillMaxWidth().height(6.dp).background(PalomarColors.Cobalto))
        Column(Modifier.padding(16.dp).padding(bottom = 16.dp)) {
            Text(item.nombre.uppercase(), style = PalomarType.Seccion.copy(fontSize = 24.sp), color = PalomarColors.Tinta)

            Text("UNIDADES", style = PalomarType.Etiqueta, color = PalomarColors.Cobalto, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BotonCuadrado("Menos", enabled = item.unidades > 1, onClick = { vm.cambiarUnidades(item, item.unidades - 1) }) {
                    Iconos.Menos(if (item.unidades > 1) PalomarColors.Cobalto else PalomarColors.Apagado)
                }
                EtiquetaPrecio("${item.unidades}", modifier = Modifier.padding(horizontal = 16.dp))
                BotonCuadrado("Más", enabled = item.unidades < 99, onClick = { vm.cambiarUnidades(item, item.unidades + 1) }) {
                    Iconos.Mas(PalomarColors.Cobalto)
                }
            }

            Text("SECCIÓN", style = PalomarType.Etiqueta, color = PalomarColors.Cobalto, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                secciones.forEach { s -> Opcion(s.nombre, s.id == item.seccionId, onClick = { vm.cambiarSeccion(item, s.id) }) }
            }

            Spacer(Modifier.height(24.dp))
            BotonSecundario(
                "Quitar de la lista", color = PalomarColors.Almagra, modifier = Modifier.fillMaxWidth(),
                onClick = { vm.quitar(item); onCerrar() },
            )
        }
    }
}

@Composable
private fun BotonCuadrado(descripcion: String, enabled: Boolean, onClick: () -> Unit, contenido: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(48.dp)
            .background(PalomarColors.Linea)
            .semantics { contentDescription = descripcion }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) { contenido() }
}
