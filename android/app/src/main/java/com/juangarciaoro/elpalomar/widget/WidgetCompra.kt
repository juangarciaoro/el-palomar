package com.juangarciaoro.elpalomar.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Seccion
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/**
 * Widget de la lista de la compra: lo pendiente agrupado por secciones.
 * Tocar un producto lo marca como cogido (funciona sin red: la escritura va a la caché y se sube luego).
 * El «+» abre la app en «¿Qué falta?».
 */
class WidgetCompra : GlanceAppWidget() {

    /** Lo que pinta el widget. `null` en `filas` = sin sesión u hogar. */
    private data class Datos(val pendientes: Int, val filas: List<Fila>?)

    private sealed interface Fila {
        data class Titulo(val seccion: String) : Fila
        data class Producto(val item: ItemLista) : Fila
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val flujo = datos(context)
        val inicial = flujo.first() // el primer pintado ya sale con datos
        // Mientras el widget está activo se escucha la lista: lo marcado se ve al momento (desde la caché local).
        provideContent {
            val d by flujo.collectAsState(inicial)
            Contenido(context, d)
        }
    }

    private fun datos(context: Context): Flow<Datos> = flow {
        val container = (context.applicationContext as PalomarApp).container
        val hogarId = container.hogarActivo()
        if (hogarId == null) {
            emit(Datos(0, null))
            return@flow
        }
        val compra = container.datosDe(hogarId).compra
        emitAll(
            combine(compra.observarLista(), compra.observarSecciones()) { items, secciones ->
                val pendientes = items.filter { !it.cogido }
                Datos(pendientes.size, agrupar(pendientes, secciones))
            },
        )
    }.catch { emit(Datos(0, null)) }

    /** Secciones en su orden (las desconocidas al final), cada una con sus productos pendientes. */
    private fun agrupar(items: List<ItemLista>, secciones: List<Seccion>): List<Fila> {
        val orden = secciones.withIndex().associate { (i, s) -> s.id to i }
        val nombres = secciones.associate { it.id to it.nombre }
        return items.groupBy { it.seccionId }
            .toList()
            .sortedBy { (sid, _) -> orden[sid] ?: Int.MAX_VALUE }
            .flatMap { (sid, deLaSeccion) ->
                listOf(Fila.Titulo(nombres[sid] ?: "Varios")) + deLaSeccion.map { Fila.Producto(it) }
            }
    }

    @Composable
    private fun Contenido(context: Context, datos: Datos) {
        val filas = datos.filas ?: return AbreLaApp(context)
        Column(GlanceModifier.fillMaxSize().background(PalomarColors.Cal)) {
            CabeceraWidget {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(GlanceModifier.defaultWeight().clickable(abrirApp(context, Destino.COMPRA)), verticalAlignment = Alignment.CenterVertically) {
                        Text("COMPRA", style = estiloTitulo())
                        Spacer(GlanceModifier.width(8.dp))
                        Text(if (datos.pendientes == 1) "1 PENDIENTE" else "${datos.pendientes} PENDIENTES", style = estiloEtiqueta(PalomarColors.CobaltoClaro), maxLines = 1)
                    }
                    // «+» en albero: añadir algo (abre la app con la caja de texto lista).
                    Box(
                        GlanceModifier.size(40.dp).background(PalomarColors.Albero).clickable(abrirApp(context, Destino.COMPRA_ANADIR)),
                        contentAlignment = Alignment.Center,
                    ) { Text("+", style = estiloTitulo(PalomarColors.Tinta, tam = 24)) }
                }
            }
            if (filas.isEmpty()) {
                Box(GlanceModifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text("No falta nada", style = estiloTexto(PalomarColors.Secundario))
                }
            } else {
                LazyColumn(GlanceModifier.fillMaxSize()) {
                    items(filas, itemId = { f ->
                        when (f) {
                            is Fila.Titulo -> f.seccion.hashCode().toLong()
                            is Fila.Producto -> f.item.id.hashCode().toLong() * 31 + 1
                        }
                    }) { f ->
                        when (f) {
                            is Fila.Titulo -> TituloSeccion(f.seccion)
                            is Fila.Producto -> FilaProducto(f.item)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun TituloSeccion(nombre: String) {
        Column(GlanceModifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 2.dp)) {
            Text(nombre.uppercase(), style = estiloEtiqueta(PalomarColors.Cobalto), maxLines = 1)
        }
    }

    @Composable
    private fun FilaProducto(item: ItemLista) {
        Column(GlanceModifier.fillMaxWidth()) {
            Row(
                GlanceModifier.fillMaxWidth().height(44.dp).padding(horizontal = 12.dp)
                    .clickable(actionRunCallback<MarcarCogido>(actionParametersOf(MarcarCogido.ITEM to item.id))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Casilla vacía: tocar la fila marca el producto.
                Box(GlanceModifier.size(18.dp).background(PalomarColors.Secundario).padding(2.dp)) {
                    Box(GlanceModifier.fillMaxSize().background(PalomarColors.Cal)) {}
                }
                Spacer(GlanceModifier.width(10.dp))
                Text(item.nombre, style = estiloTexto(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                if (item.unidades > 1) {
                    Box(GlanceModifier.background(PalomarColors.Albero).padding(horizontal = 6.dp, vertical = 1.dp)) {
                        Text("×${item.unidades}", style = estiloEtiqueta(PalomarColors.Tinta))
                    }
                }
            }
            Separador()
        }
    }
}

/** Marca como cogido el producto tocado en el widget y lo vuelve a pintar. */
class MarcarCogido : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val itemId = parameters[ITEM] ?: return
        val container = (context.applicationContext as PalomarApp).container
        val hogarId = container.hogarActivo() ?: return
        container.datosDe(hogarId).compra.marcarCogido(itemId, true)
        // Si el widget sigue activo, su escucha ya lo refleja; si no, esto lo vuelve a pintar.
        WidgetCompra().update(context, glanceId)
    }

    companion object {
        val ITEM = ActionParameters.Key<String>("item")
    }
}

class ReceptorWidgetCompra : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetCompra()
}
