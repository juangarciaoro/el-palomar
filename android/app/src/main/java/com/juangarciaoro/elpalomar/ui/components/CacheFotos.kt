package com.juangarciaoro.elpalomar.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import com.juangarciaoro.elpalomar.data.RecetasRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fotos grandes de recetas (hogares/{h}/fotos/{id}), cargadas bajo demanda y guardadas en memoria.
 * Mientras una foto no llega, las pantallas muestran la miniatura de la receta.
 * Cada ViewModel que la usa le pasa su `viewModelScope`.
 */
class CacheFotos(private val scope: CoroutineScope, private val recetas: RecetasRepository) {
    private val _fotos = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val fotos: StateFlow<Map<String, ImageBitmap>> = _fotos.asStateFlow()
    private val pedidas = mutableSetOf<String>()

    /** Pide la foto de una receta (no hace nada si ya se pidió). */
    fun pedir(recetaId: String) {
        if (!pedidas.add(recetaId)) return
        scope.launch {
            val foto = runCatching { recetas.observarFoto(recetaId).first() }.getOrNull() ?: return@launch
            val imagen = withContext(Dispatchers.Default) { decodificarBase64(foto.base64, maxLado = 700) } ?: return@launch
            _fotos.update { it + (recetaId to imagen) }
        }
    }

    /** Olvida una foto (p. ej. tras cambiarla) para que se vuelva a cargar. */
    fun olvidar(recetaId: String) {
        pedidas.remove(recetaId)
        _fotos.update { it - recetaId }
    }
}
