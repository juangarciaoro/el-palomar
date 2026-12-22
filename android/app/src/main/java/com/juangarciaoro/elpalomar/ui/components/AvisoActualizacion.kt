package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

/** Franja que aparece cuando ya se ha descargado una versión nueva: «Reiniciar» la instala. */
@Composable
fun AvisoActualizacion(onReiniciar: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().background(PalomarColors.Barra).heightIn(min = 48.dp),
    ) {
        Text(
            "Versión nueva descargada",
            style = PalomarType.Cuerpo, color = PalomarColors.SobreMarca,
            modifier = Modifier.weight(1f).padding(start = 16.dp),
        )
        Text(
            "REINICIAR",
            style = PalomarType.Boton, color = PalomarColors.Albero,
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onReiniciar)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}
