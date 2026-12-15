package com.juangarciaoro.elpalomar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juangarciaoro.elpalomar.data.HogarResumen
import com.juangarciaoro.elpalomar.ui.hogar.SinHogarScreen
import com.juangarciaoro.elpalomar.ui.login.LoginScreen
import com.juangarciaoro.elpalomar.ui.navigation.AppPrincipal
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors

/** Raíz de la UI: decide entre arranque, login, "sin hogar" y la app con hogar. */
@Composable
fun PalomarRoot(vm: AppViewModel) {
    val estado by vm.estado.collectAsStateWithLifecycle()
    val context = LocalContext.current
    when (val e = estado) {
        EstadoApp.Cargando -> Box(Modifier.fillMaxSize().background(PalomarColors.Cobalto))
        EstadoApp.SinSesion -> LoginScreen(onEntrar = vm::entrarConGoogle)
        is EstadoApp.SinHogar -> {
            val ids = e.perfil?.hogarIds.orEmpty()
            val otros by produceState(emptyList<HogarResumen>(), ids) { value = vm.nombresDeHogares(ids) }
            SinHogarScreen(
                nombreUsuario = e.perfil?.nombre ?: e.usuario.nombre.orEmpty(),
                otrosHogares = otros,
                onCrear = vm::crearHogar,
                onUnirse = vm::unirse,
                onActivar = vm::activarHogar,
                onSalirDeSesion = { vm.salir(context) },
            )
        }
        is EstadoApp.ConHogar -> AppPrincipal(estado = e, vm = vm)
    }
}
