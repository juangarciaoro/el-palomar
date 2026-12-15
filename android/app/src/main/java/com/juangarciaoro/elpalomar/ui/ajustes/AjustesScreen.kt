package com.juangarciaoro.elpalomar.ui.ajustes

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.EstadoApp
import com.juangarciaoro.elpalomar.ui.components.BotonSecundario
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

@Composable
fun AjustesScreen(estado: EstadoApp.ConSesion, onVolver: () -> Unit, onSalir: (Context) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)) {
        Cabecera(
            titulo = "Ajustes",
            subtitulo = estado.perfil?.hogarNombre ?: "El Palomar",
            navegacion = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Volver" }
                        .clickable(role = Role.Button, onClick = onVolver),
                ) { Iconos.Volver(PalomarColors.Cal) }
            },
        )
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Fila("Nombre", estado.perfil?.nombre ?: estado.usuario.nombre ?: "—")
            Fila("Correo", estado.usuario.email ?: "—")
            Fila("Hogar", estado.perfil?.hogarNombre ?: "Sin hogar")
        }
        Spacer(Modifier.weight(1f))
        BotonSecundario(
            texto = "Cerrar sesión",
            color = PalomarColors.Almagra,
            onClick = { onSalir(context) },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }
}

@Composable
private fun Fila(etiqueta: String, valor: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(etiqueta.uppercase(), style = PalomarType.Etiqueta, color = PalomarColors.Cobalto)
        Text(valor, style = PalomarType.Cuerpo, color = PalomarColors.Tinta)
    }
    Separador()
}
