package com.juangarciaoro.elpalomar.ui.navigation

import com.juangarciaoro.elpalomar.ui.EstadoApp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Datos comunes que muestran las cabeceras: hogar, fecha y quién es el usuario. */
data class DatosCabecera(
    val hogar: String,
    val fechaHoy: String,
    val nombreUsuario: String,
) {
    /** "El Palomar · martes 15" */
    val subtitulo: String get() = "$hogar · $fechaHoy"

    /** Iniciales para el avatar (máx. 2). */
    val iniciales: String
        get() = nombreUsuario.split(' ').filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

    companion object {
        val ES: Locale = Locale.forLanguageTag("es-ES")
        private val FORMATO_DIA = DateTimeFormatter.ofPattern("EEEE d", ES)

        fun de(estado: EstadoApp.ConSesion, hoy: LocalDate = LocalDate.now()) = DatosCabecera(
            hogar = estado.perfil?.hogarNombre ?: "Sin hogar",
            fechaHoy = hoy.format(FORMATO_DIA),
            nombreUsuario = estado.perfil?.nombre ?: estado.usuario.nombre ?: "",
        )
    }
}
