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
import com.juangarciaoro.elpalomar.data.Perfil
import com.juangarciaoro.elpalomar.data.PerfilRepository
import com.juangarciaoro.elpalomar.data.SesionRepository
import com.juangarciaoro.elpalomar.data.Usuario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface EstadoApp {
    /** Aún no sabemos si hay sesión (se mantiene la pantalla de arranque). */
    data object Cargando : EstadoApp
    data object SinSesion : EstadoApp
    data class ConSesion(val usuario: Usuario, val perfil: Perfil?) : EstadoApp
}

/** Resultado de un intento de login, para que la pantalla muestre el error si lo hay. */
sealed interface ResultadoLogin {
    data object Ok : ResultadoLogin
    data object Cancelado : ResultadoLogin
    data class Error(val mensaje: String) : ResultadoLogin
}

/** ViewModel de nivel app: sesión y perfil. Lo comparten la Activity y las pantallas. */
class AppViewModel(
    private val sesion: SesionRepository,
    private val perfiles: PerfilRepository,
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val estado: StateFlow<EstadoApp> = sesion.usuario
        .flatMapLatest { u ->
            if (u == null) flowOf(EstadoApp.SinSesion)
            else perfiles.observar(u.uid)
                .onStart { emit(null) }
                .map { EstadoApp.ConSesion(u, it) }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, EstadoApp.Cargando)

    suspend fun entrarConGoogle(context: Context): ResultadoLogin = try {
        val token = sesion.pedirTokenGoogle(context)
        sesion.entrarConTokenGoogle(token)
        ResultadoLogin.Ok
    } catch (e: GetCredentialCancellationException) {
        ResultadoLogin.Cancelado
    } catch (e: NoCredentialException) {
        ResultadoLogin.Error("no hay ninguna cuenta de Google en este móvil.")
    } catch (e: Exception) {
        ResultadoLogin.Error(e.message ?: e.javaClass.simpleName)
    }

    fun salir(context: Context) {
        viewModelScope.launch { sesion.salir(context) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp
                AppViewModel(app.container.sesion, app.container.perfiles)
            }
        }
    }
}
