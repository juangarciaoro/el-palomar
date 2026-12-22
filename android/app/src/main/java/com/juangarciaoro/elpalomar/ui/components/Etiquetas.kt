package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

/** Opción seleccionable con borde recto (secciones, filtros…). */
@Composable
fun Opcion(texto: String, seleccionada: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .semantics { selected = seleccionada }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .defaultMinSize(minHeight = 44.dp)
            .background(if (seleccionada) PalomarColors.Cobalto else PalomarColors.Cal)
            .border(2.dp, PalomarColors.Cobalto)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(texto.uppercase(), style = PalomarType.Etiqueta, color = if (seleccionada) PalomarColors.Cal else PalomarColors.Cobalto)
    }
}

/** Etiqueta amarilla tipo "cartel de precio" (unidades, contadores). */
@Composable
fun EtiquetaPrecio(
    texto: String,
    modifier: Modifier = Modifier,
    fondo: Color = PalomarColors.Albero,
    color: Color = PalomarColors.SobreAlbero,
    inclinada: Boolean = false,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(if (inclinada) Modifier.rotate(-2f) else Modifier)
            .background(fondo)
            .defaultMinSize(minWidth = 30.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(texto, style = PalomarType.Numero, color = color)
    }
}
