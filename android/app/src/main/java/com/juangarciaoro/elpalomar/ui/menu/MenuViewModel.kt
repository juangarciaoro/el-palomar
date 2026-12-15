package com.juangarciaoro.elpalomar.ui.menu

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
import com.juangarciaoro.elpalomar.data.modelo.SemanaMenu
import com.juangarciaoro.elpalomar.data.modelo.TipoHueco
import androidx.compose.ui.graphics.ImageBitmap
import com.juangarciaoro.elpalomar.ui.components.decodificarBase64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class EstadoMenu(
    val cargando: Boolean = true,
    val semana: SemanaMenu = SemanaMenu.de(LocalDate.now()),
    val dias: List<DiaMenu> = emptyList(),
    val recetas: Map<String, Receta> = emptyMap(),
)

/** Lo que hay en la compra, para saber qué ingredientes ya están apuntados. */
data class EstadoCompraMenu(val items: List<ItemLista> = emptyList(), val catalogo: List<Producto> = emptyList(), val seccionVarios: String = "varios")

class MenuViewModel(
    private val menu: MenuRepository,
    private val recetas: RecetasRepository,
    private val compra: CompraRepository,
) : ViewModel() {

    private val semana = MutableStateFlow(SemanaMenu.de(LocalDate.now()))

    @OptIn(ExperimentalCoroutinesApi::class)
    val estado: StateFlow<EstadoMenu> = combine(
        semana,
        semana.flatMapLatest { menu.observarSemana(it) },
        recetas.observarRecetas(),
    ) { s, dias, rs ->
        // Mientras llega la semana nueva, `dias` puede ser aún de la anterior: se espera a que cuadren.
        val cuadra = dias.firstOrNull()?.fecha == s.inicio
        EstadoMenu(!cuadra, s, if (cuadra) dias else emptyList(), rs.associateBy { it.id })
    }
        .catch { emit(EstadoMenu(cargando = false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoMenu())

    val compraActual: StateFlow<EstadoCompraMenu> = combine(
        compra.observarLista(), compra.observarCatalogo(), compra.observarSecciones(),
    ) { items, catalogo, secciones ->
        EstadoCompraMenu(items, catalogo, secciones.firstOrNull { it.id == "varios" }?.id ?: secciones.lastOrNull()?.id ?: "varios")
    }
        .catch { emit(EstadoCompraMenu()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoCompraMenu())

    // ─── fotos grandes ───

    private val _fotos = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())

    /** Fotos grandes (recetaId → imagen) de las recetas de la semana. Mientras no llegan se usa la miniatura. */
    val fotos: StateFlow<Map<String, ImageBitmap>> = _fotos.asStateFlow()
    private val fotosPedidas = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            estado.collect { e ->
                e.dias.flatMap { listOfNotNull(it.comida?.recetaId, it.cena?.recetaId) }.distinct()
                    .filter { it !in fotosPedidas && e.recetas[it]?.tieneFoto == true }
                    .forEach { id -> fotosPedidas += id; launch { cargarFoto(id) } }
            }
        }
    }

    private suspend fun cargarFoto(recetaId: String) {
        val foto = runCatching { recetas.observarFoto(recetaId).first() }.getOrNull() ?: return
        val imagen = withContext(Dispatchers.Default) { decodificarBase64(foto.base64, maxLado = 700) } ?: return
        _fotos.update { it + (recetaId to imagen) }
    }

    // ─── semana ───

    fun semanaAnterior() { semana.value = semana.value.anterior() }
    fun semanaSiguiente() { semana.value = semana.value.siguiente() }
    fun irAHoy() { semana.value = SemanaMenu.de(LocalDate.now()) }

    // ─── huecos ───

    fun guardar(fecha: LocalDate, franja: Franja, hueco: Hueco?) {
        val dia = estado.value.dias.firstOrNull { it.fecha == fecha }
        val antes = if (franja == Franja.COMIDA) dia?.comida else dia?.cena
        menu.guardarHueco(fecha, franja, hueco)
        // Cuenta el uso para que las recetas habituales salgan primero.
        if (hueco?.tipo == TipoHueco.RECETA && hueco.recetaId != null && hueco.recetaId != antes?.recetaId) {
            recetas.contarUso(hueco.recetaId, franja)
        }
    }

    /** La misma franja del día anterior (para marcar "repite", p. ej. el puchero varias noches). */
    fun diaAnteriorMismaFranja(fecha: LocalDate, franja: Franja): Hueco? {
        val dia = estado.value.dias.firstOrNull { it.fecha == fecha.minusDays(1) } ?: return null
        return if (franja == Franja.COMIDA) dia.comida else dia.cena
    }

    /**
     * La comida anterior a este hueco (para "sobras"): la cena busca la comida del mismo día,
     * la comida busca la cena del día anterior; se salta lo vacío y lo de fuera de casa.
     */
    fun anterior(fecha: LocalDate, franja: Franja): Hueco? {
        val porFecha = estado.value.dias.associateBy { it.fecha }
        var f = fecha
        var fr = franja
        repeat(6) {
            if (fr == Franja.CENA) fr = Franja.COMIDA else { fr = Franja.CENA; f = f.minusDays(1) }
            val dia = porFecha[f] ?: return null
            val h = if (fr == Franja.COMIDA) dia.comida else dia.cena
            if (h != null && h.tipo != TipoHueco.FUERA) return h
        }
        return null
    }

    /**
     * Recetas ordenadas para elegir: primero las que encajan con la franja, luego (si se está
     * buscando) las que empiezan por lo escrito, luego las más hechas en esa franja, luego por nombre.
     */
    fun recetasPara(franja: Franja, texto: String): List<Receta> {
        val q = Normalizacion.normalizar(texto)
        val encaja = { r: Receta -> r.momento == Momento.AMBOS || (franja == Franja.COMIDA) == (r.momento == Momento.ALMUERZO) }
        val usos = { r: Receta -> if (franja == Franja.COMIDA) r.usosComida else r.usosCena }
        return estado.value.recetas.values
            .filter { q.isEmpty() || Normalizacion.normalizar(it.nombre).contains(q) }
            .sortedWith(
                compareBy<Receta>({ !encaja(it) }, { q.isNotEmpty() && !Normalizacion.normalizar(it.nombre).startsWith(q) })
                    .thenByDescending { usos(it) }
                    .thenBy { it.nombre },
            )
    }

    // ─── ingredientes → compra ───

    /** ¿Este ingrediente ya está pendiente en la lista de la compra? */
    fun enLaCompra(ing: Ingrediente): Boolean {
        val c = compraActual.value
        val clave = Normalizacion.clave(ing.nombre)
        return c.items.any { !it.cogido && ((ing.productoId != null && it.productoId == ing.productoId) || Normalizacion.clave(it.nombre) == clave) }
    }

    fun anadirALaCompra(ingredientes: List<Ingrediente>) {
        val c = compraActual.value
        ingredientes.filterNot { enLaCompra(it) }.forEach { ing ->
            val seccion = c.catalogo.firstOrNull { it.id == ing.productoId }?.seccionId ?: c.seccionVarios
            compra.anadir(ing.nombre, 1, seccion, c.items, c.catalogo)
        }
    }

    companion object {
        fun factory(hogarId: String) = viewModelFactory {
            initializer {
                val d = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container.datosDe(hogarId)
                MenuViewModel(d.menu, d.recetas, d.compra)
            }
        }
    }
}
