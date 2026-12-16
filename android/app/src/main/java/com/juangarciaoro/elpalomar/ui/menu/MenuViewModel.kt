package com.juangarciaoro.elpalomar.ui.menu

import com.juangarciaoro.elpalomar.data.TemporadaRepository
import com.juangarciaoro.elpalomar.data.modelo.ProductoTemporada
import com.juangarciaoro.elpalomar.data.modelo.RecetaSugerida
import com.juangarciaoro.elpalomar.data.modelo.Sugerencias
import androidx.lifecycle.ViewModel
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.components.Deshacer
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
import com.juangarciaoro.elpalomar.data.modelo.InicioSemana
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Momento
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Producto
import com.juangarciaoro.elpalomar.data.modelo.Receta
import com.juangarciaoro.elpalomar.data.modelo.SemanaMenu
import com.juangarciaoro.elpalomar.data.modelo.TipoHueco
import androidx.compose.ui.graphics.ImageBitmap
import com.juangarciaoro.elpalomar.ui.components.CacheFotos
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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

/** Recetas para un hueco: las sugerencias (con su porqué) y el resto, ya ordenado. */
data class OpcionesHueco(val sugerencias: List<RecetaSugerida>, val resto: List<RecetaSugerida>)

/** Lo que hay en la compra, para saber qué ingredientes ya están apuntados. */
data class EstadoCompraMenu(val items: List<ItemLista> = emptyList(), val catalogo: List<Producto> = emptyList(), val seccionVarios: String = "varios")

class MenuViewModel(
    private val menu: MenuRepository,
    private val recetas: RecetasRepository,
    private val compra: CompraRepository,
    temporada: TemporadaRepository,
    /** Inicio de semana del hogar. Si cambia en Ajustes, la pantalla crea otro ViewModel (va en su clave). */
    private val inicioSemana: InicioSemana,
) : ViewModel() {

    private val semana = MutableStateFlow(SemanaMenu.de(LocalDate.now(), inicioSemana))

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

    /** Menú de 8 semanas antes a 1 después de la semana visible: para no sugerir lo comido hace poco. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val historial: StateFlow<List<DiaMenu>> = semana
        .flatMapLatest { menu.observarRango(it.inicio.minusWeeks(8), it.fin.plusWeeks(1)) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Calendario de temporada (global), para sugerir lo que está en su momento. */
    val temporada: StateFlow<List<ProductoTemporada>> = temporada.observar()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Sugerencias y resto de recetas para el hueco (`fecha`, `franja`), sin texto de búsqueda. */
    fun opcionesPara(fecha: LocalDate, franja: Franja, historial: List<DiaMenu>, temporada: List<ProductoTemporada>): OpcionesHueco {
        val ordenadas = Sugerencias.ordenar(estado.value.recetas.values, fecha, franja, historial, temporada)
        val sugeridas = Sugerencias.sugerencias(ordenadas, franja)
        val ids = sugeridas.mapTo(HashSet()) { it.receta.id }
        return OpcionesHueco(sugeridas, ordenadas.filter { it.receta.id !in ids })
    }

    val compraActual: StateFlow<EstadoCompraMenu> = combine(
        compra.observarLista(), compra.observarCatalogo(), compra.observarSecciones(),
    ) { items, catalogo, secciones ->
        EstadoCompraMenu(items, catalogo, secciones.firstOrNull { it.id == "varios" }?.id ?: secciones.lastOrNull()?.id ?: "varios")
    }
        .catch { emit(EstadoCompraMenu()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoCompraMenu())

    // ─── fotos grandes ───

    private val cacheFotos = CacheFotos(viewModelScope, recetas)

    /** Fotos grandes (recetaId → imagen) de las recetas de la semana. Mientras no llegan se usa la miniatura. */
    val fotos: StateFlow<Map<String, ImageBitmap>> = cacheFotos.fotos

    init {
        viewModelScope.launch {
            estado.collect { e ->
                e.dias.flatMap { listOfNotNull(it.comida?.recetaId, it.cena?.recetaId) }.distinct()
                    .filter { e.recetas[it]?.tieneFoto == true }
                    .forEach(cacheFotos::pedir)
            }
        }
    }

    // ─── semana ───

    fun semanaAnterior() { semana.value = semana.value.anterior() }
    fun semanaSiguiente() { semana.value = semana.value.siguiente() }
    fun irAHoy() { semana.value = SemanaMenu.de(LocalDate.now(), inicioSemana) }

    // ─── huecos ───

    /** Última acción deshacible (vaciar o cambiar un hueco, mover un plato). */
    val deshacer = Deshacer()

    fun guardar(fecha: LocalDate, franja: Franja, hueco: Hueco?) {
        val dia = estado.value.dias.firstOrNull { it.fecha == fecha }
        val antes = if (franja == Franja.COMIDA) dia?.comida else dia?.cena
        menu.guardarHueco(fecha, franja, hueco)
        // Cuenta el uso para que las recetas habituales salgan primero.
        val contada = hueco?.recetaId?.takeIf { hueco.tipo == TipoHueco.RECETA && it != antes?.recetaId }
        contada?.let { recetas.contarUso(it, franja) }
        // Si había algo y se ha quitado o sustituido, se puede deshacer (también el uso contado).
        if (antes != null && antes != hueco) {
            val que = "la ${franja.etiqueta.lowercase()} del ${nombreDia(fecha)}"
            deshacer.ofrecer(if (hueco == null) "Vaciada $que" else "Cambiada $que") {
                menu.guardarHueco(fecha, franja, antes)
                contada?.let { recetas.contarUso(it, franja, cuanto = -1) }
            }
        }
    }

    /**
     * Mueve el plato `hueco` (que estaba en `origen`) a `destino`. Si en el destino había otro plato,
     * se intercambian. El destino tiene que estar en la semana que se ve; el origen puede ser de otra.
     */
    fun mover(origen: Edicion, hueco: Hueco, destino: Edicion) {
        if (origen == destino) return
        val dia = estado.value.dias.firstOrNull { it.fecha == destino.fecha }
        val enDestino = if (destino.franja == Franja.COMIDA) dia?.comida else dia?.cena
        menu.mover(origen.fecha, origen.franja, enDestino, destino.fecha, destino.franja, hueco)
        val plato = hueco.texto.ifBlank { "el plato" }
        val texto = (if (enDestino != null) "Intercambiado «$plato» con " else "Movido «$plato» a ") +
            "la ${destino.franja.etiqueta.lowercase()} del ${nombreDia(destino.fecha)}"
        // Deshacer = cada plato a su sitio de antes.
        deshacer.ofrecer(texto) { menu.mover(origen.fecha, origen.franja, hueco, destino.fecha, destino.franja, enDestino) }
    }

    /** «miércoles 16». */
    private fun nombreDia(fecha: LocalDate) =
        "${fecha.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, DatosCabecera.ES)} ${fecha.dayOfMonth}"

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
    fun enLaCompra(ing: Ingrediente): Boolean = compra.estaEnLista(ing, compraActual.value.items)

    fun anadirALaCompra(ingredientes: List<Ingrediente>) {
        val c = compraActual.value
        compra.anadirIngredientes(ingredientes, c.items, c.catalogo, c.seccionVarios)
    }

    companion object {
        fun factory(hogarId: String, inicioSemana: InicioSemana) = viewModelFactory {
            initializer {
                val c = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container
                val d = c.datosDe(hogarId)
                MenuViewModel(d.menu, d.recetas, d.compra, c.temporada, inicioSemana)
            }
        }
    }
}
