package com.juangarciaoro.elpalomar.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import java.time.LocalTime

private val Esquinas = RoundedCornerShape(0.dp)

/**
 * Tema Material configurado con la identidad de El Palomar. Los componentes propios
 * (ui/components) usan PalomarColors y PalomarType directamente; este tema existe para
 * que los componentes de Material que usemos (campos de texto, diálogos…) no desentonen.
 *
 * También lleva el modo noche: cada medio minuto mira la hora y, al entrar o salir de la
 * franja de 22:00 a 9:00, cambia [PalomarColors.noche] (y con ello toda la app).
 */
@Composable
fun PalomarTheme(content: @Composable () -> Unit) {
    LaunchedEffect(Unit) {
        while (true) {
            PalomarColors.noche = esHoraDeNoche(LocalTime.now())
            delay(30_000)
        }
    }

    val noche = PalomarColors.noche

    // Iconos de la barra inferior del sistema: oscuros sobre el fondo blanco de día, claros de noche.
    // (Los de arriba ya son claros siempre: van sobre la cabecera, cobalto u oscura.)
    val vista = LocalView.current
    if (!vista.isInEditMode) {
        SideEffect {
            val ventana = (vista.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(ventana, vista).isAppearanceLightNavigationBars = !noche
        }
    }

    val colores = if (noche) {
        darkColorScheme(
            primary = PalomarColors.Cobalto,
            onPrimary = PalomarColors.Cal,
            secondary = PalomarColors.Albero,
            onSecondary = PalomarColors.SobreAlbero,
            error = PalomarColors.Almagra,
            onError = PalomarColors.Cal,
            background = PalomarColors.Cal,
            onBackground = PalomarColors.Tinta,
            surface = PalomarColors.Cal,
            onSurface = PalomarColors.Tinta,
            onSurfaceVariant = PalomarColors.Secundario,
            outline = PalomarColors.Cobalto,
            outlineVariant = PalomarColors.Linea,
            // Diálogos, menús y selectores de hora: la superficie de las cabeceras, algo más clara que el fondo.
            surfaceContainerLowest = PalomarColors.Cal,
            surfaceContainerLow = PalomarColors.Marca,
            surfaceContainer = PalomarColors.Marca,
            surfaceContainerHigh = PalomarColors.Marca,
            surfaceContainerHighest = PalomarColors.Linea,
            surfaceVariant = PalomarColors.Linea,
        )
    } else {
        lightColorScheme(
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
        )
    }

    MaterialTheme(
        colorScheme = colores,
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
