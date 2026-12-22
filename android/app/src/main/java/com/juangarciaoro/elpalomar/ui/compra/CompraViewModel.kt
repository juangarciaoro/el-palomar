package com.juangarciaoro.elpalomar.ui.compra

import kotlinx.coroutines.flow.onStart
import com.juangarciaoro.elpalomar.data.modelo.DiaMenu
import com.juangarciaoro.elpalomar.data.MenuRepository
import com.juangarciaoro.elpalomar.data.RecetasRepository
import com.juangarciaoro.elpalomar.data.modelo.InicioSemana
import com.juangarciaoro.elpalomar.data.modelo.PlatoDeCompra
import com.juangarciaoro.elpalomar.data.modelo.PlatosCompra
import com.juangarciaoro.elpalomar.data.modelo.SemanaMenu
import androidx.lifecycle.ViewModel
import com.juangarciaoro.elpalomar.ui.components.Deshacer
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
import com.juangarciaoro.elpalomar.data.modelo.LoDeSiempre
import java.time.LocalDate

/**
 * Modo «en el súper»: cada sección solo con lo que falta (las que no tienen nada pendiente
 * desaparecen) y, al final de todo, un bloque «Cogido» con lo ya cogido de todas.
 */
internal fun gruposEnSuper(grupos: List<GrupoCompra>): List<GrupoCompra> {
    val faltan = grupos.map { g -> g.copy(items = g.items.filter { !it.cogido }) }.filter { it.items.isNotEmpty() }
    val cogidos = grupos.flatMap { g -> g.items.filter { it.cogido } }
    return if (cogidos.isEmpty()) faltan
    else faltan + GrupoCompra(Seccion("_cogido", "Cogido", "varios", Int.MAX_VALUE), cogidos)
}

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
    /** Para qué platos del menú (de hoy al final de la semana) es cada elemento de la lista, por id. */
    val platos: Map<String, List<PlatoDeCompra>> = emptyMap(),
    /** Productos habituales que no están pendientes (accesos rápidos con la caja vacía). */
    val loDeSiempre: List<Producto> = emptyList(),
) {
    val pendientes: Int get() = items.count { !it.cogido }
    val cogidos: Int get() = items.count { it.cogido }
}

/** Sugerencia del autocompletado al escribir en "¿Qué falta?". */
data class Sugerencia(val producto: Producto, val seccion: Seccion?, val enLista: ItemLista?, val temporada: EstadoTemporada? = null)

class CompraViewModel(
    private val repo: CompraRepository,
    temporada: TemporadaRepository,
    menu: MenuRepository,
    recetas: RecetasRepository,
    /** Inicio de semana del hogar: marca hasta qué día del menú se mira (va en la clave del ViewModel). */
    inicioSemana: InicioSemana,
) : ViewModel() {

    private val hoy = LocalDate.now()
    private val semana = SemanaMenu.de(hoy, inicioSemana)

    /** Menú de hoy al final de la semana y recetas, para saber para qué platos es cada cosa. */
    private val menuYRecetas = combine(menu.observarRango(hoy, semana.fin), recetas.observarRecetas()) { dias, rs ->
        dias to rs.associateBy { it.id }
    }
        // La lista no espera al menú ni a las recetas: los platos aparecen en cuanto llegan.
        .onStart { emit(emptyList<DiaMenu>() to emptyMap()) }
        .catch { emit(emptyList<DiaMenu>() to emptyMap()) }

    val estado: StateFlow<EstadoCompra> = combine(
        repo.observarSecciones(), repo.observarCatalogo(), repo.observarLista(), temporada.observar(), menuYRecetas,
    ) { secciones, catalogo, items, deTemporada, (dias, rs) ->
        val porClave = deTemporada.associateBy { Normalizacion.clave(it.nombre) } + deTemporada.associateBy { it.id }
        val platos = PlatosCompra.calcular(items, dias, rs, semana, hoy)
        EstadoCompra(false, agrupar(secciones, items), secciones, catalogo, items, porClave, platos, LoDeSiempre.elegir(catalogo, items))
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
    /** Última acción deshacible (quitar un producto o lo cogido). */
    val deshacer = Deshacer()

    fun quitar(item: ItemLista) {
        repo.quitar(item.id)
        deshacer.ofrecer("Quitado «${item.nombre}»") { repo.restaurar(listOf(item)) }
    }

    fun quitarCogidos() {
        val cogidos = estado.value.items.filter { it.cogido }
        if (cogidos.isEmpty()) return
        repo.limpiarCogidos(cogidos)
        val texto = if (cogidos.size == 1) "Quitado «${cogidos[0].nombre}»" else "Quitados ${cogidos.size} productos cogidos"
        deshacer.ofrecer(texto) { repo.restaurar(cogidos) }
    }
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
        fun factory(hogarId: String, inicioSemana: InicioSemana) = viewModelFactory {
            initializer {
                val c = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container
                val d = c.datosDe(hogarId)
                CompraViewModel(d.compra, c.temporada, d.menu, d.recetas, inicioSemana)
            }
        }
    }
}
