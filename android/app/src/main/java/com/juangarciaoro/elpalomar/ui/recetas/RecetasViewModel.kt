package com.juangarciaoro.elpalomar.ui.recetas

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.CompraRepository
import com.juangarciaoro.elpalomar.data.MenuRepository
import com.juangarciaoro.elpalomar.data.RecetasRepository
import com.juangarciaoro.elpalomar.data.modelo.DiaMenu
import com.juangarciaoro.elpalomar.data.modelo.Franja
import com.juangarciaoro.elpalomar.data.modelo.Hueco
import com.juangarciaoro.elpalomar.data.modelo.Ingrediente
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Momento
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Producto
import com.juangarciaoro.elpalomar.data.modelo.Receta
import com.juangarciaoro.elpalomar.data.modelo.TipoHueco
import com.juangarciaoro.elpalomar.ui.components.CacheFotos
import com.juangarciaoro.elpalomar.ui.components.Deshacer
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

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
    private val menu: MenuRepository,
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

    // ─── poner en el menú desde la ficha ───

    private val hoy = LocalDate.now()

    /** Menú de hoy a dos semanas, para elegir hueco (solo se escucha mientras la hoja está abierta). */
    val proximosDias: StateFlow<List<DiaMenu>> = menu.observarRango(hoy, hoy.plusDays(DIAS_PARA_ELEGIR - 1L))
        .map { dias ->
            val porFecha = dias.associateBy { it.fecha }
            (0 until DIAS_PARA_ELEGIR).map { i -> hoy.plusDays(i.toLong()).let { f -> porFecha[f] ?: DiaMenu(f, null, null) } }
        }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Última acción deshacible (poner una receta en el menú). */
    val deshacer = Deshacer()

    /** Pone la receta en ese hueco del menú (sustituye lo que hubiera; se puede deshacer). */
    fun ponerEnMenu(receta: Receta, fecha: LocalDate, franja: Franja) {
        val dia = proximosDias.value.firstOrNull { it.fecha == fecha }
        val antes = if (franja == Franja.COMIDA) dia?.comida else dia?.cena
        menu.guardarHueco(fecha, franja, Hueco(TipoHueco.RECETA, recetaId = receta.id, texto = receta.nombre))
        val cuenta = antes?.recetaId != receta.id
        if (cuenta) recetas.contarUso(receta.id, franja)
        val nombreDia = "${fecha.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, DatosCabecera.ES)} ${fecha.dayOfMonth}"
        deshacer.ofrecer("Puesta en la ${franja.etiqueta.lowercase()} del $nombreDia") {
            menu.guardarHueco(fecha, franja, antes)
            if (cuenta) recetas.contarUso(receta.id, franja, cuanto = -1)
        }
    }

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
        /** Días que se ofrecen al poner una receta en el menú (de hoy en adelante). */
        const val DIAS_PARA_ELEGIR = 14

        fun factory(hogarId: String) = viewModelFactory {
            initializer {
                val d = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container.datosDe(hogarId)
                RecetasViewModel(d.recetas, d.compra, d.menu)
            }
        }
    }
}
