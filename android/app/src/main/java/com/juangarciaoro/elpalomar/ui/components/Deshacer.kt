package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Acción recién hecha que se puede deshacer durante unos segundos. */
data class AccionDeshacer(val texto: String, val deshacer: () -> Unit, val id: Long)

/**
 * La última acción deshacible de una pantalla. El ViewModel llama a [ofrecer] tras hacer algo
 * (quitar, vaciar, mover…) y la pantalla la enseña con [AvisoDeshacer]. Solo se guarda la última.
 */
class Deshacer {
    private val _actual = MutableStateFlow<AccionDeshacer?>(null)
    val actual: StateFlow<AccionDeshacer?> = _actual
    private var contador = 0L

    fun ofrecer(texto: String, deshacer: () -> Unit) {
        _actual.value = AccionDeshacer(texto, deshacer, ++contador)
    }

    fun deshacer() {
        val a = _actual.value ?: return
        _actual.value = null
        a.deshacer()
    }

    /** Quita el aviso si sigue siendo el mismo (no borra uno más nuevo). */
    fun descartar(id: Long) {
        if (_actual.value?.id == id) _actual.value = null
    }
}

/** Cuánto se queda a la vista el aviso. */
private const val DURACION_MS = 5_000L

/** Franja oscura abajo: «Quitado «Leche»   DESHACER». Desaparece sola a los 5 s. */
@Composable
fun AvisoDeshacer(deshacer: Deshacer, modifier: Modifier = Modifier) {
    val accion by deshacer.actual.collectAsStateWithLifecycle()
    val a = accion ?: return
    LaunchedEffect(a.id) {
        delay(DURACION_MS)
        deshacer.descartar(a.id)
    }
    Row(
        modifier.fillMaxWidth().background(PalomarColors.Barra).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            a.texto, style = PalomarType.Cuerpo.copy(fontSize = 15.sp), color = PalomarColors.SobreMarca,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 10.dp),
        )
        Text(
            "DESHACER", style = PalomarType.Boton, color = PalomarColors.Albero,
            modifier = Modifier.clickable(role = Role.Button, onClick = deshacer::deshacer).padding(horizontal = 12.dp, vertical = 14.dp),
        )
    }
}
