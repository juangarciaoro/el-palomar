package com.juangarciaoro.elpalomar.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.modelo.ConfigBebe
import com.juangarciaoro.elpalomar.data.modelo.EstadisticasSueno
import com.juangarciaoro.elpalomar.data.modelo.EstadisticasTomas
import com.juangarciaoro.elpalomar.data.modelo.Sueno
import com.juangarciaoro.elpalomar.data.modelo.Toma
import com.juangarciaoro.elpalomar.data.modelo.formatoDuracion
import com.juangarciaoro.elpalomar.data.firestore.leer
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * Widgets de la sección Bebé (docs/PLAN-v2.2.md §12): tomas, sueño y los dos juntos.
 * Un toque apunta la toma o el cambio de sueño SIN abrir la app (la escritura va a la caché y se sube luego).
 * Durante 2 minutos el widget enseña lo apuntado con «DESHACER»; un segundo toque en menos de 1 minuto se ignora.
 * Muestran horas y no contadores («hace X min»): Android solo repinta los widgets de vez en cuando.
 */

private val HORA = DateTimeFormatter.ofPattern("HH:mm")
private const val VENTANA_DESHACER_MS = 2 * 60_000L
private const val ANTIRREBOTE_MS = 60_000L

private fun hora(i: Instant) = i.atZone(ZoneId.systemDefault()).format(HORA)

/** Lo último apuntado desde un widget (para «DESHACER»). Se guarda en SharedPreferences. */
internal data class AccionWidget(val tipo: String, val id: String, val hora: Long, val cuando: Long, val inicioSueno: Long = 0) {
    val vigente: Boolean get() = System.currentTimeMillis() - cuando < VENTANA_DESHACER_MS

    companion object {
        const val TOMA = "toma"
        const val DORMIR = "dormir"
        const val DESPERTAR = "despertar"
        private const val PREFS = "widget-bebe"

        fun leer(context: Context): AccionWidget? {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val tipo = p.getString("tipo", null) ?: return null
            return AccionWidget(tipo, p.getString("id", "").orEmpty(), p.getLong("hora", 0), p.getLong("cuando", 0), p.getLong("inicio", 0))
        }

        fun guardar(context: Context, a: AccionWidget?) {
            val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            if (a == null) e.clear() else e.putString("tipo", a.tipo).putString("id", a.id).putLong("hora", a.hora).putLong("cuando", a.cuando).putLong("inicio", a.inicioSueno)
            e.apply()
        }
    }
}

/** Lo que pintan los widgets del bebé. */
internal sealed interface DatosBebe {
    data object SinHogar : DatosBebe
    data object Apagada : DatosBebe
    data class Ok(
        val ultimaToma: Toma?,
        val tomasHoy: Int,
        val enCurso: Sueno?,
        val despiertoDesde: Instant?,
        /** Minutos dormido hoy sin contar el sueño en curso (no se puede repintar cada minuto). */
        val dormidoHoyCerrado: Long,
        val accion: AccionWidget?,
    ) : DatosBebe
}

internal fun datosBebe(context: Context): Flow<DatosBebe> = flow {
    val container = (context.applicationContext as PalomarApp).container
    val hogarId = container.hogarActivo() ?: return@flow emit(DatosBebe.SinHogar)
    val hogar = container.hogarDoc(hogarId).leer()
    val config = ConfigBebe.desdeMapa(hogar?.get("bebe") as? Map<*, *>)
    if (!config.activo) return@flow emit(DatosBebe.Apagada)
    val repo = container.datosDe(hogarId).bebe
    val zona = ZoneId.systemDefault()
    val desde = LocalDate.now().minusDays(1).atStartOfDay(zona).toInstant()
    emitAll(
        combine(repo.observarTomas(desde), repo.observarSuenos(desde)) { tomas, suenos ->
            val hoy = LocalDate.now()
            val sinCurso = suenos.filter { it.fin != null }
            DatosBebe.Ok(
                ultimaToma = tomas.maxByOrNull { it.hora },
                tomasHoy = EstadisticasTomas.dia(hoy, tomas, zona).numero,
                enCurso = EstadisticasSueno.enCurso(suenos),
                despiertoDesde = sinCurso.mapNotNull { it.fin }.maxOrNull(),
                dormidoHoyCerrado = EstadisticasSueno.dia(hoy, sinCurso, Instant.now(), zona).total,
                accion = AccionWidget.leer(context)?.takeIf { it.vigente },
            )
        },
    )
}.catch { emit(DatosBebe.SinHogar) }

// ─── Los tres widgets ───

/** Clase base: escucha los datos mientras el widget está activo y pinta `Contenido`. */
abstract class WidgetBebeBase : GlanceAppWidget() {
    /** Tamaño real del widget, para encogerlo en launchers donde dos filas son bajas. */
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val flujo = datosBebe(context)
        val inicial = flujo.first()
        provideContent {
            val d by flujo.collectAsState(inicial)
            when (d) {
                DatosBebe.SinHogar -> AbreLaApp(context)
                DatosBebe.Apagada -> Apagada(context)
                is DatosBebe.Ok -> Contenido(context, d as DatosBebe.Ok)
            }
        }
    }

    @Composable
    internal abstract fun Contenido(context: Context, d: DatosBebe.Ok)
}

class WidgetTomas : WidgetBebeBase() {
    @Composable
    override fun Contenido(context: Context, d: DatosBebe.Ok) {
        val accion = d.accion?.takeIf { it.tipo == AccionWidget.TOMA }
        Marco(context, "Bebé", Destino.BEBE_TOMAS) {
            if (accion != null) {
                Dato("Apuntada", hora(Instant.ofEpochMilli(accion.hora)), "${d.tomasHoy} tomas hoy")
                BotonDeshacer()
            } else {
                Dato("Última toma", d.ultimaToma?.let { hora(it.hora) } ?: "—", if (d.tomasHoy == 1) "1 toma hoy" else "${d.tomasHoy} tomas hoy")
                BotonWidget("A comer", PalomarColors.Albero, PalomarColors.Tinta, actionRunCallback<RegistrarToma>())
            }
        }
    }
}

class WidgetSueno : WidgetBebeBase() {
    @Composable
    override fun Contenido(context: Context, d: DatosBebe.Ok) {
        val accion = d.accion?.takeIf { it.tipo == AccionWidget.DORMIR || it.tipo == AccionWidget.DESPERTAR }
        Marco(context, "Sueño", Destino.BEBE_SUENO) {
            BloqueSueno(d, accion)
        }
    }
}

class WidgetBebeCombinado : WidgetBebeBase() {
    @Composable
    override fun Contenido(context: Context, d: DatosBebe.Ok) {
        val accionToma = d.accion?.takeIf { it.tipo == AccionWidget.TOMA }
        val accionSueno = d.accion?.takeIf { it.tipo == AccionWidget.DORMIR || it.tipo == AccionWidget.DESPERTAR }
        Marco(context, "Bebé", Destino.BEBE_TOMAS) {
            Row(GlanceModifier.fillMaxSize()) {
                Column(GlanceModifier.defaultWeight().fillMaxHeight().padding(end = 6.dp)) {
                    if (accionToma != null) {
                        Dato("Apuntada", hora(Instant.ofEpochMilli(accionToma.hora)), "${d.tomasHoy} tomas hoy")
                        BotonDeshacer()
                    } else {
                        Dato("Última toma", d.ultimaToma?.let { hora(it.hora) } ?: "—", "${d.tomasHoy} hoy")
                        BotonWidget("A comer", PalomarColors.Albero, PalomarColors.Tinta, actionRunCallback<RegistrarToma>())
                    }
                }
                Box(GlanceModifier.width(1.dp).fillMaxHeight().background(PalomarColors.Linea)) {}
                Column(GlanceModifier.defaultWeight().fillMaxHeight().padding(start = 6.dp)) {
                    BloqueSueno(d, accionSueno, corto = true)
                }
            }
        }
    }
}

// ─── Piezas ───

@Composable
private fun ColumnScope.BloqueSueno(d: DatosBebe.Ok, accion: AccionWidget?, corto: Boolean = false) {
    val dormido = if (corto) "${formatoDuracion(d.dormidoHoyCerrado)} hoy" else "Hoy ${formatoDuracion(d.dormidoHoyCerrado)} dormido"
    when {
        accion != null -> {
            Dato(if (accion.tipo == AccionWidget.DORMIR) "Se durmió" else "Se despertó", hora(Instant.ofEpochMilli(accion.hora)), dormido)
            BotonDeshacer()
        }
        d.enCurso != null -> {
            Dato("Duerme desde", hora(d.enCurso.inicio), dormido)
            BotonWidget("Se ha despertado", PalomarColors.Albero, PalomarColors.Tinta, actionRunCallback<AlternarSueno>())
        }
        else -> {
            Dato("Despierto desde", d.despiertoDesde?.let(::hora) ?: "—", dormido)
            BotonWidget("Se ha dormido", PalomarColors.Tinta, PalomarColors.Cal, actionRunCallback<AlternarSueno>())
        }
    }
}

/** El widget es bajo (en muchos móviles dos filas dan unos 140 dp): letra y botón más pequeños. */
@Composable
private fun bajo(): Boolean = LocalSize.current.height < 170.dp

/** Fondo blanco con la franja cobalto de título (como la Cabecera de la app). Tocar el título abre la app. */
@Composable
private fun Marco(context: Context, titulo: String, destino: String, contenido: @Composable ColumnScope.() -> Unit) {
    Column(GlanceModifier.fillMaxSize().background(PalomarColors.Cal)) {
        Box(GlanceModifier.fillMaxWidth().clickable(abrirApp(context, destino))) {
            CabeceraWidget { Text(titulo.uppercase(), style = estiloTitulo(), maxLines = 1) }
        }
        Column(GlanceModifier.fillMaxSize().padding(horizontal = 10.dp, vertical = if (bajo()) 4.dp else 8.dp)) { contenido() }
    }
}

/** Ocupa el sitio que deja el botón: si falta altura, se recorta el texto, nunca el botón. */
@Composable
private fun ColumnScope.Dato(etiqueta: String, grande: String, nota: String) {
    Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
        Text(etiqueta.uppercase(), style = estiloEtiqueta(), maxLines = 1)
        Text(grande, style = estiloTitulo(PalomarColors.Tinta, tam = if (bajo()) 22 else 28), maxLines = 1)
        Text(nota, style = estiloTexto(PalomarColors.Secundario, tam = 12), maxLines = 1)
    }
}

@Composable
private fun ColumnScope.BotonWidget(texto: String, fondo: Color, color: Color, accion: androidx.glance.action.Action) {
    // Textos largos («SE HA DESPERTADO») en medio widget estrecho: letra más pequeña para que quepan.
    val ancho = LocalSize.current.width
    val tam = when {
        texto.length > 12 && ancho < 300.dp -> 13
        bajo() -> 15
        else -> 17
    }
    Box(
        GlanceModifier.fillMaxWidth().height(if (bajo()) 36.dp else 44.dp).background(fondo).clickable(accion),
        contentAlignment = Alignment.Center,
    ) { Text(texto.uppercase(), style = estiloTitulo(color, tam = tam), maxLines = 1) }
}

@Composable
private fun ColumnScope.BotonDeshacer() {
    Box(GlanceModifier.fillMaxWidth().height(if (bajo()) 36.dp else 44.dp).background(PalomarColors.Tinta).padding(2.dp).clickable(actionRunCallback<DeshacerWidget>())) {
        Box(GlanceModifier.fillMaxSize().background(PalomarColors.Cal), contentAlignment = Alignment.Center) {
            Text("DESHACER", style = estiloTitulo(PalomarColors.Tinta, tam = if (bajo()) 15 else 17))
        }
    }
}

@Composable
private fun Apagada(context: Context) {
    Box(
        GlanceModifier.fillMaxSize().background(PalomarColors.Cal).padding(12.dp).clickable(abrirApp(context, Destino.BEBE_TOMAS)),
        contentAlignment = Alignment.Center,
    ) {
        Text("La sección Bebé está apagada. Toca para encenderla en Ajustes.", style = estiloTexto(PalomarColors.Secundario, tam = 13))
    }
}

// ─── Acciones ───

private fun reciente(context: Context, vararg tipos: String): Boolean {
    val a = AccionWidget.leer(context) ?: return false
    return a.tipo in tipos && System.currentTimeMillis() - a.cuando < ANTIRREBOTE_MS
}

/** «A comer» desde el widget. */
class RegistrarToma : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        if (reciente(context, AccionWidget.TOMA)) return // segundo toque sin querer
        val container = (context.applicationContext as PalomarApp).container
        val hogarId = container.hogarActivo() ?: return
        val ahora = Instant.now()
        val id = container.datosDe(hogarId).bebe.anadirToma(ahora, container.nombreUsuario())
        AccionWidget.guardar(context, AccionWidget(AccionWidget.TOMA, id, ahora.toEpochMilli(), System.currentTimeMillis()))
        trasAccion(context)
    }
}

/** «Se ha dormido» / «Se ha despertado» desde el widget. */
class AlternarSueno : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        if (reciente(context, AccionWidget.DORMIR, AccionWidget.DESPERTAR)) return
        val container = (context.applicationContext as PalomarApp).container
        val hogarId = container.hogarActivo() ?: return
        val repo = container.datosDe(hogarId).bebe
        val desde = LocalDate.now().minusDays(2).atStartOfDay(ZoneId.systemDefault()).toInstant()
        val enCurso = EstadisticasSueno.enCurso(repo.observarSuenos(desde).first())
        val ahora = Instant.now()
        val accion = if (enCurso != null) {
            repo.despertar(enCurso.id, ahora)
            AccionWidget(AccionWidget.DESPERTAR, enCurso.id, ahora.toEpochMilli(), System.currentTimeMillis(), enCurso.inicio.toEpochMilli())
        } else {
            val id = repo.dormir(ahora, container.nombreUsuario())
            AccionWidget(AccionWidget.DORMIR, id, ahora.toEpochMilli(), System.currentTimeMillis())
        }
        AccionWidget.guardar(context, accion)
        trasAccion(context)
    }
}

/** «DESHACER» en el widget: solo dentro de los 2 minutos. */
class DeshacerWidget : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val a = AccionWidget.leer(context)
        // «DESHACER» aparece justo donde estaba el botón: un doble toque sin querer no debe deshacer lo recién apuntado.
        if (a != null && System.currentTimeMillis() - a.cuando < DOBLE_TOQUE_MS) return
        if (a != null && a.vigente) {
            val container = (context.applicationContext as PalomarApp).container
            container.hogarActivo()?.let { hogarId ->
                val repo = container.datosDe(hogarId).bebe
                when (a.tipo) {
                    AccionWidget.TOMA -> repo.borrarToma(a.id)
                    AccionWidget.DORMIR -> repo.borrarSueno(a.id)
                    AccionWidget.DESPERTAR -> repo.cambiarSueno(a.id, Instant.ofEpochMilli(a.inicioSueno), null)
                }
            }
        }
        AccionWidget.guardar(context, null)
        actualizarWidgetsBebe(context)
    }
}

/** Toques en «DESHACER» antes de este tiempo se toman por un doble toque y se ignoran. */
private const val DOBLE_TOQUE_MS = 1_500L

/** Repinta y programa otro repintado al cerrarse la ventana de «DESHACER». */
private suspend fun trasAccion(context: Context) {
    actualizarWidgetsBebe(context)
    programarRepintado(context, VENTANA_DESHACER_MS + 2_000)
}

/** Repinta los widgets del bebé (también los llama la app tras cada cambio). */
suspend fun actualizarWidgetsBebe(context: Context) {
    runCatching { WidgetTomas().updateAll(context) }
    runCatching { WidgetSueno().updateAll(context) }
    runCatching { WidgetBebeCombinado().updateAll(context) }
}

/**
 * Pide a Android que repinte los widgets del bebé dentro de `ms` (alarma inexacta, sin permisos):
 * el widget no tiene un reloj propio para quitar el «DESHACER» pasado el plazo.
 */
private fun programarRepintado(context: Context, ms: Long) {
    val alarmas = context.getSystemService(AlarmManager::class.java) ?: return
    val gestor = AppWidgetManager.getInstance(context)
    listOf(ReceptorWidgetTomas::class.java, ReceptorWidgetSueno::class.java, ReceptorWidgetBebe::class.java).forEachIndexed { i, clase ->
        val ids = gestor.getAppWidgetIds(ComponentName(context, clase))
        if (ids.isEmpty()) return@forEachIndexed
        val intent = Intent(context, clase).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        val pendiente = PendingIntent.getBroadcast(context, 700 + i, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarmas.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + ms, pendiente)
    }
}

class ReceptorWidgetTomas : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetTomas()
}

class ReceptorWidgetSueno : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetSueno()
}

class ReceptorWidgetBebe : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetBebeCombinado()
}
