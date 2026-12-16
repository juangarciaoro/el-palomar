package com.juangarciaoro.elpalomar.ui.catalogo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.CompraRepository
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Producto
import com.juangarciaoro.elpalomar.data.modelo.Seccion
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class EstadoCatalogo(
    val cargando: Boolean = true,
    val secciones: List<Seccion> = emptyList(),
    val catalogo: List<Producto> = emptyList(),
    val items: List<ItemLista> = emptyList(),
) {
    /** Productos agrupados por sección (en el orden de las secciones), filtrados por lo buscado. */
    fun grupos(busqueda: String): List<Pair<Seccion, List<Producto>>> {
        val q = Normalizacion.normalizar(busqueda)
        val visibles = if (q.isEmpty()) catalogo else catalogo.filter { it.nombreNorm.contains(q) }
        val ids = secciones.map { it.id }.toSet()
        val grupos = secciones.map { s -> s to visibles.filter { it.seccionId == s.id } }
        val sinSeccion = visibles.filter { it.seccionId !in ids }
        return (grupos + (SIN_SECCION to sinSeccion)).filter { it.second.isNotEmpty() }
    }

    companion object {
        /** Grupo para productos cuya sección ya no existe. */
        val SIN_SECCION = Seccion("_sin", "Sin sección", "varios", Int.MAX_VALUE)
    }
}

/** Catálogo del hogar: los productos que alimentan el autocompletado de la compra. */
class CatalogoViewModel(private val compra: CompraRepository) : ViewModel() {

    val estado: StateFlow<EstadoCatalogo> = combine(
        compra.observarSecciones(), compra.observarCatalogo(), compra.observarLista(),
    ) { secciones, catalogo, items -> EstadoCatalogo(false, secciones, catalogo, items) }
        .catch { emit(EstadoCatalogo(cargando = false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoCatalogo())

    /** Cambia el nombre. Devuelve un mensaje de error si no se puede (vacío o ya existe otro igual). */
    fun renombrar(p: Producto, nombre: String): String? {
        val limpio = Normalizacion.limpiar(nombre)
        if (limpio.isEmpty()) return "Escribe un nombre."
        val clave = Normalizacion.clave(limpio)
        estado.value.catalogo.firstOrNull { it.id != p.id && Normalizacion.clave(it.nombre) == clave }?.let {
            return "Ya hay un producto «${it.nombre}»."
        }
        compra.renombrarProducto(p, limpio, estado.value.items)
        return null
    }

    fun mover(p: Producto, seccionId: String) = compra.moverProducto(p, seccionId, estado.value.items)

    fun borrar(p: Producto) = compra.borrarProducto(p.id)

    companion object {
        fun factory(hogarId: String) = viewModelFactory {
            initializer {
                val c = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container
                CatalogoViewModel(c.datosDe(hogarId).compra)
            }
        }
    }
}
