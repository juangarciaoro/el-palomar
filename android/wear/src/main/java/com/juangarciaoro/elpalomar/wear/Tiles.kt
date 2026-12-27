package com.juangarciaoro.elpalomar.wear

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.juangarciaoro.elpalomar.reloj.EstadoReloj
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * Tiles del reloj (docs/PLAN-v2.2.md, punto 21), los que salen al deslizar desde la esfera.
 * - Bebé: última toma y sueño, con los botones «Comer» y «Dormir»/«Despertar» (apuntan sin abrir la app).
 * - Compra: cuántas cosas quedan y las primeras; al tocarlo se abre la Compra.
 * Los tiles se pintan siempre al momento con lo último guardado (Wear OS no espera al móvil) y se
 * ponen al día por detrás. Al pulsar un botón, Wear OS vuelve a pedir el tile con el id del botón
 * (lastClickableId): ahí se lanza la acción y se pinta ya hecha mientras contesta el móvil.
 */

private const val RECURSOS = "1"
/** Cada cuánto se repinta solo (además de al tocarlo o cuando cambia algo desde la app del reloj). */
private const val FRESCURA_MS = 15 * 60_000L
/** Datos más viejos que esto se piden de nuevo al móvil (por detrás) al pintar un tile. */
private const val VIEJO_MS = 60_000L
/** Cuánto se enseña «TOMA APUNTADA» o «NO SE HA APUNTADO» tras pulsar (y cuánto se espera al móvil). */
private const val AVISO_MS = 30_000L
private val HORA = DateTimeFormatter.ofPattern("H:mm")
private fun hora(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(HORA)
private fun Color.c() = argb(toArgb())

/** Base común: pinta el tile al momento y lo devuelve como ListenableFuture (lo que pide Wear OS). */
abstract class TilePalomar : TileService() {
    /** Lo que se enseña: un diseño o, si cambia solo con la hora, varios con su horario. */
    abstract fun linea(clic: String): TimelineBuilders.Timeline

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture {
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RECURSOS)
                .setFreshnessIntervalMillis(FRESCURA_MS)
                .setTileTimeline(linea(requestParams.currentState.lastClickableId))
                .build()
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture { ResourceBuilders.Resources.Builder().setVersion(RECURSOS).build() }

    /**
     * Lo último que contestó el móvil. Si es de hace más de un minuto (y no se ha intentado hace poco),
     * pide lo nuevo por detrás; al llegar, los tiles se vuelven a pintar. El «hace poco» evita que el
     * repintado vuelva a pedir y se repita sin fin.
     */
    protected fun estadoGuardado(): EstadoReloj? {
        val e = Movil.ultimo(this)
        val ahora = System.currentTimeMillis()
        val viejo = e == null || ahora - e.hora > VIEJO_MS
        if (viejo && ahora - Movil.ultimoIntento(this) > VIEJO_MS && !TrabajoReloj.enMarcha(this, TrabajoReloj.ESTADO)) {
            TrabajoReloj.programar(this, TrabajoReloj.ESTADO)
        }
        return e
    }

    /** El móvil no contestó bien la última vez. */
    protected fun sinMovil() = Movil.ultimoProblema(this) != null

    /** Texto cuando no hay datos que enseñar: lo que dijo el móvil, o que aún se está buscando. */
    protected fun sinDatos() = Movil.ultimoProblema(this)?.texto ?: "Buscando el móvil…"
}

class TileBebe : TilePalomar() {
    /*
     * Al pulsar «Comer» o «Dormir/Despertar» el tile se pinta al momento con la acción ya hecha
     * («APUNTANDO…») y la orden va al móvil por detrás: el móvil puede tardar más de lo que Wear OS
     * espera a un tile (si tarda, Wear OS tira el tile y parece que no ha pasado nada). Cuando el móvil
     * contesta, se repinta con lo real y «TOMA APUNTADA» / «APUNTADO» o «NO SE HA APUNTADO».
     */
    override fun linea(clic: String): TimelineBuilders.Timeline {
        // Cada pintado da a sus botones un id nuevo («comer#<hora>»). Si Wear OS vuelve a mandar uno
        // que ya se atendió (pasa en algunas versiones al refrescar), no se repite la acción:
        // si no, cada refresco apuntaría otra toma.
        val prefs = getSharedPreferences("tile_bebe", MODE_PRIVATE)
        val ahora = System.currentTimeMillis()
        val pulsado = clic.substringBefore('#')
        if ((pulsado == COMER || pulsado == SUENO) && clic != prefs.getString("ultimo_clic", null)) {
            prefs.edit().putString("ultimo_clic", clic).putString(PENDIENTE, pulsado).putLong(PENDIENTE_MS, ahora).apply()
            TrabajoReloj.programar(this, if (pulsado == COMER) TrabajoReloj.COMER else TrabajoReloj.SUENO)
        }

        val guardado = estadoGuardado()
        // Lo que se está apuntando ahora mismo (se da por perdido si en 30 s no hay respuesta).
        val pendiente = prefs.getString(PENDIENTE, null)?.takeIf { ahora - prefs.getLong(PENDIENTE_MS, 0L) < AVISO_MS }
        val resultado = prefs.getString(RESULTADO, null)?.takeIf { pendiente == null && ahora - prefs.getLong(RESULTADO_MS, 0L) < AVISO_MS }
        val estado = if (pendiente != null) guardado?.let { conAccion(it, pendiente, ahora) } else guardado
        val normal = if (sinMovil() && estado != null) "SIN MÓVIL" to ColoresReloj.Almagra else null
        val aviso = when {
            pendiente != null -> "APUNTANDO…" to ColoresReloj.Albero
            resultado == FALLO -> "NO SE HA APUNTADO" to ColoresReloj.Almagra
            resultado == COMER -> "TOMA APUNTADA" to ColoresReloj.Albero
            resultado == SUENO -> "APUNTADO" to ColoresReloj.Albero
            else -> normal
        }
        if (resultado == null) return TimelineBuilders.Timeline.fromLayoutElement(pintar(estado, aviso, ahora))
        // El aviso del resultado dura 30 s; después, el mismo tile sin él (Wear OS cambia solo de uno a otro).
        val hasta = prefs.getLong(RESULTADO_MS, 0L) + AVISO_MS
        return TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(entrada(pintar(estado, aviso, ahora), hasta = hasta))
            .addTimelineEntry(entrada(pintar(estado, normal, ahora), desde = hasta))
            .build()
    }

    private fun pintar(estado: EstadoReloj?, aviso: Pair<String, Color>?, ahora: Long): LayoutElement {
        val b = estado?.bebe
        val col = columna(abrir(this, "bebe"))
        aviso?.let { (t, color) -> col.addContent(texto(t, 12f, color, negrita = true)) }
        if (b == null) {
            col.addContent(texto(if (estado == null) sinDatos() else "Sección Bebé apagada", 14f, ColoresReloj.Texto))
            return col.build()
        }
        col.addContent(texto(b.nombre.uppercase(), 14f, ColoresReloj.Cobalto, negrita = true))
        col.addContent(texto("ÚLTIMA TOMA", 11f, ColoresReloj.Secundario))
        col.addContent(texto(b.ultimaToma?.let(::hora) ?: "—", 30f, ColoresReloj.Texto, negrita = true))
        val dormido = b.dormidoDesde != null
        val desde = b.dormidoDesde ?: b.despiertoDesde
        col.addContent(texto((if (dormido) "Duerme" else "Despierto") + (desde?.let { " desde ${hora(it)}" } ?: ""), 13f, ColoresReloj.Secundario))
        col.addContent(hueco(8f))
        val marca = "#$ahora"
        col.addContent(
            LayoutElementBuilders.Row.Builder()
                .addContent(boton("COMER", COMER + marca, ColoresReloj.Albero))
                .addContent(LayoutElementBuilders.Spacer.Builder().setWidth(dp(6f)).build())
                .addContent(
                    if (dormido) boton("DESPERTAR", SUENO + marca, ColoresReloj.Albero)
                    else boton("DORMIR", SUENO + marca, ColoresReloj.Cobalto),
                )
                .build(),
        )
        return col.build()
    }

    /** El estado guardado con la acción ya hecha, para enseñarla mientras contesta el móvil. */
    private fun conAccion(e: EstadoReloj, que: String, ahora: Long): EstadoReloj {
        val b = e.bebe ?: return e
        return e.copy(
            bebe = when {
                que == COMER -> b.copy(ultimaToma = ahora)
                b.dormidoDesde != null -> b.copy(dormidoDesde = null, despiertoDesde = ahora)
                else -> b.copy(dormidoDesde = ahora, despiertoDesde = null)
            },
        )
    }

    companion object {
        const val COMER = "comer"
        const val SUENO = "sueno"
        private const val FALLO = "fallo"
        private const val PENDIENTE = "pendiente"
        private const val PENDIENTE_MS = "pendiente_ms"
        private const val RESULTADO = "resultado"
        private const val RESULTADO_MS = "resultado_ms"

        /** Lo hace TrabajoReloj: manda la orden al móvil y apunta cómo fue, para pintarlo. */
        suspend fun apuntar(app: Context, que: String) {
            val e = if (que == COMER) Movil.comer(app, avisarTiles = false) else Movil.sueno(app, avisarTiles = false)
            app.getSharedPreferences("tile_bebe", Context.MODE_PRIVATE).edit()
                .remove(PENDIENTE)
                .putString(RESULTADO, if (e.problema == null) que else FALLO)
                .putLong(RESULTADO_MS, System.currentTimeMillis())
                .apply()
        }
    }
}

class TileCompra : TilePalomar() {
    override fun linea(clic: String): TimelineBuilders.Timeline = TimelineBuilders.Timeline.fromLayoutElement(disenar())

    private fun disenar(): LayoutElement {
        val estado = estadoGuardado()
        val col = columna(abrir(this, "compra"))
        col.addContent(texto("COMPRA", 14f, ColoresReloj.Cobalto, negrita = true))
        if (estado == null) {
            col.addContent(texto(sinDatos(), 14f, ColoresReloj.Texto))
            return col.build()
        }
        if (estado.pendientes == 0) {
            col.addContent(texto("No falta nada", 18f, ColoresReloj.Texto, negrita = true))
        } else {
            col.addContent(texto(estado.pendientes.toString(), 40f, ColoresReloj.Albero, negrita = true))
            col.addContent(texto("POR COGER", 11f, ColoresReloj.Secundario))
            col.addContent(hueco(4f))
            col.addContent(texto(estado.nombresPendientes.take(4).joinToString(" · "), 13f, ColoresReloj.Texto, lineas = 3))
        }
        if (sinMovil()) col.addContent(texto("Sin móvil · datos de las ${hora(estado.hora)}", 10f, ColoresReloj.Almagra))
        return col.build()
    }
}

// ─── piezas ───

/** Una entrada del tile con su horario: vale de `desde` a `hasta` (los dos siempre puestos). */
private fun entrada(diseno: LayoutElement, desde: Long = 0L, hasta: Long = Long.MAX_VALUE) = TimelineBuilders.TimelineEntry.Builder()
    .setLayout(LayoutElementBuilders.Layout.fromLayoutElement(diseno))
    .setValidity(TimelineBuilders.TimeInterval.Builder().setStartMillis(desde).setEndMillis(hasta).build())
    .build()

/** Acción que abre la app del reloj en una pantalla. */
private fun abrir(context: Context, pantalla: String) = ActionBuilders.LaunchAction.Builder()
    .setAndroidActivity(
        ActionBuilders.AndroidActivity.Builder()
            .setPackageName(context.packageName)
            .setClassName(MainActivity::class.java.name)
            .addKeyToExtraMapping(MainActivity.PANTALLA, ActionBuilders.AndroidStringExtra.Builder().setValue(pantalla).build())
            .build(),
    )
    .build()

/** Columna centrada que ocupa el tile; tocar fuera de los botones abre la app. */
private fun columna(alTocar: ActionBuilders.Action) = LayoutElementBuilders.Column.Builder()
    .setWidth(expand())
    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
    .setModifiers(
        ModifiersBuilders.Modifiers.Builder()
            .setPadding(ModifiersBuilders.Padding.Builder().setAll(dp(12f)).build())
            .setClickable(ModifiersBuilders.Clickable.Builder().setId("abrir").setOnClick(alTocar).build())
            .build(),
    )

private fun texto(t: String, tam: Float, color: Color, negrita: Boolean = false, lineas: Int = 1) = LayoutElementBuilders.Text.Builder()
    .setText(t)
    .setMaxLines(lineas)
    .setMultilineAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
    .setFontStyle(
        LayoutElementBuilders.FontStyle.Builder()
            .setSize(sp(tam))
            .setColor(color.c())
            .setWeight(if (negrita) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL)
            .build(),
    )
    .build()

private fun hueco(alto: Float) = LayoutElementBuilders.Spacer.Builder().setHeight(dp(alto)).build()

/** Botón redondeado de 48 dp de alto (zona táctil cómoda) que vuelve a pedir el tile con su id. */
private fun boton(t: String, id: String, fondo: Color) = LayoutElementBuilders.Box.Builder()
    .setWidth(dp(78f))
    .setHeight(dp(48f))
    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
    .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
    .setModifiers(
        ModifiersBuilders.Modifiers.Builder()
            .setBackground(
                ModifiersBuilders.Background.Builder()
                    .setColor(fondo.c())
                    .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(24f)).build())
                    .build(),
            )
            .setClickable(ModifiersBuilders.Clickable.Builder().setId(id).setOnClick(ActionBuilders.LoadAction.Builder().build()).build())
            .build(),
    )
    .addContent(texto(t, 13f, ColoresReloj.Tinta, negrita = true))
    .build()
