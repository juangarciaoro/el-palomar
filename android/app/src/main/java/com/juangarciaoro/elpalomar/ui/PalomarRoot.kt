package com.juangarciaoro.elpalomar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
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

    // «Borrar mi cuenta»: mientras se borra las pantallas cambian (sale del hogar, luego de la sesión),
    // así que el aviso va aquí, por encima de todas.
    val borrado by vm.borrado.collectAsStateWithLifecycle()
    when (val b = borrado) {
        EstadoBorrado.Nada -> Unit
        EstadoBorrado.Borrando -> AlertDialog(
            onDismissRequest = {}, // no se puede cerrar a medias
            shape = RoundedCornerShape(0.dp),
            containerColor = PalomarColors.Cal,
            confirmButton = {},
            text = { Text("Borrando tu cuenta…", style = PalomarType.Cuerpo, color = PalomarColors.Tinta) },
        )
        is EstadoBorrado.Fallo -> AlertDialog(
            onDismissRequest = vm::avisoBorradoVisto,
            shape = RoundedCornerShape(0.dp),
            containerColor = PalomarColors.Cal,
            title = { Text("NO SE PUDO BORRAR", style = PalomarType.Seccion, color = PalomarColors.Tinta) },
            text = { Text(b.mensaje, style = PalomarType.Cuerpo, color = PalomarColors.Secundario) },
            confirmButton = {
                TextButton(onClick = vm::avisoBorradoVisto) { Text("ENTENDIDO", style = PalomarType.Boton, color = PalomarColors.Cobalto) }
            },
        )
    }
}
