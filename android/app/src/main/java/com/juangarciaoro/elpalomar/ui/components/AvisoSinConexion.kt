package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

/** Franja discreta que avisa de que no hay red (los cambios se envían al volver). */
@Composable
fun AvisoSinConexion(modifier: Modifier = Modifier) {
    Text(
        "Sin conexión · se enviará todo al volver la red",
        style = PalomarType.Subtitulo,
        color = PalomarColors.SobreAlbero,
        modifier = modifier
            .fillMaxWidth()
            .background(PalomarColors.Albero)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
