package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

/**
 * Cuerpo provisional para pantallas aún no construidas (Fase 1).
 * Se elimina cuando cada pantalla tenga su contenido real.
 */
@Composable
fun CuerpoPendiente(seccion: String, descripcion: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Rombo(PalomarColors.Cobalto)
            Text(seccion.uppercase(), style = PalomarType.Seccion, color = PalomarColors.Cobalto)
        }
        Text(descripcion, style = PalomarType.Cuerpo, color = PalomarColors.Secundario)
    }
}
