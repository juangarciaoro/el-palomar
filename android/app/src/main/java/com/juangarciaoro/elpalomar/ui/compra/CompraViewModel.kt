package com.juangarciaoro.elpalomar.ui.compra

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.CompraRepository
import com.juangarciaoro.elpalomar.data.TemporadaRepository
import com.juangarciaoro.elpalomar.data.modelo.EstadoTemporada
import com.juangarciaoro.elpalomar.data.modelo.ProductoTemporada
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Producto
import com.juangarciaoro.elpalomar.data.modelo.Seccion
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** Una sección con sus elementos: primero lo pendiente, luego lo ya cogido. */
data class GrupoCompra(val seccion: Seccion, val items: List<ItemLista>) {
    val pendientes: Int get() = items.count { !it.cogido }
}

data class EstadoCompra(
    val cargando: Boolean = true,
    val grupos: List<GrupoCompra> = emptyList(),
    val secciones: List<Seccion> = emptyList(),
    val catalogo: List<Producto> = emptyList(),
    val items: List<ItemLista> = emptyList(),
    /** Productos de temporada por clave de nombre (y por id), para marcarlos en el autocompletado. */
    val temporada: Map<String, ProductoTemporada> = emptyMap(),
) {
    val pendientes: Int get() = items.count { !it.cogido }
    val cogidos: Int get() = items.count { it.cogido }
}

/** Sugerencia del autocompletado al escribir en "¿Qué falta?". */
data class Sugerencia(val producto: Producto, val seccion: Seccion?, val enLista: ItemLista?, val temporada: EstadoTemporada? = null)

class CompraViewModel(private val repo: CompraRepository, temporada: TemporadaRepository) : ViewModel() {

    val estado: StateFlow<EstadoCompra> = combine(
        repo.observarSecciones(), repo.observarCatalogo(), repo.observarLista(), temporada.observar(),
    ) { secciones, catalogo, items, deTemporada ->
        val porClave = deTemporada.associateBy { Normalizacion.clave(it.nombre) } + deTemporada.associateBy { it.id }
        EstadoCompra(false, agrupar(secciones, items), secciones, catalogo, items, porClave)
    }
        .catch { emit(EstadoCompra(cargando = false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoCompra())

    /** Productos del catálogo que encajan con lo escrito: primero los que empiezan así. */
    fun sugerencias(texto: String): List<Sugerencia> {
        val q = Normalizacion.normalizar(texto)
        if (q.isEmpty()) return emptyList()
        val e = estado.value
        val secciones = e.secciones.associateBy { it.id }
        return e.catalogo
            .filter { it.nombreNorm.contains(q) }
            .sortedWith(compareBy({ !it.nombreNorm.startsWith(q) }, { it.nombreNorm.length }))
            .take(6)
            .map { p -> Sugerencia(p, secciones[p.seccionId], e.items.firstOrNull { !it.cogido && it.productoId == p.id }, estadoTemporada(p, e)) }
    }

    /** Si el producto es de temporada este mes, cómo está (en su punto, entrando…); si no, null. */
    private fun estadoTemporada(p: Producto, e: EstadoCompra): EstadoTemporada? {
        val t = e.temporada[p.id] ?: e.temporada[Normalizacion.clave(p.nombre)] ?: return null
        return t.estadoEn(LocalDate.now().monthValue)
    }

    /** ¿El texto escrito es exactamente un producto del catálogo? (si no, hay que elegir sección). */
    fun productoExacto(texto: String): Producto? {
        val k = Normalizacion.clave(texto)
        return if (k.isEmpty()) null else estado.value.catalogo.firstOrNull { Normalizacion.clave(it.nombre) == k }
    }

    fun anadir(nombre: String, seccionId: String?) {
        val e = estado.value
        val seccion = seccionId ?: productoExacto(nombre)?.seccionId ?: seccionPorDefecto(e)
        repo.anadir(nombre, 1, seccion, e.items, e.catalogo)
    }

    fun anadir(producto: Producto) = anadir(producto.nombre, producto.seccionId)

    fun alternarCogido(item: ItemLista) = repo.marcarCogido(item.id, !item.cogido)
    fun cambiarUnidades(item: ItemLista, unidades: Int) = repo.cambiarUnidades(item.id, unidades)
    fun quitar(item: ItemLista) = repo.quitar(item.id)
    fun quitarCogidos() = repo.limpiarCogidos(estado.value.items)
    fun cambiarSeccion(item: ItemLista, seccionId: String) =
        repo.cambiarSeccion(item, seccionId, estado.value.catalogo, estado.value.items)

    fun seccionPorDefecto(e: EstadoCompra = estado.value): String =
        e.secciones.firstOrNull { it.id == "varios" }?.id ?: e.secciones.lastOrNull()?.id ?: "varios"

    private fun agrupar(secciones: List<Seccion>, items: List<ItemLista>): List<GrupoCompra> {
        val ids = secciones.map { it.id }.toSet()
        // Elementos con una sección que ya no existe: se muestran al final, en "Otros".
        val huerfanos = items.filter { it.seccionId !in ids }
        val grupos = secciones.map { s -> GrupoCompra(s, ordenar(items.filter { it.seccionId == s.id })) }
            .filter { it.items.isNotEmpty() }
        return if (huerfanos.isEmpty()) grupos
        else grupos + GrupoCompra(Seccion("_otros", "Otros", "varios", Int.MAX_VALUE), ordenar(huerfanos))
    }

    private fun ordenar(items: List<ItemLista>) = items.filter { !it.cogido } + items.filter { it.cogido }

    companion object {
        fun factory(hogarId: String) = viewModelFactory {
            initializer {
                val c = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container
                CompraViewModel(c.datosDe(hogarId).compra, c.temporada)
            }
        }
    }
}
