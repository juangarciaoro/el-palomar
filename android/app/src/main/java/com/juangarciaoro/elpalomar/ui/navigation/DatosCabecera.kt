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

    companion object {
        val ES: Locale = Locale.forLanguageTag("es-ES")
        private val FORMATO_DIA = DateTimeFormatter.ofPattern("EEEE d", ES)

        fun de(estado: EstadoApp.ConHogar, hoy: LocalDate = LocalDate.now()) = DatosCabecera(
            hogar = estado.perfil.hogarNombre ?: "Hogar",
            fechaHoy = hoy.format(FORMATO_DIA),
            nombreUsuario = estado.perfil.nombre ?: estado.usuario.nombre ?: "",
        )
    }
}
