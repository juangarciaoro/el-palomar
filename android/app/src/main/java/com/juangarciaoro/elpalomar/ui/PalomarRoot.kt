package com.juangarciaoro.elpalomar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juangarciaoro.elpalomar.ui.login.LoginScreen
import com.juangarciaoro.elpalomar.ui.navigation.AppPrincipal
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors

/** Raíz de la UI: decide entre arranque, login y la app con sesión. */
@Composable
fun PalomarRoot(vm: AppViewModel) {
    val estado by vm.estado.collectAsStateWithLifecycle()
    when (val e = estado) {
        EstadoApp.Cargando -> Box(Modifier.fillMaxSize().background(PalomarColors.Cobalto))
        EstadoApp.SinSesion -> LoginScreen(onEntrar = vm::entrarConGoogle)
        is EstadoApp.ConSesion -> AppPrincipal(estado = e, onSalir = vm::salir)
    }
}
