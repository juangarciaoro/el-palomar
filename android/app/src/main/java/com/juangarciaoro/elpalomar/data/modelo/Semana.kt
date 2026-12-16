package com.juangarciaoro.elpalomar.data.modelo

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Cuándo empieza la semana del menú en un hogar: un día y una franja (se guarda en el
 * documento del hogar, campo `semana`). El final no se elige: es la franja justo anterior
 * al inicio de la semana siguiente, para que las semanas encajen sin huecos ni solapes.
 *  - Empieza en la cena (p. ej. martes cena) → 8 días: el primer día solo tiene cena y el
 *    último (el mismo día de la semana siguiente) solo comida.
 *  - Empieza en la comida (p. ej. lunes comida) → 7 días completos, hasta la cena del domingo.
 */
data class InicioSemana(val dia: DayOfWeek, val franja: Franja) {

    /** Día y franja en que termina la semana. */
    val finDia: DayOfWeek get() = if (franja == Franja.CENA) dia else dia.minus(1)
    val finFranja: Franja get() = if (franja == Franja.CENA) Franja.COMIDA else Franja.CENA

    /** "martes (cena)" */
    fun describirInicio() = "${nombre(dia)} (${franja.etiqueta.lowercase()})"

    /** "martes siguiente (comida)" / "domingo (cena)" */
    fun describirFin() = nombre(finDia) + (if (franja == Franja.CENA) " siguiente" else "") +
        " (${finFranja.etiqueta.lowercase()})"

    /** "del martes (cena) al martes siguiente (comida)" */
    fun describir() = "del ${describirInicio()} al ${describirFin()}"

    companion object {
        /** La de siempre en El Palomar: de la cena del martes (día de la compra) a la comida del martes siguiente. */
        val PREDETERMINADA = InicioSemana(DayOfWeek.TUESDAY, Franja.CENA)

        private val ES: Locale = Locale.forLanguageTag("es-ES")
        fun nombre(d: DayOfWeek): String = d.getDisplayName(TextStyle.FULL, ES)

        /** Lee el campo `semana` del hogar ({dia: 1–7 (lunes = 1), franja: "comida"|"cena"}). */
        fun desdeMapa(m: Map<*, *>?): InicioSemana {
            val dia = (m?.get("dia") as? Number)?.toInt()?.takeIf { it in 1..7 } ?: return PREDETERMINADA
            val franja = Franja.entries.firstOrNull { it.clave == m["franja"] } ?: return PREDETERMINADA
            return InicioSemana(DayOfWeek.of(dia), franja)
        }
    }

    fun aMapa(): Map<String, Any> = mapOf("dia" to dia.value, "franja" to franja.clave)
}

/** Una semana concreta del menú, según el inicio configurado en el hogar. */
data class SemanaMenu(val inicio: LocalDate, val config: InicioSemana = InicioSemana.PREDETERMINADA) {
    init {
        require(inicio.dayOfWeek == config.dia) { "La semana del menú empieza en ${config.dia}: $inicio" }
    }

    /** Último día que aparece: el mismo día de la semana siguiente si empieza en la cena; si no, la víspera. */
    val fin: LocalDate get() = inicio.plusDays(if (config.franja == Franja.CENA) 7 else 6)

    val dias: List<LocalDate> get() = (0L..(fin.toEpochDay() - inicio.toEpochDay())).map { inicio.plusDays(it) }

    private val empiezaEnCena get() = config.franja == Franja.CENA

    fun tieneComida(fecha: LocalDate) = fecha in inicio..fin && !(empiezaEnCena && fecha == inicio)
    fun tieneCena(fecha: LocalDate) = fecha in inicio..fin && !(empiezaEnCena && fecha == fin)

    fun anterior() = copy(inicio = inicio.minusWeeks(1))
    fun siguiente() = copy(inicio = inicio.plusWeeks(1))

    companion object {
        /** Semana que contiene `fecha`. El día de inicio pertenece a la semana que empieza ese día. */
        fun de(fecha: LocalDate, config: InicioSemana = InicioSemana.PREDETERMINADA) =
            SemanaMenu(fecha.with(TemporalAdjusters.previousOrSame(config.dia)), config)
    }
}
