package com.juangarciaoro.elpalomar.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val Esquinas = RoundedCornerShape(0.dp)

/**
 * Tema Material configurado con la identidad de El Palomar. Los componentes propios
 * (ui/components) usan PalomarColors y PalomarType directamente; este tema existe para
 * que los componentes de Material que usemos (campos de texto, diálogos…) no desentonen.
 */
@Composable
fun PalomarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = PalomarColors.Cobalto,
            onPrimary = PalomarColors.Cal,
            secondary = PalomarColors.Albero,
            onSecondary = PalomarColors.Tinta,
            error = PalomarColors.Almagra,
            onError = PalomarColors.Cal,
            background = PalomarColors.Cal,
            onBackground = PalomarColors.Tinta,
            surface = PalomarColors.Cal,
            onSurface = PalomarColors.Tinta,
            onSurfaceVariant = PalomarColors.Secundario,
            outline = PalomarColors.Cobalto,
            outlineVariant = PalomarColors.Linea,
        ),
        typography = Typography(
            bodyLarge = PalomarType.Cuerpo,
            bodyMedium = PalomarType.Nota,
            labelLarge = PalomarType.Boton,
        ),
        shapes = Shapes(
            extraSmall = Esquinas, small = Esquinas, medium = Esquinas, large = Esquinas, extraLarge = Esquinas,
        ),
        content = content,
    )
}
