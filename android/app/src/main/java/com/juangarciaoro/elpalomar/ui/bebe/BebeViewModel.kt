package com.juangarciaoro.elpalomar.ui.bebe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.BebeRepository
import com.juangarciaoro.elpalomar.data.modelo.Alimento
import com.juangarciaoro.elpalomar.data.modelo.Cara
import com.juangarciaoro.elpalomar.data.modelo.DiaSueno
import com.juangarciaoro.elpalomar.data.modelo.DiaTomas
import com.juangarciaoro.elpalomar.data.modelo.EstadisticasSueno
import com.juangarciaoro.elpalomar.data.modelo.EstadisticasTomas
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Prueba
import com.juangarciaoro.elpalomar.data.modelo.Sueno
import com.juangarciaoro.elpalomar.data.modelo.Toma
import com.juangarciaoro.elpalomar.ui.components.Deshacer
import com.juangarciaoro.elpalomar.widget.actualizarWidgetsBebe
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Lo que pintan las pantallas del bebé. */
data class EstadoBebe(
    val cargando: Boolean = true,
    val ahora: Instant = Instant.now(),
    val hoy: LocalDate = LocalDate.now(),
    val tomas: List<Toma> = emptyList(),
    val suenos: List<Sueno> = emptyList(),
    val alimentos: List<Alimento> = emptyList(),
) {
    val zona: ZoneId get() = ZoneId.systemDefault()
    val ultimaToma: Toma? get() = tomas.maxByOrNull { it.hora }
    val tomasHoy: DiaTomas get() = EstadisticasTomas.dia(hoy, tomas, zona)
    val semanaTomas: List<DiaTomas> get() = EstadisticasTomas.semana(hoy, tomas, zona)
    val suenoEnCurso: Sueno? get() = EstadisticasSueno.enCurso(suenos)
    val suenoHoy: DiaSueno get() = EstadisticasSueno.dia(hoy, suenos, ahora, zona)
    val semanaSueno: List<DiaSueno> get() = EstadisticasSueno.semana(hoy, suenos, ahora, zona)
    /** Cuándo se despertó por última vez (si ahora está despierto). */
    val ultimoDespertar: Instant? get() = suenos.mapNotNull { it.fin }.maxOrNull()
}

/**
 * Tomas, sueño y alimentos del bebé (docs/PLAN-v2.2.md §12). Un reloj de 30 s mantiene al día
 * el «hace X min» y el sueño en curso; el día cambia solo a medianoche.
 */
class BebeViewModel(
    private val repo: BebeRepository,
    /** Nombre de quien usa la app: firma lo que apunta. */
    private val quien: String,
    private val aplicacion: android.content.Context,
) : ViewModel() {

    private val reloj: Flow<Instant> = flow {
        while (true) {
            emit(Instant.now())
            delay(30_000)
        }
    }

    /** Ocho días atrás: hoy, la semana y la víspera de su primer día (para el primer intervalo). */
    private val desde: Instant = LocalDate.now().minusDays(8).atStartOfDay(ZoneId.systemDefault()).toInstant()

    val estado: StateFlow<EstadoBebe> = combine(
        repo.observarTomas(desde).reintentar(),
        repo.observarSuenos(desde).reintentar(),
        repo.observarAlimentos().reintentar(),
        reloj,
    ) { tomas, suenos, alimentos, ahora ->
        EstadoBebe(false, ahora, ahora.atZone(ZoneId.systemDefault()).toLocalDate(), tomas, suenos, alimentos)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoBebe())

    val deshacer = Deshacer()

    /** Si una escucha falla (sin permiso un momento, red rara…), vuelve a intentarlo cada 10 s en vez de quedarse vacía para siempre. */
    private fun <T> Flow<List<T>>.reintentar(): Flow<List<T>> =
        onStart { emit(emptyList()) }.retryWhen { _, _ -> delay(10_000); true }

    /** Toma recién apuntada a la que se le pueden poner los ml (si el hogar los pide). */
    private val _tomaSinMl = MutableStateFlow<String?>(null)
    val tomaSinMl: StateFlow<String?> = _tomaSinMl.asStateFlow()

    private fun hora(i: Instant) = i.atZone(ZoneId.systemDefault()).format(HORA)

    /** Los widgets se pintan aparte: tras cada cambio se les avisa. */
    private fun refrescarWidgets() {
        viewModelScope.launch { actualizarWidgetsBebe(aplicacion) }
    }

    // ─── tomas ───

    fun comer(pedirMl: Boolean) {
        val ahora = Instant.now()
        val id = repo.anadirToma(ahora, quien)
        if (pedirMl) _tomaSinMl.value = id
        deshacer.ofrecer("Toma apuntada a las ${hora(ahora)}") {
            repo.borrarToma(id)
            if (_tomaSinMl.value == id) _tomaSinMl.value = null
            refrescarWidgets()
        }
        refrescarWidgets()
    }

    fun ponerMl(ml: Int?) {
        val id = _tomaSinMl.value ?: return
        _tomaSinMl.value = null
        if (ml != null) repo.ponerMl(id, ml)
    }

    fun borrarToma(t: Toma) {
        repo.borrarToma(t.id)
        deshacer.ofrecer("Borrada la toma de las ${hora(t.hora)}") { repo.restaurarToma(t); refrescarWidgets() }
        refrescarWidgets()
    }

    fun cambiarHoraToma(t: Toma, hora: Instant) {
        if (hora == t.hora) return
        repo.cambiarHoraToma(t.id, hora)
        deshacer.ofrecer("Toma movida a las ${hora(hora)}") { repo.cambiarHoraToma(t.id, t.hora); refrescarWidgets() }
        refrescarWidgets()
    }

    fun cambiarMlToma(t: Toma, ml: Int?) = repo.ponerMl(t.id, ml)

    // ─── sueño ───

    /** «Se ha dormido» o «Se ha despertado», según haya un sueño en curso. */
    fun alternarSueno() {
        val ahora = Instant.now()
        val enCurso = estado.value.suenoEnCurso
        if (enCurso != null) {
            repo.despertar(enCurso.id, ahora)
            deshacer.ofrecer("Se despertó a las ${hora(ahora)}") { repo.cambiarSueno(enCurso.id, enCurso.inicio, null); refrescarWidgets() }
        } else {
            val id = repo.dormir(ahora, quien)
            deshacer.ofrecer("Se durmió a las ${hora(ahora)}") { repo.borrarSueno(id); refrescarWidgets() }
        }
        refrescarWidgets()
    }

    fun borrarSueno(s: Sueno) {
        repo.borrarSueno(s.id)
        deshacer.ofrecer("Borrado el sueño de las ${hora(s.inicio)}") { repo.restaurarSueno(s); refrescarWidgets() }
        refrescarWidgets()
    }

    fun cambiarSueno(s: Sueno, inicio: Instant, fin: Instant?) {
        if (inicio == s.inicio && fin == s.fin) return
        repo.cambiarSueno(s.id, inicio, fin)
        deshacer.ofrecer("Horas del sueño cambiadas") { repo.cambiarSueno(s.id, s.inicio, s.fin); refrescarWidgets() }
        refrescarWidgets()
    }

    // ─── alimentos ───

    private fun buscar(nombre: String): Alimento? {
        val clave = Normalizacion.clave(nombre)
        return estado.value.alimentos.firstOrNull { Normalizacion.clave(it.nombre) == clave }
    }

    private fun nuevaPrueba(cara: Cara, reaccion: Boolean, nota: String? = null) =
        Prueba(UUID.randomUUID().toString().take(8), LocalDate.now(), cara, reaccion, nota?.trim()?.ifBlank { null })

    /** «¿Qué ha probado?» + una cara. Devuelve false si no hay nombre. */
    fun probar(nombre: String, cara: Cara): Boolean {
        val limpio = Normalizacion.limpiar(nombre)
        if (limpio.isEmpty()) return false
        val existente = buscar(limpio)
        val prueba = nuevaPrueba(cara, reaccion = false)
        val id = repo.probar(existente, limpio, prueba)
        val texto = existente?.nombre ?: Normalizacion.capitalizar(limpio)
        deshacer.ofrecer("Apuntado «$texto»: ${cara.texto.lowercase()}") {
            if (existente == null) repo.borrarAlimento(id) else repo.guardarPruebas(id, existente.pruebas)
        }
        return true
    }

    fun probarOtraVez(a: Alimento, cara: Cara, reaccion: Boolean, nota: String?) {
        repo.probar(a, a.nombre, nuevaPrueba(cara, reaccion, nota))
        deshacer.ofrecer("Apuntado: ${cara.texto.lowercase()}") { repo.guardarPruebas(a.id, a.pruebas) }
    }

    fun anadirPorProbar(nombre: String): Boolean {
        val limpio = Normalizacion.limpiar(nombre)
        if (limpio.isEmpty() || buscar(limpio) != null) return false
        repo.porProbar(limpio)
        return true
    }

    fun borrarPrueba(a: Alimento, p: Prueba) {
        repo.guardarPruebas(a.id, a.pruebas.filter { it.id != p.id })
        deshacer.ofrecer("Borrada la prueba del ${p.fecha.format(DIA)}") { repo.guardarPruebas(a.id, a.pruebas) }
    }

    fun cambiarReaccion(a: Alimento, p: Prueba, reaccion: Boolean, nota: String?) =
        repo.guardarPruebas(a.id, a.pruebas.map { if (it.id == p.id) it.copy(reaccion = reaccion, nota = nota?.trim()?.ifBlank { null }) else it })

    fun cambiarAlergeno(a: Alimento, alergeno: Boolean) = repo.cambiarAlergeno(a.id, alergeno)

    fun borrarAlimento(a: Alimento) {
        repo.borrarAlimento(a.id)
        deshacer.ofrecer("Borrado «${a.nombre}»") { repo.restaurarAlimento(a) }
    }

    companion object {
        val HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        private val DIA = DateTimeFormatter.ofPattern("d/M")

        fun factory(hogarId: String, quien: String) = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp
                BebeViewModel(app.container.datosDe(hogarId).bebe, quien, app)
            }
        }
    }
}
