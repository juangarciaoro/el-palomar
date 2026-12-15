package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

private val Recto = RoundedCornerShape(0.dp)

/** Campo de texto con borde cobalto y esquinas rectas. */
@Composable
fun CampoTexto(
    valor: String,
    onCambio: (String) -> Unit,
    etiqueta: String,
    modifier: Modifier = Modifier,
    estilo: TextStyle = PalomarType.Cuerpo,
    mayusculas: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    transformacion: VisualTransformation = VisualTransformation.None,
    onListo: (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onCambio,
        visualTransformation = transformacion,
        label = { Text(etiqueta, style = PalomarType.Nota) },
        singleLine = true,
        textStyle = estilo,
        shape = Recto,
        keyboardOptions = KeyboardOptions(capitalization = mayusculas, imeAction = if (onListo != null) ImeAction.Done else ImeAction.Default),
        keyboardActions = KeyboardActions(onDone = { onListo?.invoke() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PalomarColors.Cobalto,
            unfocusedBorderColor = PalomarColors.Cobalto.copy(alpha = 0.5f),
            focusedLabelColor = PalomarColors.Cobalto,
            unfocusedLabelColor = PalomarColors.Secundario,
            cursorColor = PalomarColors.Cobalto,
            focusedTextColor = PalomarColors.Tinta,
            unfocusedTextColor = PalomarColors.Tinta,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Muestra el texto en mayúsculas sin cambiar lo que se ha escrito.
 * (Cambiarlo en onValueChange mientras el teclado compone una palabra hace que se pierdan letras.)
 */
val EnMayusculas = VisualTransformation { texto ->
    TransformedText(AnnotatedString(texto.text.uppercase()), OffsetMapping.Identity)
}

/** Cabecera de un bloque dentro de una pantalla: rombo + título de cartel. */
@Composable
fun TituloSeccion(texto: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = PalomarColors.Cobalto) {
    Row(
        modifier.padding(top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Rombo(color)
        Text(texto.uppercase(), style = PalomarType.Seccion, color = color, modifier = Modifier.semantics { heading() })
    }
}

/** Diálogo de confirmación para acciones que no se pueden deshacer. */
@Composable
fun DialogoConfirmar(
    titulo: String,
    mensaje: String,
    textoConfirmar: String,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        shape = Recto,
        containerColor = PalomarColors.Cal,
        title = { Text(titulo.uppercase(), style = PalomarType.Seccion, color = PalomarColors.Tinta) },
        text = { Text(mensaje, style = PalomarType.Cuerpo, color = PalomarColors.Secundario) },
        confirmButton = {
            TextButton(onClick = { onConfirmar(); onCancelar() }) {
                Text(textoConfirmar.uppercase(), style = PalomarType.Boton, color = PalomarColors.Almagra)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("CANCELAR", style = PalomarType.Boton, color = PalomarColors.Secundario) }
        },
    )
}

/** Diálogo para editar un texto corto (nombre del hogar, tu nombre…). */
@Composable
fun DialogoTexto(
    titulo: String,
    inicial: String,
    etiqueta: String,
    onGuardar: (String) -> Unit,
    onCancelar: () -> Unit,
) {
    var valor by remember { mutableStateOf(inicial) }
    AlertDialog(
        onDismissRequest = onCancelar,
        shape = Recto,
        containerColor = PalomarColors.Cal,
        title = { Text(titulo.uppercase(), style = PalomarType.Seccion, color = PalomarColors.Tinta) },
        text = {
            Column { CampoTexto(valor, { valor = it.take(40) }, etiqueta, onListo = { onGuardar(valor); onCancelar() }) }
        },
        confirmButton = {
            TextButton(enabled = valor.isNotBlank(), onClick = { onGuardar(valor); onCancelar() }) {
                Text("GUARDAR", style = PalomarType.Boton, color = PalomarColors.Cobalto)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("CANCELAR", style = PalomarType.Boton, color = PalomarColors.Secundario) }
        },
    )
}
