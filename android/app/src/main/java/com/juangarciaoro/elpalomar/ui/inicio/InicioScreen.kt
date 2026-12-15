package com.juangarciaoro.elpalomar.ui.inicio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.CuerpoPendiente
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

@Composable
fun InicioScreen(cab: DatosCabecera, onAbrirAjustes: () -> Unit) {
    Column {
        Cabecera(
            titulo = "Hola, ${cab.nombreUsuario.split(' ').firstOrNull().orEmpty()}".trimEnd(',', ' '),
            subtitulo = cab.subtitulo,
            accion = {
                // Baldosa con las iniciales: abre Ajustes.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .rotate(-2f)
                        .size(52.dp)
                        .background(PalomarColors.Albero)
                        .semantics { contentDescription = "Ajustes" }
                        .clickable(onClick = onAbrirAjustes),
                ) {
                    Text(cab.iniciales, style = PalomarType.Numero.copy(fontSize = 24.sp), color = PalomarColors.Tinta)
                }
            },
        )
        CuerpoPendiente(
            seccion = "Hoy",
            descripcion = "Aquí verás el menú de hoy y de mañana. Llega con el Menú semanal (Fase 3).",
        )
    }
}
