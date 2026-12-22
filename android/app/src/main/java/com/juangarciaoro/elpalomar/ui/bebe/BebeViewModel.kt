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
import com.juangarciaoro.elpalomar.data.modelo.InformeBebe
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Prueba
import com.juangarciaoro.elpalomar.data.modelo.Sueno
import com.juangarciaoro.elpalomar.data.modelo.Toma
import com.juangarciaoro.elpalomar.ui.components.Deshacer
import com.juangarciaoro.elpalomar.widget.actualizarWidgetsBebe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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

/** En qué va el informe en PDF. */
sealed interface EstadoInforme {
    data object Nada : EstadoInforme
    data object Creando : EstadoInforme
    data class Listo(val fichero: java.io.File) : EstadoInforme
    data object Error : EstadoInforme
}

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
    val suenoEnCurso: Sueno? get() = EstadisticasSueno.enCurso(suenos)
    fun tomasDe(fecha: LocalDate): DiaTomas = EstadisticasTomas.dia(fecha, tomas, zona)
    fun suenoDe(fecha: LocalDate): DiaSueno = EstadisticasSueno.dia(fecha, suenos, ahora, zona)
    /** La semana que acaba `semanasAtras` semanas antes de hoy (0 = hoy y los 6 días anteriores). */
    fun semanaTomas(semanasAtras: Int = 0): List<DiaTomas> = EstadisticasTomas.semana(hoy.minusWeeks(semanasAtras.toLong()), tomas, zona)
    fun semanaSueno(semanasAtras: Int = 0): List<DiaSueno> = EstadisticasSueno.semana(hoy.minusWeeks(semanasAtras.toLong()), suenos, ahora, zona)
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

    /**
     * 29 días atrás: las 4 semanas de «La semana» (hoy y 27 días antes) y la víspera del primero,
     * para su primer intervalo entre tomas y su noche.
     */
    private val desde: Instant = LocalDate.now().minusDays(DIAS_CARGADOS).atStartOfDay(ZoneId.systemDefault()).toInstant()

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

    // ─── informe en PDF ───

    private val _informe = MutableStateFlow<EstadoInforme>(EstadoInforme.Nada)
    val informe: StateFlow<EstadoInforme> = _informe.asStateFlow()

    /**
     * Crea el informe desde `desde` hasta hoy. Lee las tomas y sueños de esas fechas de una vez
     * (pueden ser más de las que tiene cargadas la pantalla) y dibuja el PDF fuera del hilo de la pantalla.
     */
    fun crearInforme(desde: LocalDate, titulo: String, edad: String?) {
        if (_informe.value == EstadoInforme.Creando) return
        _informe.value = EstadoInforme.Creando
        viewModelScope.launch {
            val zona = ZoneId.systemDefault()
            val hoy = LocalDate.now()
            // La víspera también: para el primer intervalo entre tomas y la primera noche.
            val inicio = desde.minusDays(1).atStartOfDay(zona).toInstant()
            val fichero = runCatching {
                val tomas = repo.leerTomas(inicio)
                val suenos = repo.leerSuenos(inicio)
                withContext(Dispatchers.Default) {
                    val datos = InformeBebe.calcular(desde, hoy, tomas, suenos, estado.value.alimentos, Instant.now(), zona)
                    InformePdf.crear(aplicacion, datos, titulo, edad)
                }
            }.onFailure { android.util.Log.w("Bebe", "No se pudo crear el informe", it) }.getOrNull()
            _informe.value = fichero?.let { EstadoInforme.Listo(it) } ?: EstadoInforme.Error
        }
    }

    fun informeAtendido() {
        _informe.value = EstadoInforme.Nada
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
        /** Días hacia atrás que se pueden ver en la vista del día (hoy y los 6 anteriores). */
        const val DIAS_ATRAS = 6
        /** Semanas hacia atrás en «La semana» (la actual y 3 más). */
        const val SEMANAS_ATRAS = 3
        private const val DIAS_CARGADOS = 7L * (SEMANAS_ATRAS + 1) + 1
        private val DIA = DateTimeFormatter.ofPattern("d/M")

        fun factory(hogarId: String, quien: String) = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp
                BebeViewModel(app.container.datosDe(hogarId).bebe, quien, app)
            }
        }
    }
}
