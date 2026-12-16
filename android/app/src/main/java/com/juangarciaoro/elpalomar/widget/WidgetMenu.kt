package com.juangarciaoro.elpalomar.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.modelo.Franja
import com.juangarciaoro.elpalomar.data.modelo.Hueco
import com.juangarciaoro.elpalomar.data.modelo.TipoHueco
import com.juangarciaoro.elpalomar.ui.components.decodificarBase64
import com.juangarciaoro.elpalomar.ui.menu.textoHueco
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle

/**
 * Widget del menú de hoy: comida y cena con su miniatura.
 * Desde las 22:00 enseña el día siguiente (lo de hoy ya está hecho).
 * Tocar un plato abre su receta; si no es receta, el Menú.
 */
class WidgetMenu : GlanceAppWidget() {

    private data class Plato(val franja: Franja, val texto: String, val recetaId: String?, val foto: Bitmap?, val apagado: Boolean)

    /** `null` en `platos` = sin sesión u hogar. */
    private data class Datos(val titulo: String, val platos: List<Plato>?)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val flujo = datos(context)
        val inicial = flujo.first()
        provideContent {
            val d by flujo.collectAsState(inicial)
            Contenido(context, d)
        }
    }

    /** Escucha el día del menú (hoy, o mañana desde las 22:00) mientras el widget está activo. */
    private fun datos(context: Context): Flow<Datos> = flow {
        val manana = LocalTime.now().hour >= HORA_MANANA
        val fecha = LocalDate.now().let { if (manana) it.plusDays(1) else it }
        val dia = fecha.dayOfWeek.getDisplayName(TextStyle.FULL, DatosCabecera.ES)
        val titulo = "${if (manana) "Mañana" else "Hoy"} · $dia ${fecha.dayOfMonth}".uppercase(DatosCabecera.ES)

        val container = (context.applicationContext as PalomarApp).container
        val hogarId = container.hogarActivo()
        if (hogarId == null) {
            emit(Datos(titulo, null))
            return@flow
        }
        val datos = container.datosDe(hogarId)

        suspend fun plato(franja: Franja, h: Hueco?): Plato {
            val receta = h?.recetaId?.takeIf { h.tipo == TipoHueco.RECETA }?.let { datos.recetas.leerReceta(it) }
            val foto = receta?.miniatura?.let { decodificarBase64(it, maxLado = 160)?.asAndroidBitmap() }
            return Plato(franja, textoHueco(h, receta), receta?.id, foto, apagado = h == null)
        }
        emitAll(
            datos.menu.observarRango(fecha, fecha).map { dias ->
                val d = dias.firstOrNull()
                Datos(titulo, listOf(plato(Franja.COMIDA, d?.comida), plato(Franja.CENA, d?.cena)))
            },
        )
    }.catch { emit(Datos("", null)) }

    @Composable
    private fun Contenido(context: Context, datos: Datos) {
        val platos = datos.platos ?: return AbreLaApp(context)
        Column(GlanceModifier.fillMaxSize().background(PalomarColors.Cal)) {
            CabeceraWidget {
                Row(GlanceModifier.fillMaxWidth().clickable(abrirApp(context, Destino.MENU)), verticalAlignment = Alignment.CenterVertically) {
                    Text(datos.titulo, style = estiloTitulo(), maxLines = 1)
                }
            }
            platos.forEach { p ->
                FilaPlato(context, p, GlanceModifier.defaultWeight())
                Separador()
            }
        }
    }

    @Composable
    private fun FilaPlato(context: Context, p: Plato, modifier: GlanceModifier) {
        val destino = p.recetaId?.let { Destino.receta(it) } ?: Destino.MENU
        Row(
            modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clickable(abrirApp(context, destino)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (p.foto != null) {
                Image(ImageProvider(p.foto), contentDescription = null, contentScale = ContentScale.Crop, modifier = GlanceModifier.size(52.dp))
            } else {
                Box(GlanceModifier.size(52.dp).background(PalomarColors.Linea)) {}
            }
            Spacer(GlanceModifier.width(12.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text(p.franja.etiqueta.uppercase(), style = estiloEtiqueta(PalomarColors.Cobalto))
                Text(p.texto, style = estiloTexto(if (p.apagado) PalomarColors.Apagado else PalomarColors.Tinta, tam = 16), maxLines = 2)
            }
        }
    }

    private companion object {
        /** A partir de esta hora el widget enseña el menú de mañana. */
        const val HORA_MANANA = 22
    }
}

class ReceptorWidgetMenu : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetMenu()
}
