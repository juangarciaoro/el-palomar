package com.juangarciaoro.elpalomar.ui.hogar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juangarciaoro.elpalomar.data.HogarResumen
import com.juangarciaoro.elpalomar.ui.Resultado
import com.juangarciaoro.elpalomar.ui.components.BotonPrincipal
import com.juangarciaoro.elpalomar.ui.components.BotonSecundario
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.CampoTexto
import com.juangarciaoro.elpalomar.ui.components.EnMayusculas
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.components.TituloSeccion
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import kotlinx.coroutines.launch

/**
 * Crear un hogar o unirse a uno con un código de invitación.
 * Aparece cuando el usuario no tiene hogar activo y también desde Ajustes ("otro hogar").
 *
 * @param otrosHogares hogares a los que ya pertenece y puede activar.
 * @param onVolver si no es null, se muestra el botón de volver (venimos de Ajustes).
 * @param onSalirDeSesion si no es null, se ofrece cerrar sesión (pantalla inicial sin hogar).
 */
@Composable
fun SinHogarScreen(
    nombreUsuario: String,
    otrosHogares: List<HogarResumen>,
    onCrear: suspend (String) -> Resultado,
    onUnirse: suspend (String) -> Resultado,
    onActivar: (String) -> Unit,
    onVolver: (() -> Unit)? = null,
    onSalirDeSesion: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var nombreHogar by remember { mutableStateOf("") }
    var codigo by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun lanzar(accion: suspend () -> Resultado) {
        if (ocupado) return
        ocupado = true
        error = null
        scope.launch {
            when (val r = accion()) {
                is Resultado.Error -> error = r.mensaje
                Resultado.Ok -> onVolver?.invoke()
                Resultado.Cancelado -> Unit
            }
            ocupado = false
        }
    }

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal).windowInsetsPadding(WindowInsets.navigationBars).imePadding()) {
        Cabecera(
            titulo = if (onVolver == null) "Tu hogar" else "Otro hogar",
            subtitulo = if (nombreUsuario.isBlank()) "El Palomar" else "Hola, $nombreUsuario",
            navegacion = onVolver?.let { volver ->
                {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(48.dp).semantics { contentDescription = "Volver" }
                            .clickable(role = Role.Button, onClick = volver),
                    ) { Iconos.Volver(PalomarColors.SobreMarca) }
                }
            },
        )
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            if (onVolver == null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "La compra, el menú y las recetas se comparten entre las personas de un hogar. Crea el tuyo o únete al de alguien con su código.",
                    style = PalomarType.Cuerpo, color = PalomarColors.Secundario,
                )
            }

            if (otrosHogares.isNotEmpty()) {
                TituloSeccion("Tus hogares")
                otrosHogares.forEach { h ->
                    Text(
                        h.nombre,
                        style = PalomarType.Cuerpo,
                        color = PalomarColors.Tinta,
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onActivar(h.id) }.padding(vertical = 14.dp),
                    )
                    Separador()
                }
            }

            TituloSeccion("Unirme con un código")
            Text("Pídeselo a alguien del hogar: lo crea en Ajustes → Invitar.", style = PalomarType.Nota, color = PalomarColors.Secundario)
            Spacer(Modifier.height(10.dp))
            CampoTexto(
                valor = codigo,
                // Se guarda tal cual (solo se limita la longitud); se ve en mayúsculas y se normaliza al comprobarlo.
                onCambio = { if (it.length <= 6) codigo = it },
                etiqueta = "Código de 6 caracteres",
                estilo = PalomarType.Numero.copy(fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = 6.sp),
                mayusculas = KeyboardCapitalization.Characters,
                transformacion = EnMayusculas,
                onListo = { lanzar { onUnirse(codigo) } },
            )
            Spacer(Modifier.height(10.dp))
            BotonPrincipal("Unirme", onClick = { lanzar { onUnirse(codigo) } }, enabled = !ocupado && codigo.length == 6, modifier = Modifier.fillMaxWidth())

            TituloSeccion("Crear un hogar nuevo")
            CampoTexto(nombreHogar, { nombreHogar = it.take(40) }, "Nombre del hogar", onListo = { lanzar { onCrear(nombreHogar) } })
            Spacer(Modifier.height(10.dp))
            BotonSecundario("Crear hogar", onClick = { lanzar { onCrear(nombreHogar) } }, modifier = Modifier.fillMaxWidth())

            if (error != null) {
                Spacer(Modifier.height(16.dp))
                Text(error!!, style = PalomarType.Cuerpo, color = PalomarColors.Almagra)
            }

            if (onSalirDeSesion != null) {
                Spacer(Modifier.height(32.dp))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(
                        "CERRAR SESIÓN",
                        style = PalomarType.Etiqueta,
                        color = PalomarColors.Secundario,
                        modifier = Modifier.clickable(role = Role.Button, onClick = onSalirDeSesion).padding(14.dp),
                    )
                }
            }
        }
    }
}
