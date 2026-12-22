package com.juangarciaoro.elpalomar.ui.bebe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.data.modelo.Alimento
import com.juangarciaoro.elpalomar.data.modelo.Cara
import com.juangarciaoro.elpalomar.data.modelo.Prueba
import com.juangarciaoro.elpalomar.ui.components.AvisoDeshacer
import com.juangarciaoro.elpalomar.ui.components.BotonSecundario
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.CampoTexto
import com.juangarciaoro.elpalomar.ui.components.DialogoConfirmar
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Opcion
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.components.TituloSeccion
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DIA_CORTO = DateTimeFormatter.ofPattern("EEE d", DatosCabecera.ES)
private val DIA_LARGO = DateTimeFormatter.ofPattern("EEEE d", DatosCabecera.ES)

fun colorCara(c: Cara): Color = when (c) {
    Cara.ALEGRE -> PalomarColors.Cobalto
    Cara.NEUTRA -> PalomarColors.Secundario
    Cara.ENFADADA -> PalomarColors.Almagra
}

private fun diaCorto(f: LocalDate, hoy: LocalDate = LocalDate.now()) = when (f) {
    hoy -> "hoy"
    hoy.minusDays(1) -> "ayer"
    else -> f.format(DIA_CORTO).replace(".", "")
}

/** Carita de trazo: círculo, ojos y boca según la cara. */
@Composable
fun IconoCara(cara: Cara, modifier: Modifier = Modifier, tam: Dp = 28.dp, color: Color = colorCara(cara)) {
    val boca = when (cara) {
        Cara.ALEGRE -> "M7.5 14 C8.7 16 10.2 17 12 17 C13.8 17 15.3 16 16.5 14"
        Cara.NEUTRA -> "M8 15.5 H16"
        Cara.ENFADADA -> "M7.5 17 C8.7 15 10.2 14 12 14 C13.8 14 15.3 15 16.5 17"
    }
    val ruta = remember(cara) { PathParser().parsePathString(boca).toPath() }
    Canvas(modifier.size(tam)) {
        val k = size.minDimension / 24f
        scale(k, k, pivot = Offset.Zero) {
            drawCircle(color, radius = 10f, center = Offset(12f, 12f), style = Stroke(width = 2f))
            drawCircle(color, radius = 1.1f, center = Offset(8.5f, 9.5f))
            drawCircle(color, radius = 1.1f, center = Offset(15.5f, 9.5f))
            drawPath(ruta, color, style = Stroke(width = 2f, cap = StrokeCap.Round))
        }
    }
}

/** Los tres botones de cara (le gusta, ni fu ni fa, no le gusta). */
@Composable
private fun BotonesCara(onElegir: (Cara) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Cara.entries.forEach { c ->
            val color = colorCara(c)
            Column(
                Modifier.weight(1f).heightIn(min = 64.dp).border(2.dp, color).clickable(role = Role.Button) { onElegir(c) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconoCara(c)
                Text(c.texto.uppercase(), style = PalomarType.Etiqueta.copy(fontSize = 14.sp), color = color)
            }
        }
    }
}

private enum class Filtro(val texto: String) { TODOS("Todos"), GUSTA("Le gusta"), NO_GUSTA("No le gusta"), VIGILAR("A vigilar") }

/** Apartado «Alimentos» de la pestaña Bebé. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApartadoAlimentos(e: EstadoBebe, vm: BebeViewModel, onAlimento: (String) -> Unit) {
    var texto by rememberSaveable { mutableStateOf("") }
    var filtro by rememberSaveable { mutableStateOf(Filtro.TODOS) }
    val foco = LocalFocusManager.current
    val probados = e.alimentos.filter { !it.porProbar }
        .sortedWith(compareByDescending<Alimento> { it.ultima?.fecha }.thenBy { it.nombre })
    val porProbar = e.alimentos.filter { it.porProbar }.sortedBy { it.nombre }
    fun pasa(a: Alimento, f: Filtro) = when (f) {
        Filtro.TODOS -> true
        Filtro.GUSTA -> a.ultima?.cara == Cara.ALEGRE
        Filtro.NO_GUSTA -> a.ultima?.cara == Cara.ENFADADA
        Filtro.VIGILAR -> a.vigilar || a.alergeno
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "anadir") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                CampoTexto(texto, { texto = it.take(60) }, "¿Qué ha probado?")
                Spacer(Modifier.height(10.dp))
                Text("¿QUÉ CARA HA PUESTO?", style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
                Spacer(Modifier.height(6.dp))
                BotonesCara { c -> if (vm.probar(texto, c)) { texto = ""; foco.clearFocus() } }
                if (texto.isNotBlank() && e.alimentos.none { com.juangarciaoro.elpalomar.data.modelo.Normalizacion.clave(it.nombre) == com.juangarciaoro.elpalomar.data.modelo.Normalizacion.clave(texto) }) {
                    Text(
                        "AÚN NO LO HA PROBADO: GUARDAR EN «POR PROBAR»", style = PalomarType.Etiqueta, color = PalomarColors.Cobalto,
                        modifier = Modifier.clickable(role = Role.Button) { if (vm.anadirPorProbar(texto)) { texto = ""; foco.clearFocus() } }.padding(vertical = 12.dp),
                    )
                }
            }
            Separador()
        }
        if (probados.isNotEmpty()) {
            item(key = "filtros") {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Filtro.entries.forEach { f ->
                        Opcion("${f.texto} · ${probados.count { pasa(it, f) }}", seleccionada = f == filtro, onClick = { filtro = f })
                    }
                }
            }
        }
        val lista = probados.filter { pasa(it, filtro) }
        items(lista, key = { it.id }) { a -> FilaAlimento(a) { onAlimento(a.id) } }
        if (probados.isEmpty()) {
            item(key = "vacio") {
                Text("Apunta aquí cada alimento que pruebe y la cara que ponga.", style = PalomarType.Cuerpo, color = PalomarColors.Secundario, modifier = Modifier.padding(16.dp))
            }
        }
        if (porProbar.isNotEmpty()) {
            item(key = "porprobar") {
                TituloSeccion("Por probar", Modifier.padding(horizontal = 16.dp))
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    porProbar.forEach { a ->
                        Text(
                            a.nombre, style = PalomarType.Cuerpo.copy(fontSize = 15.sp), color = PalomarColors.Tinta,
                            modifier = Modifier.background(PalomarColors.Linea).clickable(role = Role.Button) { onAlimento(a.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaAlimento(a: Alimento, onClick: () -> Unit) {
    val ultima = a.ultima ?: return
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconoCara(ultima.cara, Modifier.semantics { contentDescription = ultima.cara.texto }, tam = 30.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(a.nombre, style = PalomarType.Cuerpo, color = PalomarColors.Tinta)
            val veces = if (a.pruebas.size == 1) "1 vez" else "${a.pruebas.size} veces"
            Text("$veces · última ${diaCorto(ultima.fecha)}", style = PalomarType.Nota, color = PalomarColors.Secundario)
        }
        if (a.vigilar) Marca("Vigilar", PalomarColors.Almagra, PalomarColors.Cal)
        if (a.alergeno) {
            Spacer(Modifier.width(6.dp))
            Marca("Alérgeno", PalomarColors.Albero, PalomarColors.SobreAlbero)
        }
    }
    Separador()
}

@Composable
private fun Marca(texto: String, fondo: Color, color: Color) {
    Text(texto.uppercase(), style = PalomarType.Etiqueta.copy(fontSize = 12.sp), color = color, modifier = Modifier.background(fondo).padding(horizontal = 6.dp, vertical = 3.dp))
}

/** Ficha de un alimento: su historial y «¿lo ha probado hoy?». */
@Composable
fun AlimentoScreen(hogarId: String, alimentoId: String, quien: String, onVolver: () -> Unit) {
    val vm: BebeViewModel = viewModel(key = "bebe-$hogarId", factory = BebeViewModel.factory(hogarId, quien))
    val e by vm.estado.collectAsStateWithLifecycle()
    val a = e.alimentos.firstOrNull { it.id == alimentoId }
    var reaccion by remember { mutableStateOf(false) }
    var nota by remember { mutableStateOf("") }
    var confirmarBorrar by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal).windowInsetsPadding(WindowInsets.navigationBars).imePadding()) {
        Cabecera(
            titulo = a?.nombre ?: "Alimento",
            subtitulo = when {
                a == null -> ""
                a.porProbar -> "Por probar"
                else -> (if (a.alergeno) "Alérgeno · " else "") + "lo probó por primera vez el ${a.pruebas.minOf { it.fecha }.format(DIA_LARGO)}"
            },
            navegacion = {
                Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onVolver).semantics { contentDescription = "Volver" }, contentAlignment = Alignment.Center) {
                    Iconos.Volver(PalomarColors.SobreMarca)
                }
            },
        )
        if (a == null) {
            Text(if (e.cargando) "" else "Este alimento ya no existe.", style = PalomarType.Cuerpo, color = PalomarColors.Secundario, modifier = Modifier.padding(16.dp))
            return@Column
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            a.historial.filter { it.reaccion }.take(1).forEach { p ->
                item(key = "aviso") {
                    Column(Modifier.padding(16.dp).fillMaxWidth().border(2.dp, PalomarColors.Almagra).padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text("POSIBLE REACCIÓN · ${p.fecha.format(DIA_LARGO).uppercase()}", style = PalomarType.Etiqueta.copy(fontSize = 14.sp), color = PalomarColors.Almagra)
                        Text(p.nota ?: "Le sentó mal.", style = PalomarType.Cuerpo.copy(fontSize = 15.sp), color = PalomarColors.Tinta, modifier = Modifier.padding(top = 4.dp))
                        Text("Para comentarlo con el pediatra.", style = PalomarType.Nota, color = PalomarColors.Secundario, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            item(key = "alergeno") {
                Row(
                    Modifier.fillMaxWidth().toggleable(value = a.alergeno, role = Role.Checkbox) { vm.cambiarAlergeno(a, it) }.padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = a.alergeno, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = PalomarColors.Cobalto), modifier = Modifier.padding(8.dp))
                    Column {
                        Text("Es un alérgeno", style = PalomarType.Cuerpo, color = PalomarColors.Tinta)
                        Text("Huevo, leche, pescado, gluten… se introducen de uno en uno.", style = PalomarType.Nota, color = PalomarColors.Secundario)
                    }
                }
                Separador()
            }
            if (!a.porProbar) {
                item(key = "titulo") {
                    TituloSeccion(if (a.pruebas.size == 1) "Lo ha probado 1 vez" else "Lo ha probado ${a.pruebas.size} veces", Modifier.padding(horizontal = 16.dp))
                }
                items(a.historial, key = { it.id }) { p -> FilaPrueba(p, onBorrar = { vm.borrarPrueba(a, p) }) }
            }
            item(key = "otra") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                    Text(if (a.porProbar) "¿LO HA PROBADO HOY?" else "¿LO HA VUELTO A PROBAR HOY?", style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
                    Spacer(Modifier.height(6.dp))
                    // Primero la casilla y la nota: la cara es la que guarda.
                    Row(
                        Modifier.fillMaxWidth().toggleable(value = reaccion, role = Role.Checkbox) { reaccion = it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = reaccion, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = PalomarColors.Almagra), modifier = Modifier.padding(end = 12.dp, top = 12.dp, bottom = 12.dp))
                        Text("Le ha sentado mal (rojeces, vómito…)", style = PalomarType.Cuerpo.copy(fontSize = 15.sp), color = PalomarColors.Tinta)
                    }
                    if (reaccion) CampoTexto(nota, { nota = it.take(200) }, "¿Qué ha pasado? (opcional)")
                    Spacer(Modifier.height(10.dp))
                    BotonesCara { c ->
                        vm.probarOtraVez(a, c, reaccion, nota.takeIf { reaccion })
                        reaccion = false
                        nota = ""
                    }
                }
            }
            item(key = "borrar") {
                BotonSecundario("Borrar «${a.nombre}»", onClick = { confirmarBorrar = true }, color = PalomarColors.Almagra, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
        AvisoDeshacer(vm.deshacer)
    }
    if (confirmarBorrar && a != null) {
        DialogoConfirmar(
            "Borrar alimento", "Se borrará «${a.nombre}» con todas las veces que lo ha probado.", "Borrar",
            onConfirmar = { vm.borrarAlimento(a); onVolver() }, onCancelar = { confirmarBorrar = false },
        )
    }
}

@Composable
private fun FilaPrueba(p: Prueba, onBorrar: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconoCara(p.cara, Modifier.semantics { contentDescription = p.cara.texto }, tam = 30.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(diaCorto(p.fecha).replaceFirstChar { it.uppercase() }, style = PalomarType.Cuerpo.copy(fontSize = 16.sp), color = PalomarColors.Tinta)
            Text(p.cara.texto + (p.nota?.let { " · $it" } ?: ""), style = PalomarType.Nota, color = PalomarColors.Secundario)
        }
        if (p.reaccion) Marca("Reacción", PalomarColors.Almagra, PalomarColors.Cal)
        Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBorrar).semantics { contentDescription = "Borrar esta prueba" }, contentAlignment = Alignment.Center) {
            IconoPapelera(PalomarColors.Secundario)
        }
    }
    Separador()
}
