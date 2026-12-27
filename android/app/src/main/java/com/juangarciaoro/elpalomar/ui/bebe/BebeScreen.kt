package com.juangarciaoro.elpalomar.ui.bebe

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.data.modelo.ConfigBebe
import com.juangarciaoro.elpalomar.data.modelo.Sueno
import com.juangarciaoro.elpalomar.data.modelo.Toma
import com.juangarciaoro.elpalomar.data.modelo.formatoDuracion
import com.juangarciaoro.elpalomar.ui.components.AvisoDeshacer
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.Opcion
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.components.TituloSeccion
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Los tres apartados de la pestaña Bebé. */
enum class Apartado(val texto: String) { TOMAS("Tomas"), SUENO("Sueño"), ALIMENTOS("Alimentos") }

/** Subtítulo de la cabecera: «6 meses · sábado 19», o el del hogar si no hay fecha de nacimiento. */
fun subtituloBebe(cab: DatosCabecera, config: ConfigBebe): String =
    config.nacimiento?.let { ConfigBebe.edad(it, java.time.LocalDate.now()) }?.let { "$it · ${cab.fechaHoy}" } ?: cab.subtitulo

@Composable
fun BebeScreen(
    cab: DatosCabecera,
    hogarId: String,
    config: ConfigBebe,
    /** Apartado con el que se abre (desde un widget). */
    apartadoInicial: Apartado? = null,
    onApartadoAtendido: () -> Unit = {},
    onSemanaTomas: () -> Unit,
    onSemanaSueno: () -> Unit,
    onAlimento: (String) -> Unit,
    /** Día elegido en la tabla de «La semana» (al volver de ella), para enseñarlo. */
    diaPedido: LocalDate? = null,
    onDiaAtendido: () -> Unit = {},
) {
    val vm: BebeViewModel = viewModel(key = "bebe-$hogarId", factory = BebeViewModel.factory(hogarId, cab.nombreUsuario))
    val e by vm.estado.collectAsStateWithLifecycle()
    val tomaSinMl by vm.tomaSinMl.collectAsStateWithLifecycle()
    var apartado by rememberSaveable { mutableStateOf(Apartado.TOMAS) }
    LaunchedEffect(apartadoInicial) {
        if (apartadoInicial != null) {
            apartado = apartadoInicial
            onApartadoAtendido()
        }
    }

    // Día que se ve en cada apartado, en días hacia atrás desde hoy (0 = hoy, hasta DIAS_ATRAS).
    var atrasTomas by rememberSaveable { mutableIntStateOf(0) }
    var atrasSueno by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(diaPedido) {
        if (diaPedido != null) {
            val atras = ChronoUnit.DAYS.between(diaPedido, LocalDate.now()).toInt().coerceIn(0, BebeViewModel.DIAS_ATRAS)
            if (apartado == Apartado.SUENO) atrasSueno = atras else atrasTomas = atras
            onDiaAtendido()
        }
    }

    var cambiandoToma by remember { mutableStateOf<Toma?>(null) }
    var cambiandoSueno by remember { mutableStateOf<Sueno?>(null) }
    var mlDe by remember { mutableStateOf<Toma?>(null) }
    var informe by remember { mutableStateOf(false) }
    val estadoInforme by vm.informe.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal).imePadding()) {
        Cabecera(titulo = config.titulo, subtitulo = subtituloBebe(cab, config))
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Apartado.entries.forEach { a ->
                Opcion(a.texto, seleccionada = a == apartado, onClick = { apartado = a }, modifier = Modifier.weight(1f))
            }
        }

        Box(Modifier.weight(1f)) {
            when (apartado) {
                Apartado.TOMAS -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    tomas(e, atrasTomas, { atrasTomas = it }, config.ml, onSemana = onSemanaTomas, onInforme = { informe = true }, onBorrar = vm::borrarToma, onCambiarHora = { cambiandoToma = it }, onCambiarMl = { mlDe = it })
                }
                Apartado.SUENO -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    sueno(e, atrasSueno, { atrasSueno = it }, onSemana = onSemanaSueno, onInforme = { informe = true }, onBorrar = vm::borrarSueno, onCambiar = { cambiandoSueno = it })
                }
                Apartado.ALIMENTOS -> ApartadoAlimentos(e, vm, onAlimento)
            }
        }

        AvisoDeshacer(vm.deshacer)
        when (apartado) {
            Apartado.TOMAS -> {
                if (tomaSinMl != null) ElegirMl(onElegir = vm::ponerMl)
                BotonGrande("A comer", PalomarColors.Albero, PalomarColors.SobreAlbero) { vm.comer(config.ml) }
            }
            Apartado.SUENO -> {
                if (e.suenoEnCurso != null) BotonGrande("Se ha despertado", PalomarColors.Albero, PalomarColors.SobreAlbero, vm::alternarSueno)
                else BotonGrande("Se ha dormido", PalomarColors.Barra, PalomarColors.SobreMarca, vm::alternarSueno)
            }
            Apartado.ALIMENTOS -> Unit
        }
    }

    cambiandoToma?.let { t ->
        DialogoHora("Hora de la toma", t.hora, onGuardar = { vm.cambiarHoraToma(t, it) }, onCerrar = { cambiandoToma = null })
    }
    mlDe?.let { t ->
        DialogoMl(t.ml, onGuardar = { vm.cambiarMlToma(t, it) }, onCerrar = { mlDe = null })
    }
    cambiandoSueno?.let { s ->
        DialogoSueno(s, onGuardar = { ini, fin -> vm.cambiarSueno(s, ini, fin) }, onCerrar = { cambiandoSueno = null })
    }
    if (informe) {
        DialogoInforme(
            vm = vm,
            titulo = config.titulo,
            edad = config.nacimiento?.let { ConfigBebe.edad(it, LocalDate.now()) },
            nacimiento = config.nacimiento,
            estado = estadoInforme,
            onCerrar = { informe = false },
        )
    }
}

// ─── Tomas ───

private fun LazyListScope.tomas(
    e: EstadoBebe,
    atras: Int,
    onAtras: (Int) -> Unit,
    conMl: Boolean,
    onSemana: () -> Unit,
    onInforme: () -> Unit,
    onBorrar: (Toma) -> Unit,
    onCambiarHora: (Toma) -> Unit,
    onCambiarMl: (Toma) -> Unit,
) {
    val ultima = e.ultimaToma
    val fecha = e.hoy.minusDays(atras.toLong())
    val esHoy = atras == 0
    val dia = e.tomasDe(fecha)
    item(key = "estado") {
        Estado(
            etiqueta = "Última toma",
            grande = ultima?.let { hace(Duration.between(it.hora, e.ahora).toMinutes()) } ?: "Sin tomas",
            detalle = ultima?.let { "A las ${hora(it.hora)} · la apuntó ${it.quien.ifBlank { "alguien" }}" }
                ?: "Pulsa «A comer» al empezar una toma",
        )
    }
    item(key = "cifras") {
        SelectorDia(fecha, e.hoy, atras, onAtras)
        Cifras(
            listOf(
                dia.numero.toString() to (if (esHoy) "Tomas hoy" else "Tomas"),
                (dia.media?.let(::formatoDuracion) ?: "—") to "Media entre tomas",
                (if (conMl && dia.mlTotal > 0) "${dia.mlTotal} ml" else dia.masLarga?.let(::formatoDuracion) ?: "—") to
                    (if (conMl && dia.mlTotal > 0) "En total" else "La más larga"),
            ),
        )
        VerLaSemana(onSemana)
        FilaEnlace("Informe en PDF", onInforme)
    }
    item(key = "titulo") { TituloSeccion(nombreDia(fecha, e.hoy), Modifier.padding(horizontal = 16.dp)) }
    if (dia.tomas.isEmpty()) {
        item(key = "vacio") {
            Text(if (esHoy) "Aún no hay tomas hoy." else "No se apuntó ninguna toma.", style = PalomarType.Cuerpo, color = PalomarColors.Secundario, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
    val conIntervalo = dia.tomas.map { t -> t to intervaloDe(t, e.tomas) }.reversed()
    items(conIntervalo, key = { it.first.id }) { (t, intervalo) ->
        FilaHora(
            grande = hora(t.hora),
            titulo = t.quien.ifBlank { "Toma" } + (t.ml?.let { " · $it ml" } ?: ""),
            nota = intervalo?.let { "${formatoDuracion(it)} desde la anterior" } ?: "Primera toma apuntada",
            descripcionBorrar = "Borrar la toma de las ${hora(t.hora)}",
            onBorrar = { onBorrar(t) },
            onPulsar = if (conMl) ({ onCambiarMl(t) }) else null,
            onMantener = { onCambiarHora(t) },
        )
    }
    item(key = "nota") {
        Nota(if (conMl) "Toca una toma para cambiar los ml y mantenla pulsada para cambiar la hora." else "¿Se te olvidó apuntarla? Mantén pulsada una toma para cambiarle la hora.")
    }
}

/** Minutos desde la toma anterior (aunque sea de ayer), o null si es la primera o hace más de 12 h. */
private fun intervaloDe(t: Toma, todas: List<Toma>): Long? {
    val anterior = todas.filter { it.hora.isBefore(t.hora) }.maxByOrNull { it.hora } ?: return null
    return Duration.between(anterior.hora, t.hora).toMinutes().takeIf { it <= 12 * 60 }
}

// ─── Sueño ───

private fun LazyListScope.sueno(
    e: EstadoBebe,
    atras: Int,
    onAtras: (Int) -> Unit,
    onSemana: () -> Unit,
    onInforme: () -> Unit,
    onBorrar: (Sueno) -> Unit,
    onCambiar: (Sueno) -> Unit,
) {
    val enCurso = e.suenoEnCurso
    val fecha = e.hoy.minusDays(atras.toLong())
    val esHoy = atras == 0
    val dia = e.suenoDe(fecha)
    item(key = "estado") {
        val despertar = e.ultimoDespertar
        when {
            enCurso != null -> Estado("Duerme", hace(Duration.between(enCurso.inicio, e.ahora).toMinutes(), prefijo = false), "Dormido desde las ${hora(enCurso.inicio)}")
            despertar != null -> Estado("Despierto", hace(Duration.between(despertar, e.ahora).toMinutes(), prefijo = false), "Despierto desde las ${hora(despertar)}")
            else -> Estado("Sueño", "Sin apuntar", "Pulsa «Se ha dormido» cuando se duerma")
        }
    }
    item(key = "cifras") {
        SelectorDia(fecha, e.hoy, atras, onAtras)
        Cifras(
            listOf(
                formatoDuracion(dia.total) to (if (esHoy) "Dormido hoy" else "Dormido"),
                dia.siestas.toString() to "Siestas",
                (dia.noche?.minutos?.let(::formatoDuracion) ?: "—") to "Noche",
                (dia.noche?.despertares?.toString() ?: "—") to "Despertares",
            ),
        )
        FranjaDia(fecha, dia.suenos, e)
        VerLaSemana(onSemana)
        FilaEnlace("Informe en PDF", onInforme)
    }
    item(key = "titulo") { TituloSeccion(nombreDia(fecha, e.hoy), Modifier.padding(horizontal = 16.dp)) }
    if (dia.suenos.isEmpty()) {
        item(key = "vacio") {
            Text(if (esHoy) "Aún no hay sueños hoy." else "No se apuntó ningún sueño.", style = PalomarType.Cuerpo, color = PalomarColors.Secundario, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
    val inicioDia = fecha.atStartOfDay(e.zona).toInstant()
    val finDia = fecha.plusDays(1).atStartOfDay(e.zona).toInstant()
    items(dia.suenos.reversed(), key = { it.id }) { s ->
        val desdeAntes = s.inicio.isBefore(inicioDia)
        val sigueDespues = s.finO(e.ahora).isAfter(finDia)
        val minDia = Duration.between(maxOf(s.inicio, inicioDia), minOf(s.finO(e.ahora), finDia)).toMinutes()
        FilaHora(
            grande = (if (desdeAntes) "00:00" else hora(s.inicio)) + " – " + (if (sigueDespues) "24:00" else s.fin?.let(::hora) ?: "ahora"),
            titulo = null,
            nota = (if (s.id in dia.nocturnos) "Noche" else "Siesta") + when {
                desdeAntes -> " · empezó la víspera a las ${hora(s.inicio)} · ${formatoDuracion(s.duracion(e.ahora).toMinutes())} en total"
                sigueDespues -> " · siguió hasta las ${s.fin?.let(::hora) ?: "ahora"} · ${formatoDuracion(s.duracion(e.ahora).toMinutes())} en total"
                s.fin == null -> " en curso · lo apuntó ${s.quien.ifBlank { "alguien" }}"
                else -> ""
            },
            derecha = formatoDuracion(minDia),
            derechaColor = if (s.fin == null) PalomarColors.Cobalto else PalomarColors.Tinta,
            descripcionBorrar = "Borrar el sueño de las ${hora(s.inicio)}",
            onBorrar = { onBorrar(s) },
            onMantener = { onCambiar(s) },
        )
    }
    item(key = "nota") { Nota("Mantén pulsado un sueño para corregir cuándo empezó o acabó.") }
}

/** Fila «‹ JUEVES 17 ›» para ver los días anteriores (hasta DIAS_ATRAS). */
@Composable
private fun SelectorDia(fecha: LocalDate, hoy: LocalDate, atras: Int, onAtras: (Int) -> Unit) =
    SelectorPaso(nombreDia(fecha, hoy), atras, BebeViewModel.DIAS_ATRAS, "Día anterior", "Día siguiente", onAtras)

/** «‹ TEXTO ›»: `atras` va de 0 (ahora) a `maximo`; ‹ suma uno y › resta uno. */
@Composable
internal fun SelectorPaso(texto: String, atras: Int, maximo: Int, descAnterior: String, descSiguiente: String, onAtras: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Flecha("‹", descAnterior, atras < maximo) { onAtras(atras + 1) }
        Text(
            texto.uppercase(),
            style = PalomarType.Etiqueta.copy(fontSize = 17.sp),
            color = PalomarColors.Tinta,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Flecha("›", descSiguiente, atras > 0) { onAtras(atras - 1) }
    }
}

@Composable
private fun Flecha(simbolo: String, descripcion: String, activa: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clickable(enabled = activa, role = Role.Button, onClick = onClick).semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) {
        Text(simbolo, style = PalomarType.Numero.copy(fontSize = 30.sp), color = if (activa) PalomarColors.Cobalto else PalomarColors.Linea)
    }
}

/** Franja de 0 a 24 h con los ratos dormido del día (el que está en curso, en albero). */
@Composable
private fun FranjaDia(fecha: LocalDate, suenos: List<Sueno>, e: EstadoBebe) {
    val inicio = fecha.atStartOfDay(e.zona).toInstant()
    val dia = 24 * 60f
    fun pos(i: Instant) = (Duration.between(inicio, i).toMinutes().coerceIn(0, 24 * 60) / dia)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp).semantics { contentDescription = "Franja del día con los ratos dormido" }) {
        Box(Modifier.fillMaxWidth().height(22.dp).background(PalomarColors.Linea)) {
            suenos.forEach { s ->
                val a = pos(s.inicio)
                val b = pos(s.finO(e.ahora))
                if (b > a) {
                    Row(Modifier.fillMaxSize()) {
                        if (a > 0f) Spacer(Modifier.weight(a))
                        Box(Modifier.weight(b - a).fillMaxHeight().background(if (s.fin == null) PalomarColors.Albero else PalomarColors.Cobalto))
                        if (b < 1f) Spacer(Modifier.weight(1f - b))
                    }
                }
            }
            // Ahora (solo si se ve hoy)
            if (fecha == e.hoy) {
                val p = pos(e.ahora)
                Row(Modifier.fillMaxSize()) {
                    if (p > 0f) Spacer(Modifier.weight(p))
                    Box(Modifier.width(2.dp).fillMaxHeight().background(PalomarColors.Tinta))
                    if (p < 1f) Spacer(Modifier.weight(1f - p))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0 H", "6", "12", "18", "24").forEach { Text(it, style = PalomarType.Etiqueta.copy(fontSize = 12.sp), color = PalomarColors.Secundario) }
        }
    }
}

// ─── Piezas comunes ───

private fun hora(i: Instant): String = i.atZone(ZoneId.systemDefault()).format(BebeViewModel.HORA)

/** «Hace 2 h 40 min», «Ahora mismo»; sin prefijo: «1 h 30 min». */
private fun hace(min: Long, prefijo: Boolean = true): String {
    if (min < 1) return "Ahora mismo"
    val h = min / 60
    val m = min % 60
    val t = if (h == 0L) "$m min" else "$h h ${m.toString().padStart(2, '0')} min"
    return if (prefijo) "Hace $t" else t
}

/** Bloque grande de arriba: «ÚLTIMA TOMA / HACE 2 H 40 MIN / A las 14:00 · …». */
@Composable
private fun Estado(etiqueta: String, grande: String, detalle: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(etiqueta.uppercase(), style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
        Spacer(Modifier.height(4.dp))
        Text(grande.uppercase(), style = PalomarType.Numero.copy(fontSize = 44.sp, lineHeight = 44.sp), color = PalomarColors.Tinta)
        Spacer(Modifier.height(6.dp))
        Text(detalle, style = PalomarType.Cuerpo.copy(fontSize = 15.sp), color = PalomarColors.Secundario)
    }
}

/** Tres cifras en fila, separadas por líneas finas. */
@Composable
internal fun Cifras(cifras: List<Pair<String, String>>) {
    Column {
        Separador()
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            cifras.forEachIndexed { i, (numero, texto) ->
                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(PalomarColors.Linea))
                Column(Modifier.weight(1f).padding(start = if (i == 0) 16.dp else 12.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
                    Text(numero, style = PalomarType.Numero.copy(fontSize = 28.sp, lineHeight = 30.sp), color = PalomarColors.Cobalto, maxLines = 1)
                    Text(texto.uppercase(), style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
                }
            }
        }
        Separador()
    }
}

@Composable
private fun VerLaSemana(onClick: () -> Unit) = FilaEnlace("Ver la semana", onClick)

/** Fila con texto en cobalto y «›» que lleva a otra cosa («Ver la semana», «Informe en PDF»). */
@Composable
private fun FilaEnlace(texto: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).height(48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto.uppercase(), style = PalomarType.Etiqueta.copy(fontSize = 15.sp), color = PalomarColors.Cobalto, modifier = Modifier.weight(1f))
        Text("›", style = PalomarType.Numero, color = PalomarColors.Cobalto)
    }
    Separador()
}

/** Fila de la lista de hoy: hora grande, texto y papelera. Pulsación larga para corregir. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilaHora(
    grande: String,
    titulo: String?,
    nota: String,
    descripcionBorrar: String,
    onBorrar: () -> Unit,
    onMantener: () -> Unit,
    onPulsar: (() -> Unit)? = null,
    derecha: String? = null,
    derechaColor: Color = PalomarColors.Tinta,
) {
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(onClick = { onPulsar?.invoke() }, onLongClick = onMantener, onLongClickLabel = "Cambiar la hora")
            .padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (titulo != null) {
            Text(grande, style = PalomarType.Numero.copy(fontSize = 26.sp, lineHeight = 28.sp), color = PalomarColors.Tinta, modifier = Modifier.width(66.dp))
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            if (titulo != null) Text(titulo, style = PalomarType.Cuerpo.copy(fontSize = 16.sp), color = PalomarColors.Tinta)
            else Text(grande, style = PalomarType.Numero.copy(fontSize = 24.sp, lineHeight = 26.sp), color = PalomarColors.Tinta)
            Text(nota, style = PalomarType.Nota, color = PalomarColors.Secundario)
        }
        if (derecha != null) Text(derecha, style = PalomarType.Numero.copy(fontSize = 18.sp), color = derechaColor)
        Box(
            Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBorrar).semantics { contentDescription = descripcionBorrar },
            contentAlignment = Alignment.Center,
        ) { IconoPapelera(PalomarColors.Secundario) }
    }
    Separador()
}

@Composable
private fun Nota(texto: String) {
    Text(texto, style = PalomarType.Nota, color = PalomarColors.Secundario, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
}

/** Botón grande fijo abajo, en la zona del pulgar («A COMER», «SE HA DORMIDO»…). */
@Composable
private fun BotonGrande(texto: String, fondo: Color, color: Color, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(PalomarColors.Cal)) {
        Separador()
        Box(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().height(64.dp).background(fondo)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(texto.uppercase(), style = PalomarType.Boton.copy(fontSize = 28.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = color)
        }
    }
}

/** Tras «A comer», si el hogar apunta los ml: botones rápidos. */
@Composable
private fun ElegirMl(onElegir: (Int?) -> Unit) {
    var otra by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(PalomarColors.Linea).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text("¿CUÁNTO HA TOMADO?", style = PalomarType.Etiqueta, color = PalomarColors.Tinta)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(90, 120, 150, 180).forEach { ml ->
                Opcion("$ml", seleccionada = false, onClick = { onElegir(ml) }, modifier = Modifier.weight(1f))
            }
            Opcion("Otra", seleccionada = false, onClick = { otra = true }, modifier = Modifier.weight(1f))
            Opcion("No sé", seleccionada = false, onClick = { onElegir(null) }, modifier = Modifier.weight(1.2f))
        }
    }
    if (otra) DialogoMl(null, onGuardar = onElegir, onCerrar = { otra = false })
}
