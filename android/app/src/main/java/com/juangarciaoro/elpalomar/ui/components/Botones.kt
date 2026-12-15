package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

private val Recto = RoundedCornerShape(0.dp)
private val Relleno = PaddingValues(horizontal = 20.dp, vertical = 12.dp)

/** Botón principal: bloque de color lleno, texto de cartel en mayúsculas. */
@Composable
fun BotonPrincipal(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fondo: Color = PalomarColors.Cobalto,
    contenido: Color = PalomarColors.Cal,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = Recto,
        contentPadding = Relleno,
        colors = ButtonDefaults.buttonColors(
            containerColor = fondo,
            contentColor = contenido,
            disabledContainerColor = fondo.copy(alpha = 0.5f),
            disabledContentColor = contenido.copy(alpha = 0.7f),
        ),
        modifier = modifier.defaultMinSize(minHeight = 52.dp),
    ) {
        Text(texto.uppercase(), style = PalomarType.Boton)
    }
}

/** Botón secundario: solo borde. Con color Almagra sirve para acciones destructivas. */
@Composable
fun BotonSecundario(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = PalomarColors.Cobalto,
) {
    OutlinedButton(
        onClick = onClick,
        shape = Recto,
        contentPadding = Relleno,
        border = BorderStroke(2.dp, color),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        modifier = modifier.defaultMinSize(minHeight = 52.dp),
    ) {
        Text(texto.uppercase(), style = PalomarType.Boton)
    }
}
