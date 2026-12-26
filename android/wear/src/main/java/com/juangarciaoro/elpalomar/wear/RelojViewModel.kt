package com.juangarciaoro.elpalomar.wear

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.juangarciaoro.elpalomar.reloj.EstadoReloj
import com.juangarciaoro.elpalomar.reloj.Problema
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Lo que pintan las pantallas del reloj. */
data class PantallaReloj(
    /** Lo último que se sabe (puede venir guardado de otra vez). */
    val estado: EstadoReloj? = null,
    /** Pidiendo al móvil. */
    val cargando: Boolean = false,
    /** El móvil no contestó la última vez (se sigue enseñando lo guardado). */
    val problema: Problema? = null,
    /** Aviso corto tras una acción («Toma apuntada»). */
    val aviso: String? = null,
)

class RelojViewModel(app: Application) : AndroidViewModel(app) {
    private val _pantalla = MutableStateFlow(PantallaReloj(estado = Movil.ultimo(app)))
    val pantalla: StateFlow<PantallaReloj> = _pantalla.asStateFlow()

    /** Se llama cada vez que la app vuelve a primer plano (ver App en MainActivity). */
    fun refrescar() = pedir { Movil.estado(getApplication()) }

    /** Tocar un producto: se ve tachado al momento y luego llega lo que diga el móvil. */
    fun marcar(id: String, cogido: Boolean) {
        val antes = _pantalla.value.estado
        _pantalla.update { p ->
            p.copy(estado = p.estado?.copy(compra = p.estado.compra.map { s ->
                s.copy(productos = s.productos.map { if (it.id == id) it.copy(cogido = cogido) else it })
            }))
        }
        pedir("", deshacer = antes, fallo = "No se ha marcado") { Movil.marcar(getApplication(), id, cogido) }
    }

    fun comer() = pedir("Toma apuntada") { Movil.comer(getApplication()) }

    fun sueno(dormido: Boolean) = pedir(if (dormido) "Se ha despertado" else "Se ha dormido") { Movil.sueno(getApplication()) }

    fun avisoVisto() = _pantalla.update { it.copy(aviso = null) }

    /**
     * Llama al móvil. `aviso` != null = es una acción: si sale bien se enseña (si no está vacío); si falla,
     * se avisa de que NO se ha apuntado y se vuelve a `deshacer` (lo que se veía antes de tocar).
     */
    private fun pedir(aviso: String? = null, deshacer: EstadoReloj? = null, fallo: String = "No se ha apuntado", llamada: suspend () -> EstadoReloj) {
        _pantalla.update { it.copy(cargando = true) }
        viewModelScope.launch {
            val nuevo = llamada()
            val problema = nuevo.problema
            _pantalla.update { p ->
                when {
                    problema == null -> PantallaReloj(nuevo, cargando = false, problema = null, aviso = aviso?.ifEmpty { null })
                    aviso != null -> p.copy(
                        estado = deshacer ?: p.estado, cargando = false, problema = problema,
                        aviso = "$fallo: ${problema.texto.replaceFirstChar { it.lowercase() }}",
                    )
                    else -> p.copy(cargando = false, problema = problema)
                }
            }
        }
    }
}
