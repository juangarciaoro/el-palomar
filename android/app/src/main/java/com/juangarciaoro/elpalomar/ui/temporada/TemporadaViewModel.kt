package com.juangarciaoro.elpalomar.ui.temporada

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.CompraRepository
import com.juangarciaoro.elpalomar.data.TemporadaRepository
import com.juangarciaoro.elpalomar.data.modelo.CategoriaTemporada
import com.juangarciaoro.elpalomar.data.modelo.EstadoTemporada
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Producto
import com.juangarciaoro.elpalomar.data.modelo.ProductoTemporada
import com.juangarciaoro.elpalomar.data.modelo.Seccion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class FilaTemporada(val producto: ProductoTemporada, val estado: EstadoTemporada, val enLista: Boolean)

data class EstadoTemporadaUi(
    val cargando: Boolean = true,
    /** Mes mostrado (1-12). */
    val mes: Int = LocalDate.now().monthValue,
    /** Filtro por tipo; null = todo. */
    val categoria: CategoriaTemporada? = null,
    /** Productos de temporada ese mes, agrupados por estado (lo mejor primero). */
    val grupos: List<Pair<EstadoTemporada, List<FilaTemporada>>> = emptyList(),
    val items: List<ItemLista> = emptyList(),
    val catalogo: List<Producto> = emptyList(),
    val secciones: List<Seccion> = emptyList(),
) {
    val total: Int get() = grupos.sumOf { it.second.size }
}

class TemporadaViewModel(temporada: TemporadaRepository, private val compra: CompraRepository) : ViewModel() {

    private val mes = MutableStateFlow(LocalDate.now().monthValue)
    private val categoria = MutableStateFlow<CategoriaTemporada?>(null)
    private val filtros = combine(mes, categoria) { m, c -> m to c }

    val estado: StateFlow<EstadoTemporadaUi> = combine(
        temporada.observar(), compra.observarLista(), compra.observarCatalogo(), compra.observarSecciones(), filtros,
    ) { productos, items, catalogo, secciones, (m, c) ->
        val filas = productos
            .filter { c == null || it.categoria == c }
            .mapNotNull { p -> p.estadoEn(m)?.let { FilaTemporada(p, it, enLista(p, items, catalogo)) } }
            .sortedBy { Normalizacion.normalizar(it.producto.nombre) }
        val grupos = EstadoTemporada.entries.map { e -> e to filas.filter { it.estado == e } }.filter { it.second.isNotEmpty() }
        EstadoTemporadaUi(false, m, c, grupos, items, catalogo, secciones)
    }
        .catch { emit(EstadoTemporadaUi(cargando = false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoTemporadaUi())

    fun mesAnterior() { mes.value = if (mes.value == 1) 12 else mes.value - 1 }
    fun mesSiguiente() { mes.value = if (mes.value == 12) 1 else mes.value + 1 }
    fun filtrar(c: CategoriaTemporada?) { categoria.value = c }

    /** Añade el producto a la compra, en la sección de su producto del catálogo o en la típica de su tipo. */
    fun anadirALaCompra(p: ProductoTemporada) {
        val e = estado.value
        val delCatalogo = enCatalogo(p, e.catalogo)
        val ids = e.secciones.map { it.id }.toSet()
        val porTipo = if (p.categoria == CategoriaTemporada.PESCADOS) "pescaderia" else "frescos"
        val seccion = delCatalogo?.seccionId
            ?: porTipo.takeIf { it in ids }
            ?: e.secciones.firstOrNull { it.id == "varios" }?.id ?: e.secciones.lastOrNull()?.id ?: "varios"
        compra.anadir(delCatalogo?.nombre ?: p.nombre, 1, seccion, e.items, e.catalogo)
    }

    private fun enLista(p: ProductoTemporada, items: List<ItemLista>, catalogo: List<Producto>): Boolean {
        val id = enCatalogo(p, catalogo)?.id
        val clave = Normalizacion.clave(p.nombre)
        return items.any { !it.cogido && ((id != null && it.productoId == id) || Normalizacion.clave(it.nombre) == clave) }
    }

    companion object {
        /** El producto del catálogo del hogar que corresponde a uno de temporada (mismo id o mismo nombre). */
        fun enCatalogo(p: ProductoTemporada, catalogo: List<Producto>): Producto? {
            val clave = Normalizacion.clave(p.nombre)
            return catalogo.firstOrNull { it.id == p.id } ?: catalogo.firstOrNull { Normalizacion.clave(it.nombre) == clave }
        }

        fun factory(hogarId: String) = viewModelFactory {
            initializer {
                val c = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container
                TemporadaViewModel(c.temporada, c.datosDe(hogarId).compra)
            }
        }
    }
}
