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
import com.juangarciaoro.elpalomar.reloj.Rutas
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * Tiles del reloj (docs/PLAN-v2.2.md, punto 21), los que salen al deslizar desde la esfera.
 * - Bebé: última toma y sueño, con los botones «Comer» y «Dormir»/«Despertar» (apuntan sin abrir la app).
 * - Compra: cuántas cosas quedan y las primeras; al tocarlo se abre la Compra.
 * Al pulsar un botón, Wear OS vuelve a pedir el tile con el id del botón (lastClickableId): ahí se
 * hace la acción y se pinta lo nuevo. Si el móvil no contesta a tiempo, se pinta lo último guardado.
 */

private const val RECURSOS = "1"
/** Cada cuánto se repinta solo (además de al tocarlo o cuando cambia algo desde la app del reloj). */
private const val FRESCURA_MS = 15 * 60_000L
private val HORA = DateTimeFormatter.ofPattern("H:mm")
private fun hora(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(HORA)
private fun Color.c() = argb(toArgb())

/** Base común: pide el tile en una corrutina y lo devuelve como ListenableFuture (lo que pide Wear OS). */
abstract class TilePalomar : TileService() {
    abstract suspend fun disenar(clic: String): LayoutElement

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture {
            val diseno = disenar(requestParams.currentState.lastClickableId)
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RECURSOS)
                .setFreshnessIntervalMillis(FRESCURA_MS)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(diseno))
                .build()
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture { ResourceBuilders.Resources.Builder().setVersion(RECURSOS).build() }

    /** Lo que diga el móvil, o lo último guardado si no contesta (con `fallo` = true). */
    protected suspend fun pedir(ruta: String): Pair<EstadoReloj?, Boolean> {
        val e = Movil.paraTile(this, ruta)
        problema = e.problema
        return if (e.problema == null) e to false else Movil.ultimo(this) to true
    }

    /** Por qué falló la última petición (sin móvil, sin sesión…), para decirlo cuando no hay nada guardado. */
    protected var problema: com.juangarciaoro.elpalomar.reloj.Problema? = null

    /** Texto cuando no hay datos que enseñar: lo que diga el móvil o, si no contesta, «No encuentro el móvil». */
    protected fun sinDatos() = (problema ?: com.juangarciaoro.elpalomar.reloj.Problema.SIN_MOVIL).texto
}

class TileBebe : TilePalomar() {
    override suspend fun disenar(clic: String): LayoutElement {
        // Cada pintado da a sus botones un id nuevo («comer#<hora>»). Si Wear OS vuelve a mandar uno
        // que ya se atendió (pasa en algunas versiones al refrescar), no se repite la acción:
        // si no, cada refresco apuntaría otra toma.
        val prefs = getSharedPreferences("tile_bebe", MODE_PRIVATE)
        val nuevo = clic.isNotEmpty() && clic != prefs.getString("ultimo_clic", null)
        if (nuevo) prefs.edit().putString("ultimo_clic", clic).apply()
        val pulsado = if (nuevo) clic.substringBefore('#') else ""
        val ruta = when (pulsado) {
            COMER -> Rutas.COMER
            SUENO -> Rutas.SUENO
            else -> Rutas.ESTADO
        }
        val (estado, fallo) = pedir(ruta)
        val accion = ruta != Rutas.ESTADO
        if (accion && !fallo) Movil.avisarTile(this, TileCompra::class.java)
        val b = estado?.bebe
        val col = columna(abrir(this, "bebe"))
        when {
            accion && fallo -> col.addContent(texto("NO SE HA APUNTADO", 12f, ColoresReloj.Almagra, negrita = true))
            accion && pulsado == COMER -> col.addContent(texto("TOMA APUNTADA", 12f, ColoresReloj.Albero, negrita = true))
            accion -> col.addContent(texto("APUNTADO", 12f, ColoresReloj.Albero, negrita = true))
            fallo && estado != null -> col.addContent(texto("SIN MÓVIL", 12f, ColoresReloj.Almagra, negrita = true))
        }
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
        val marca = "#" + System.currentTimeMillis()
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

    private companion object {
        const val COMER = "comer"
        const val SUENO = "sueno"
    }
}

class TileCompra : TilePalomar() {
    override suspend fun disenar(clic: String): LayoutElement {
        val (estado, fallo) = pedir(Rutas.ESTADO)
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
        if (fallo) col.addContent(texto("Sin móvil · datos de las ${hora(estado.hora)}", 10f, ColoresReloj.Almagra))
        return col.build()
    }
}

// ─── piezas ───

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
