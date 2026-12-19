package com.juangarciaoro.elpalomar.ui.hogar

import com.juangarciaoro.elpalomar.data.modelo.ConfigBebe
import com.juangarciaoro.elpalomar.data.modelo.InicioSemana
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.HogarRepository
import com.juangarciaoro.elpalomar.data.HogarResumen
import com.juangarciaoro.elpalomar.data.Invitacion
import com.juangarciaoro.elpalomar.data.Miembro
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Gestión del hogar activo (desde Ajustes): miembros, invitaciones y nombre.
 * Se crea con la clave del hogar, así que cambiar de hogar crea uno nuevo.
 */
class HogarViewModel(
    private val repo: HogarRepository,
    private val hogarId: String,
    private val uid: String,
    duenoId: String?,
    hogarIds: List<String>,
) : ViewModel() {

    val miembros: StateFlow<List<Miembro>> = repo.observarMiembros(hogarId, duenoId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val invitaciones: StateFlow<List<Invitacion>> = repo.observarInvitaciones(hogarId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _misHogares = MutableStateFlow<List<HogarResumen>>(emptyList())
    val misHogares: StateFlow<List<HogarResumen>> = _misHogares.asStateFlow()

    private val _generando = MutableStateFlow(false)
    val generando: StateFlow<Boolean> = _generando.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        if (hogarIds.size > 1) viewModelScope.launch { _misHogares.value = repo.nombresDe(hogarIds) }
    }

    fun invitar() {
        if (_generando.value) return
        viewModelScope.launch {
            _generando.value = true
            _error.value = null
            runCatching { repo.crearInvitacion(hogarId, uid) }
                .onFailure { _error.value = "No se pudo crear el código. ¿Hay conexión?" }
            _generando.value = false
        }
    }

    fun revocar(codigo: String) = repo.revocar(codigo)
    fun renombrar(nombre: String) { if (nombre.isNotBlank()) repo.renombrar(hogarId, nombre) }
    fun cambiarInicioSemana(inicio: InicioSemana) = repo.cambiarInicioSemana(hogarId, inicio)
    fun cambiarBebe(config: ConfigBebe) = repo.cambiarBebe(hogarId, config)
    fun expulsar(miembro: Miembro) = repo.expulsar(hogarId, miembro.uid)

    companion object {
        fun factory(hogarId: String, uid: String, duenoId: String?, hogarIds: List<String>) = viewModelFactory {
            initializer {
                val c = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container
                HogarViewModel(c.hogares, hogarId, uid, duenoId, hogarIds)
            }
        }
    }
}
