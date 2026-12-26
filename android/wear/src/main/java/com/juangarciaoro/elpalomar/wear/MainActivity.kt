package com.juangarciaoro.elpalomar.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.juangarciaoro.elpalomar.reloj.BebeReloj
import com.juangarciaoro.elpalomar.reloj.TextosReloj
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * App del reloj (docs/PLAN-v2.2.md, punto 21): inicio, Compra y Bebé. Los tiles la abren con el extra
 * PANTALLA («compra» o «bebe»). Todo lo pide al móvil (Movil.kt) a través de RelojViewModel.
 */

/** Colores de la casa para pantalla oscura (la de noche de la app, con el albero de día, que en negro luce). */
object ColoresReloj {
    val Fondo = Color.Black
    val Superficie = Color(0xFF1E2850)
    val Texto = Color(0xFFEADFC4)
    val Secundario = Color(0xFF9A9DB3)
    val Apagado = Color(0xFF6E7393)
    val Cobalto = Color(0xFF8197DE)
    val Albero = Color(0xFFF2B630)
    val Tinta = Color(0xFF14204A)
    val Almagra = Color(0xFFC9634F)
}

private val Barlow = FontFamily(Font(R.font.barlow_condensed_bold, FontWeight.Bold), Font(R.font.barlow_condensed_extrabold, FontWeight.ExtraBold))
private val Archivo = FontFamily(Font(R.font.archivo_medium, FontWeight.Medium))
private val Etiqueta = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.6.sp)
private val Grande = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 30.sp)
private val Cuerpo = TextStyle(fontFamily = Archivo, fontWeight = FontWeight.Medium, fontSize = 15.sp)
private val Boton = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, letterSpacing = 0.5.sp)

private val HORA = DateTimeFormatter.ofPattern("H:mm")
private fun hora(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(HORA)

class MainActivity : ComponentActivity() {
    /** Pantalla pedida por un tile; se atiende y se olvida. */
    private var pedida by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pedida = intent?.getStringExtra(PANTALLA)
        setContent { App(pedida) { pedida = null } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pedida = intent.getStringExtra(PANTALLA)
    }

    companion object {
        const val PANTALLA = "pantalla"
    }
}

@Composable
private fun App(pedida: String?, onAtendida: () -> Unit) {
    val vm: RelojViewModel = viewModel()
    val p by vm.pantalla.collectAsStateWithLifecycle()
    val nav = rememberSwipeDismissableNavController()
    // Datos frescos del móvil cada vez que se abre o se vuelve a la app (también desde un tile).
    LifecycleResumeEffect(Unit) {
        vm.refrescar()
        onPauseOrDispose { }
    }
    LaunchedEffect(pedida) {
        if (pedida != null) {
            nav.popBackStack("inicio", inclusive = false)
            nav.navigate(pedida)
            onAtendida()
        }
    }
    LaunchedEffect(p.aviso) {
        if (p.aviso != null) {
            delay(2_500)
            vm.avisoVisto()
        }
    }
    MaterialTheme(
        colorScheme = ColorScheme(
            primary = ColoresReloj.Albero, onPrimary = ColoresReloj.Tinta,
            background = ColoresReloj.Fondo, onBackground = ColoresReloj.Texto,
            surfaceContainer = ColoresReloj.Superficie, onSurface = ColoresReloj.Texto, onSurfaceVariant = ColoresReloj.Secundario,
            error = ColoresReloj.Almagra,
        ),
    ) {
        AppScaffold {
            Box(Modifier.fillMaxSize()) {
                SwipeDismissableNavHost(navController = nav, startDestination = "inicio") {
                    composable("inicio") { Inicio(p, onCompra = { nav.navigate("compra") }, onBebe = { nav.navigate("bebe") }, onReintentar = vm::refrescar) }
                    composable("compra") { Compra(p, onMarcar = vm::marcar, onReintentar = vm::refrescar) }
                    composable("bebe") { Bebe(p, onComer = vm::comer, onSueno = vm::sueno, onReintentar = vm::refrescar) }
                }
                p.aviso?.let { Aviso(it) }
            }
        }
    }
}

/** Lista con desplazamiento con la corona y el texto de la hora arriba. */
@Composable
private fun Lista(contenido: ScalingLazyListScope.() -> Unit) {
    val estado = rememberScalingLazyListState()
    ScreenScaffold(scrollState = estado) { relleno ->
        ScalingLazyColumn(
            state = estado,
            contentPadding = relleno,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = contenido,
        )
    }
}

/** Cabecera de pantalla en Barlow, mayúsculas. */
private fun ScalingLazyListScope.cabecera(texto: String, color: Color = ColoresReloj.Cobalto) {
    item { ListHeader { Text(texto.uppercase(), style = Etiqueta.copy(fontSize = 16.sp), color = color, textAlign = TextAlign.Center) } }
}

/**
 * Si el móvil no contesta. Sin datos guardados: qué pasa y «Reintentar». Con datos: una línea
 * («Sin móvil · datos de las 16:11») arriba y «Reintentar» al final (reintentar()).
 */
private fun ScalingLazyListScope.estadoConexion(p: PantallaReloj, onReintentar: () -> Unit) {
    if (p.cargando && p.estado == null) item { CircularProgressIndicator(Modifier.padding(12.dp)) }
    val problema = p.problema ?: return
    val hora = p.estado?.hora?.takeIf { it > 0 }
    if (hora != null) {
        item { Text("Sin móvil · datos de las ${hora(hora)}", style = Cuerpo.copy(fontSize = 12.sp), color = ColoresReloj.Almagra, textAlign = TextAlign.Center) }
        return
    }
    item { Text(problema.texto, style = Cuerpo, color = ColoresReloj.Almagra, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
    item { BotonAncho("Reintentar", ColoresReloj.Superficie, ColoresReloj.Texto, onReintentar) }
}

/** «Reintentar» al final de la lista, si el móvil no contestó pero hay datos guardados. */
private fun ScalingLazyListScope.reintentar(p: PantallaReloj, onReintentar: () -> Unit) {
    if (p.problema != null && p.estado != null) item { BotonAncho("Reintentar", ColoresReloj.Superficie, ColoresReloj.Texto, onReintentar) }
}

@Composable
private fun BotonAncho(texto: String, fondo: Color, color: Color, onClick: () -> Unit) {
    val vibrar = LocalHapticFeedback.current
    Button(
        onClick = { vibrar.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
        modifier = Modifier.fillMaxWidth().height(56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = fondo, contentColor = color),
    ) {
        Text(texto.uppercase(), style = Boton, color = color, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

// ─── Inicio ───

@Composable
private fun Inicio(p: PantallaReloj, onCompra: () -> Unit, onBebe: () -> Unit, onReintentar: () -> Unit) = Lista {
    cabecera(p.estado?.hogar?.ifBlank { null } ?: "El Palomar")
    estadoConexion(p, onReintentar)
    val e = p.estado
    if (e != null) {
        item {
            Entrada("Compra", if (e.pendientes == 0) "No falta nada" else "${e.pendientes} por coger", onCompra)
        }
        e.bebe?.let { b ->
            item { Entrada(b.nombre, b.ultimaToma?.let { "Última toma ${hora(it)}" } ?: "Sin tomas", onBebe) }
        }
    }
    reintentar(p, onReintentar)
}

@Composable
private fun Entrada(titulo: String, detalle: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = ColoresReloj.Superficie, contentColor = ColoresReloj.Texto),
        label = { Text(titulo.uppercase(), style = Boton) },
        secondaryLabel = { Text(detalle, style = Cuerpo.copy(fontSize = 13.sp), color = ColoresReloj.Secundario) },
    )
}

// ─── Compra ───

@Composable
private fun Compra(p: PantallaReloj, onMarcar: (String, Boolean) -> Unit, onReintentar: () -> Unit) = Lista {
    val e = p.estado
    cabecera(if (e == null) "Compra" else "Compra · ${e.pendientes}")
    estadoConexion(p, onReintentar)
    if (e != null && e.compra.isEmpty()) {
        item { Text("No falta nada", style = Cuerpo, color = ColoresReloj.Secundario) }
    }
    e?.compra?.forEach { s ->
        item { Text(s.nombre.uppercase(), style = Etiqueta, color = ColoresReloj.Cobalto, modifier = Modifier.padding(top = 6.dp)) }
        items(s.productos, key = { it.id }) { pr ->
            val texto = pr.nombre + if (pr.unidades > 1) " ×${pr.unidades}" else ""
            Button(
                onClick = { onMarcar(pr.id, !pr.cogido) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (pr.cogido) ColoresReloj.Fondo else ColoresReloj.Superficie,
                    contentColor = if (pr.cogido) ColoresReloj.Apagado else ColoresReloj.Texto,
                ),
            ) {
                Text(
                    texto,
                    style = Cuerpo.copy(fontSize = 17.sp, textDecoration = if (pr.cogido) TextDecoration.LineThrough else null),
                    color = if (pr.cogido) ColoresReloj.Apagado else ColoresReloj.Texto,
                )
            }
        }
    }
    reintentar(p, onReintentar)
}

// ─── Bebé ───

@Composable
private fun Bebe(p: PantallaReloj, onComer: () -> Unit, onSueno: (Boolean) -> Unit, onReintentar: () -> Unit) {
    // Reloj de 30 s para el «hace X».
    val ahora by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    val b: BebeReloj? = p.estado?.bebe
    Lista {
        cabecera(b?.nombre ?: "Bebé")
        estadoConexion(p, onReintentar)
        if (b == null) {
            if (p.estado != null) item { Text("La sección Bebé está apagada en este hogar", style = Cuerpo, color = ColoresReloj.Secundario, textAlign = TextAlign.Center) }
            return@Lista
        }
        item {
            Dato("Última toma", b.ultimaToma?.let { TextosReloj.hace(it, ahora) } ?: "Sin tomas", b.ultimaToma?.let { "a las ${hora(it)}" })
        }
        item { BotonAncho("A comer", ColoresReloj.Albero, ColoresReloj.Tinta, onComer) }
        val dormido = b.dormidoDesde != null
        item {
            val desde = b.dormidoDesde ?: b.despiertoDesde
            Dato(
                if (dormido) "Duerme" else "Despierto",
                desde?.let { TextosReloj.duracion((ahora - it) / 60_000) } ?: "—",
                desde?.let { "desde las ${hora(it)}" },
            )
        }
        item {
            if (dormido) BotonAncho("Se ha despertado", ColoresReloj.Albero, ColoresReloj.Tinta) { onSueno(true) }
            else BotonAncho("Se ha dormido", ColoresReloj.Cobalto, ColoresReloj.Tinta) { onSueno(false) }
        }
        reintentar(p, onReintentar)
    }
}

@Composable
private fun Dato(etiqueta: String, grande: String, detalle: String?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(etiqueta.uppercase(), style = Etiqueta, color = ColoresReloj.Secundario)
        Text(grande.uppercase(), style = Grande, color = ColoresReloj.Texto, textAlign = TextAlign.Center)
        detalle?.let { Text(it, style = Cuerpo.copy(fontSize = 13.sp), color = ColoresReloj.Secundario) }
    }
}

@Composable
private fun Aviso(texto: String) {
    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.BottomCenter) {
        Text(
            texto,
            style = Cuerpo.copy(fontSize = 14.sp),
            color = ColoresReloj.Tinta,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(bottom = 18.dp)
                .then(Modifier.fillMaxWidth())
                .background(ColoresReloj.Albero)
                .padding(8.dp),
        )
    }
}
