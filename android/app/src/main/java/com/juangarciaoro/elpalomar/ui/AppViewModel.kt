package com.juangarciaoro.elpalomar.ui

import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.CuentaRepository
import com.juangarciaoro.elpalomar.data.ErrorInvitacion
import com.juangarciaoro.elpalomar.data.HogarRepository
import com.juangarciaoro.elpalomar.data.Perfil
import com.juangarciaoro.elpalomar.data.PerfilRepository
import com.juangarciaoro.elpalomar.data.SesionRepository
import com.juangarciaoro.elpalomar.data.Usuario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface EstadoApp {
    /** Aún no sabemos si hay sesión o perfil (se mantiene la pantalla de arranque). */
    data object Cargando : EstadoApp
    data object SinSesion : EstadoApp

    /** Con sesión pero sin hogar activo: hay que crear uno o unirse con un código. */
    data class SinHogar(val usuario: Usuario, val perfil: Perfil?) : EstadoApp

    /** Situación normal: sesión y hogar activo. */
    data class ConHogar(val usuario: Usuario, val perfil: Perfil) : EstadoApp {
        val hogarId: String get() = perfil.hogarId!!
    }
}

/** Progreso de «Borrar mi cuenta». Vive en el AppViewModel porque las pantallas cambian mientras se borra. */
sealed interface EstadoBorrado {
    data object Nada : EstadoBorrado
    data object Borrando : EstadoBorrado
    data class Fallo(val mensaje: String) : EstadoBorrado
}

/** Resultado de una acción que puede fallar con un mensaje para el usuario. */
sealed interface Resultado {
    data object Ok : Resultado
    data object Cancelado : Resultado
    data class Error(val mensaje: String) : Resultado
}

/** ViewModel de nivel app: sesión, perfil y hogar activo. Lo comparten la Activity y las pantallas. */
class AppViewModel(
    private val sesion: SesionRepository,
    private val perfiles: PerfilRepository,
    private val hogares: HogarRepository,
    private val cuenta: CuentaRepository,
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val estado: StateFlow<EstadoApp> = sesion.usuario
        .flatMapLatest { u ->
            if (u == null) flowOf(EstadoApp.SinSesion)
            else perfiles.observar(u.uid).map { p ->
                if (p?.hogarId != null) EstadoApp.ConHogar(u, p) else EstadoApp.SinHogar(u, p)
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, EstadoApp.Cargando)

    /**
     * Enlace compartido desde otra app (TikTok, Instagram…) pendiente de convertirse en receta.
     * Espera aquí hasta que haya sesión y hogar; entonces AppPrincipal abre «Nueva receta» y lo consume.
     */
    private val _enlaceCompartido = MutableStateFlow<String?>(null)
    val enlaceCompartido: StateFlow<String?> = _enlaceCompartido

    fun recibirEnlace(enlace: String) { _enlaceCompartido.value = enlace }
    fun enlaceAtendido() { _enlaceCompartido.value = null }

    /** Sitio de la app pedido desde un widget (ver widget/Comun.kt, Destino). Lo consume AppPrincipal. */
    private val _destino = MutableStateFlow<String?>(null)
    val destino: StateFlow<String?> = _destino

    fun recibirDestino(destino: String) { _destino.value = destino }
    fun destinoAtendido() { _destino.value = null }

    init {
        // Quien entra por primera vez (sin pasar por la v1) necesita su documento users/{uid}.
        viewModelScope.launch { sesion.usuario.filterNotNull().collect { perfiles.asegurarPerfil(it) } }
    }

    private val uid: String? get() = when (val e = estado.value) {
        is EstadoApp.ConHogar -> e.usuario.uid
        is EstadoApp.SinHogar -> e.usuario.uid
        else -> null
    }

    // ─── sesión ───

    suspend fun entrarConGoogle(context: Context): Resultado = try {
        val token = sesion.pedirTokenGoogle(context)
        sesion.entrarConTokenGoogle(token)
        Resultado.Ok
    } catch (e: GetCredentialCancellationException) {
        Resultado.Cancelado
    } catch (e: NoCredentialException) {
        Resultado.Error("No hay ninguna cuenta de Google en este móvil.")
    } catch (e: Exception) {
        Resultado.Error("No se pudo entrar: ${e.message ?: e.javaClass.simpleName}")
    }

    fun salir(context: Context) {
        viewModelScope.launch { sesion.salir(context) }
    }

    private val _borrado = MutableStateFlow<EstadoBorrado>(EstadoBorrado.Nada)
    val borrado: StateFlow<EstadoBorrado> = _borrado

    /**
     * Borra la cuenta y todo lo suyo (ver CuentaRepository). Necesita conexión.
     * Se ejecuta en el scope del ViewModel: al salir del hogar la pantalla de Ajustes desaparece,
     * y si el borrado dependiera de ella se cortaría a medias.
     */
    fun borrarCuenta(context: Context) {
        if (_borrado.value == EstadoBorrado.Borrando) return
        _borrado.value = EstadoBorrado.Borrando
        viewModelScope.launch {
            _borrado.value = when (val r = ejecutarBorrado(context)) {
                is Resultado.Error -> EstadoBorrado.Fallo(r.mensaje)
                else -> EstadoBorrado.Nada // hecho (la sesión se cierra sola) o cancelado por el usuario
            }
        }
    }

    fun avisoBorradoVisto() { _borrado.value = EstadoBorrado.Nada }

    private suspend fun ejecutarBorrado(context: Context): Resultado {
        val perfil = when (val e = estado.value) {
            is EstadoApp.ConHogar -> e.perfil
            is EstadoApp.SinHogar -> e.perfil
            else -> null
        }
        val hogarIds = perfil?.hogarIds.orEmpty() + listOfNotNull(perfil?.hogarId)
        return try {
            cuenta.borrarCuenta(context, hogarIds)
            Resultado.Ok
        } catch (ex: GetCredentialCancellationException) {
            Resultado.Cancelado
        } catch (ex: Exception) {
            Resultado.Error("No se pudo borrar la cuenta. Comprueba la conexión y vuelve a intentarlo.")
        }
    }

    // ─── hogar ───

    suspend fun crearHogar(nombre: String): Resultado {
        val u = uid ?: return Resultado.Error("No hay sesión.")
        if (nombre.isBlank()) return Resultado.Error("Ponle un nombre al hogar.")
        return runCatching { hogares.crearHogar(nombre, u) }
            .fold({ Resultado.Ok }, { Resultado.Error("No se pudo crear el hogar. ¿Hay conexión?") })
    }

    suspend fun unirse(codigo: String): Resultado {
        val u = uid ?: return Resultado.Error("No hay sesión.")
        return try {
            hogares.unirse(codigo, u)
            Resultado.Ok
        } catch (e: ErrorInvitacion) {
            Resultado.Error(e.message ?: "Código no válido.")
        } catch (e: Exception) {
            Resultado.Error("No se pudo entrar en el hogar. ¿Hay conexión?")
        }
    }

    suspend fun nombresDeHogares(ids: List<String>) = hogares.nombresDe(ids)

    fun activarHogar(hogarId: String) {
        uid?.let { hogares.activar(it, hogarId) }
    }

    /** Sale del hogar activo. Si pertenece a otro, pasa a ese; si no, a la pantalla de "sin hogar". */
    fun salirDelHogar() {
        val e = estado.value as? EstadoApp.ConHogar ?: return
        val otro = e.perfil.hogarIds.firstOrNull { it != e.hogarId }
        hogares.salir(e.hogarId, e.usuario.uid, otro)
    }

    fun cambiarMiNombre(nombre: String) {
        if (nombre.isNotBlank()) uid?.let { perfiles.cambiarNombre(it, nombre) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp).container
                AppViewModel(c.sesion, c.perfiles, c.hogares, c.cuenta)
            }
        }
    }
}
