package com.juangarciaoro.elpalomar.data.modelo

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Semana del menú: de martes a martes (8 días). El primer martes solo tiene cena y el
 * último solo comida, porque la semana "empieza" con la cena del martes (día de la compra).
 */
data class SemanaMenu(val inicio: LocalDate) {
    init {
        require(inicio.dayOfWeek == DayOfWeek.TUESDAY) { "La semana del menú empieza en martes: $inicio" }
    }

    /** Los 8 días, de martes a martes. */
    val dias: List<LocalDate> get() = (0L..7L).map { inicio.plusDays(it) }
    val fin: LocalDate get() = inicio.plusDays(7)

    fun tieneComida(fecha: LocalDate) = fecha != inicio && fecha in inicio..fin
    fun tieneCena(fecha: LocalDate) = fecha != fin && fecha in inicio..fin

    fun anterior() = SemanaMenu(inicio.minusWeeks(1))
    fun siguiente() = SemanaMenu(inicio.plusWeeks(1))

    companion object {
        /** Semana que contiene `fecha`. Un martes pertenece a la semana que empieza ese día. */
        fun de(fecha: LocalDate) = SemanaMenu(fecha.with(TemporalAdjusters.previousOrSame(DayOfWeek.TUESDAY)))
    }
}
