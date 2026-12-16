package com.juangarciaoro.elpalomar.ui.recetas

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.CompraRepository
import com.juangarciaoro.elpalomar.data.RecetasRepository
import com.juangarciaoro.elpalomar.data.modelo.Ingrediente
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Momento
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Producto
import com.juangarciaoro.elpalomar.data.modelo.Receta
import com.juangarciaoro.elpalomar.ui.components.CacheFotos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class FiltroRecetas(val etiqueta: String) { TODAS("Todas"), ALMUERZO("Almuerzo"), CENA("Cena") }

data class EstadoRecetas(
    val cargando: Boolean = true,
    val todas: List<Receta> = emptyList(),
    val visibles: List<Receta> = emptyList(),
    val busqueda: String = "",
    val filtro: FiltroRecetas = FiltroRecetas.TODAS,
)

/** Lo que hay en la compra, para saber qué ingredientes ya están apuntados. */
data class CompraParaRecetas(val items: List<ItemLista> = emptyList(), val catalogo: List<Producto> = emptyList(), val seccionVarios: String = "varios")

/** Recetario: lista con búsqueda y filtro, y detalle de cada receta. */
class RecetasViewModel(
    private val recetas: RecetasRepository,
    private val compra: CompraRepository,
) : ViewModel() {

    private val busqueda = MutableStateFlow("")
    private val filtro = MutableStateFlow(FiltroRecetas.TODAS)

    val estado: StateFlow<EstadoRecetas> = combine(recetas.observarRecetas(), busqueda, filtro) { todas, q, f ->
        EstadoRecetas(false, todas, filtrar(todas, q, f), q, f)
    }
        .catch { emit(EstadoRecetas(cargando = false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoRecetas())

    val compraActual: StateFlow<CompraParaRecetas> = combine(
        compra.observarLista(), compra.observarCatalogo(), compra.observarSecciones(),
    ) { items, catalogo, secciones ->
        CompraParaRecetas(items, catalogo, secciones.firstOrNull { it.id == "varios" }?.id ?: secciones.lastOrNull()?.id ?: "varios")
    }
        .catch { emit(CompraParaRecetas()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CompraParaRecetas())

    private val cacheFotos = CacheFotos(viewModelScope, recetas)
    val fotos: StateFlow<Map<String, ImageBitmap>> = cacheFotos.fotos

    fun buscar(texto: String) { busqueda.value = texto }
    fun filtrar(f: FiltroRecetas) { filtro.value = f }
    fun pedirFoto(receta: Receta) { if (receta.tieneFoto) cacheFotos.pedir(receta.id) }

    /** Descarta la foto en memoria y la vuelve a pedir (tras cambiarla). */
    fun recargarFoto(receta: Receta) {
        cacheFotos.olvidar(receta.id)
        pedirFoto(receta)
    }

    fun enLaCompra(ing: Ingrediente): Boolean = compra.estaEnLista(ing, compraActual.value.items)

    fun anadirALaCompra(ingredientes: List<Ingrediente>) {
        val c = compraActual.value
        compra.anadirIngredientes(ingredientes, c.items, c.catalogo, c.seccionVarios)
    }

    /**
     * Busca por nombre o por ingrediente ("almejas" encuentra el arroz con almejas y el bacalao).
     * Orden: si se busca, primero las que empiezan por lo escrito; después las más hechas; luego por nombre.
     */
    private fun filtrar(todas: List<Receta>, texto: String, f: FiltroRecetas): List<Receta> {
        val q = Normalizacion.normalizar(texto)
        return todas
            .filter { r ->
                when (f) {
                    FiltroRecetas.TODAS -> true
                    FiltroRecetas.ALMUERZO -> r.momento != Momento.CENA
                    FiltroRecetas.CENA -> r.momento != Momento.ALMUERZO
                }
            }
            .filter { r ->
                q.isEmpty() || Normalizacion.normalizar(r.nombre).contains(q) ||
                    r.ingredientes.any { Normalizacion.normalizar(it.nombre).contains(q) }
            }
            .sortedWith(
                compareBy<Receta> { q.isNotEmpty() && !Normalizacion.normalizar(it.nombre).startsWith(q) }
                    .thenByDescending { it.usosComida + it.usosCena }
                    .thenBy { it.nombre },
            )
    }

    companion object {
        fun factory(hogarId: String) = viewModelFactory {
            initializer {
                val d = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container.datosDe(hogarId)
                RecetasViewModel(d.recetas, d.compra)
            }
        }
    }
}
