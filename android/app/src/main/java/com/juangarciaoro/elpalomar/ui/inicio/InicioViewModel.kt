package com.juangarciaoro.elpalomar.ui.inicio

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
import com.juangarciaoro.elpalomar.data.modelo.Receta
import com.juangarciaoro.elpalomar.ui.components.CacheFotos
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class EstadoInicio(
    val cargando: Boolean = true,
    val hoy: DiaMenu = DiaMenu(LocalDate.now(), null, null),
    val manana: DiaMenu = DiaMenu(LocalDate.now().plusDays(1), null, null),
    /** Ayer, solo para marcar «REPITE» si hoy se come lo mismo (p. ej. el puchero). */
    val ayer: DiaMenu = DiaMenu(LocalDate.now().minusDays(1), null, null),
    val recetas: Map<String, Receta> = emptyMap(),
    /** Lo que queda por coger, ordenado por sección (como en Compra). */
    val pendientes: List<String> = emptyList(),
)

class InicioViewModel(
    menu: MenuRepository,
    recetas: RecetasRepository,
    compra: CompraRepository,
) : ViewModel() {

    // La fecha se fija al abrir la pantalla; si la app sigue abierta pasada la medianoche,
    // se actualiza la próxima vez que se cree el ViewModel (al volver a entrar).
    private val hoy = LocalDate.now()

    val estado: StateFlow<EstadoInicio> = combine(
        menu.observarRango(hoy.minusDays(1), hoy.plusDays(1)),
        recetas.observarRecetas(),
        compra.observarLista(),
        compra.observarSecciones(),
    ) { dias, rs, items, secciones ->
        val porFecha = dias.associateBy { it.fecha }
        val orden = secciones.withIndex().associate { (i, s) -> s.id to i }
        EstadoInicio(
            cargando = false,
            hoy = porFecha[hoy] ?: DiaMenu(hoy, null, null),
            manana = porFecha[hoy.plusDays(1)] ?: DiaMenu(hoy.plusDays(1), null, null),
            ayer = porFecha[hoy.minusDays(1)] ?: DiaMenu(hoy.minusDays(1), null, null),
            recetas = rs.associateBy { it.id },
            pendientes = items.filter { !it.cogido }
                .sortedWith(compareBy({ orden[it.seccionId] ?: Int.MAX_VALUE }, { it.nombre }))
                .map { it.nombre },
        )
    }
        .catch { emit(EstadoInicio(cargando = false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoInicio())

    // ─── fotos grandes (las mismas que en el Menú) ───

    private val cacheFotos = CacheFotos(viewModelScope, recetas)
    val fotos: StateFlow<Map<String, ImageBitmap>> = cacheFotos.fotos

    init {
        viewModelScope.launch {
            estado.collect { e ->
                listOf(e.hoy, e.manana).flatMap { listOfNotNull(it.comida?.recetaId, it.cena?.recetaId) }.distinct()
                    .filter { e.recetas[it]?.tieneFoto == true }
                    .forEach(cacheFotos::pedir)
            }
        }
    }

    companion object {
        fun factory(hogarId: String) = viewModelFactory {
            initializer {
                val d = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container.datosDe(hogarId)
                InicioViewModel(d.menu, d.recetas, d.compra)
            }
        }
    }
}
