package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType

data class Pestana(val ruta: String, val etiqueta: String)

/**
 * Barra inferior con las pestañas principales. La activa lleva encima una
 * baldosa amarilla (albero) y el texto en cobalto.
 */
@Composable
fun BarraPestanas(
    pestanas: List<Pestana>,
    actual: String?,
    onSeleccionar: (Pestana) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(PalomarColors.Cal)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(PalomarColors.Cobalto))
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            pestanas.forEach { p ->
                val activa = p.ruta == actual
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .semantics { selected = activa }
                        .clickable(role = Role.Tab) { onSeleccionar(p) },
                ) {
                    Box(
                        Modifier
                            .size(width = 30.dp, height = 6.dp)
                            .background(if (activa) PalomarColors.Albero else PalomarColors.Cal),
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        p.etiqueta.uppercase(),
                        style = PalomarType.Pestana,
                        color = if (activa) PalomarColors.Cobalto else PalomarColors.Secundario,
                    )
                }
            }
        }
    }
}
