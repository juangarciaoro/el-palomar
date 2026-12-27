package com.juangarciaoro.elpalomar.data.modelo

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Informe del bebé en PDF (docs/PLAN-v2.2.md §18): aquí solo los números de cada día;
 * el dibujo está en ui/bebe/InformePdf.kt.
 */

/** Un día del informe. Minutos para el sueño; horas del día en minutos desde medianoche para la franja. */
data class DiaInforme(
    val fecha: LocalDate,
    val tomas: Int,
    /** Media de minutos entre tomas ese día (null si no hay intervalos). */
    val mediaEntreTomas: Long?,
    val ml: Int,
    /** La noche que acaba esa mañana (22:00 de la víspera a 9:00). */
    val noche: Long,
    /** Veces que se despertó esa noche; null si no se apuntó sueño de noche. */
    val despertares: Int?,
    /** Siestas: sueños que empiezan ese día y no son de noche. */
    val siestas: Long,
    val numeroSiestas: Int,
    /** Ratos dormido dentro del día (de medianoche a medianoche), en minutos desde las 0:00. */
    val dormido: List<IntRange>,
    /** Hora de cada toma, en minutos desde las 0:00. */
    val horasTomas: List<Int>,
) {
    val sueno: Long get() = noche + siestas
}

/** Una prueba de un alimento dentro del periodo. */
data class PruebaInforme(val alimento: Alimento, val prueba: Prueba)

data class InformeBebe(
    val desde: LocalDate,
    val hasta: LocalDate,
    val dias: List<DiaInforme>,
    /** Alimentos que probó por primera vez en el periodo (su primera prueba). */
    val nuevos: List<PruebaInforme>,
    /** Pruebas del periodo en las que le sentó mal. */
    val reacciones: List<PruebaInforme>,
    val mediaEntreTomas: Long?,
) {
    /** Días con algo apuntado: las medias se hacen solo con ellos, para no hundirlas con días en blanco. */
    private val conTomas get() = dias.filter { it.tomas > 0 }
    private val conSueno get() = dias.filter { it.sueno > 0 }

    val tomasAlDia: Double? get() = conTomas.takeIf { it.isNotEmpty() }?.let { d -> d.sumOf { it.tomas }.toDouble() / d.size }
    val mlAlDia: Int? get() = conTomas.filter { it.ml > 0 }.takeIf { it.isNotEmpty() }?.let { d -> d.sumOf { it.ml } / d.size }
    val suenoAlDia: Long? get() = conSueno.takeIf { it.isNotEmpty() }?.let { d -> d.sumOf { it.sueno } / d.size }
    val nocheMedia: Long? get() = dias.filter { it.noche > 0 }.takeIf { it.isNotEmpty() }?.let { d -> d.sumOf { it.noche } / d.size }
    /** Media de despertares de las noches con algo apuntado. */
    val despertaresPorNoche: Double? get() = dias.mapNotNull { it.despertares }.takeIf { it.isNotEmpty() }?.let { it.sum().toDouble() / it.size }
    val siestasAlDia: Double? get() = conSueno.takeIf { it.isNotEmpty() }?.let { d -> d.sumOf { it.numeroSiestas }.toDouble() / d.size }

    companion object {
        /**
         * Calcula el informe de `desde` a `hasta` (incluidos). Las tomas y sueños deben empezar al menos
         * la víspera de `desde`, para el primer intervalo y la primera noche.
         */
        fun calcular(
            desde: LocalDate,
            hasta: LocalDate,
            tomas: List<Toma>,
            suenos: List<Sueno>,
            alimentos: List<Alimento>,
            ahora: Instant,
            zona: ZoneId,
        ): InformeBebe {
            val fechas = generateSequence(desde) { it.plusDays(1) }.takeWhile { !it.isAfter(hasta) }.toList()
            val diasTomas = fechas.map { EstadisticasTomas.dia(it, tomas, zona) }
            val dias = fechas.zip(diasTomas).map { (fecha, t) ->
                val inicio = fecha.atStartOfDay(zona).toInstant()
                val fin = fecha.plusDays(1).atStartOfDay(zona).toInstant()
                fun minuto(i: Instant) = Duration.between(inicio, i).toMinutes().coerceIn(0, 24 * 60).toInt()
                val delDia = EstadisticasSueno.dia(fecha, suenos, ahora, zona)
                val noche = delDia.noche
                val siestas = suenos.filter {
                    !it.inicio.isBefore(inicio) && it.inicio.isBefore(fin) && EstadisticasSueno.nocheDe(it, ahora, zona) == null
                }
                DiaInforme(
                    fecha = fecha,
                    tomas = t.numero,
                    mediaEntreTomas = t.media,
                    ml = t.mlTotal,
                    noche = noche?.minutos ?: 0,
                    despertares = noche?.despertares,
                    siestas = siestas.sumOf { it.duracion(ahora).toMinutes() },
                    numeroSiestas = siestas.size,
                    dormido = delDia.suenos.map { minuto(it.inicio)..minuto(it.finO(ahora)) }.filter { it.last > it.first },
                    horasTomas = t.tomas.map { minuto(it.hora) },
                )
            }
            val enPeriodo = { p: Prueba -> !p.fecha.isBefore(desde) && !p.fecha.isAfter(hasta) }
            val nuevos = alimentos.mapNotNull { a ->
                val primera = a.pruebas.minByOrNull { it.fecha } ?: return@mapNotNull null
                PruebaInforme(a, primera).takeIf { enPeriodo(primera) }
            }.sortedBy { it.prueba.fecha }
            val reacciones = alimentos.flatMap { a -> a.pruebas.filter { it.reaccion && enPeriodo(it) }.map { PruebaInforme(a, it) } }
                .sortedBy { it.prueba.fecha }
            // Si al principio del periodo no hay nada apuntado (la app se empezó a usar después), el informe empieza
            // en el primer día con algo: tomas, sueño o un alimento probado.
            val primerAlimento = alimentos.flatMap { it.pruebas }.map { it.fecha }.filter { !it.isBefore(desde) && !it.isAfter(hasta) }.minOrNull()
            val primerDato = dias.firstOrNull { it.tomas > 0 || it.dormido.isNotEmpty() || it.sueno > 0 }?.fecha
            val inicio = listOfNotNull(primerDato, primerAlimento).minOrNull() ?: desde
            val quedan = dias.filter { !it.fecha.isBefore(inicio) }
            val tomasQuedan = diasTomas.filter { !it.fecha.isBefore(inicio) }
            return InformeBebe(inicio, hasta, quedan, nuevos, reacciones, EstadisticasTomas.mediaSemana(tomasQuedan))
        }
    }
}
