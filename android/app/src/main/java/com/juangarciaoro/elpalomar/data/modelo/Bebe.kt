package com.juangarciaoro.elpalomar.data.modelo

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Period
import java.time.ZoneId

/*
 * Sección Bebé (docs/PLAN-v2.2.md §12): tomas de biberón, sueño y alimentos que va probando.
 * Aquí solo hay datos y cálculos puros (con pruebas en BebeTest); Firestore está en data/BebeRepository.
 * Los días van de medianoche a medianoche en la zona del móvil.
 */

/** Ajustes de la sección, en el campo `bebe` del documento del hogar. Apagada por defecto. */
data class ConfigBebe(
    val activo: Boolean = false,
    val nombre: String? = null,
    val nacimiento: LocalDate? = null,
    /** Pedir los ml tras cada toma. */
    val ml: Boolean = false,
) {
    /** Lo que sale en la cabecera: el nombre o «Bebé». */
    val titulo: String get() = nombre?.takeIf { it.isNotBlank() } ?: "Bebé"

    fun aMapa(): Map<String, Any?> = mapOf(
        "activo" to activo,
        "nombre" to nombre?.trim()?.ifBlank { null },
        "nacimiento" to nacimiento?.toString(),
        "ml" to ml,
    )

    companion object {
        fun desdeMapa(m: Map<*, *>?): ConfigBebe {
            if (m == null) return ConfigBebe()
            return ConfigBebe(
                activo = m["activo"] == true,
                nombre = (m["nombre"] as? String)?.ifBlank { null },
                nacimiento = (m["nacimiento"] as? String)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                ml = m["ml"] == true,
            )
        }

        /** «3 semanas», «6 meses», «1 año», «1 año y 2 meses». Null si aún no ha nacido. */
        fun edad(nacimiento: LocalDate, hoy: LocalDate): String? {
            if (hoy.isBefore(nacimiento)) return null
            val p = Period.between(nacimiento, hoy)
            val meses = p.years * 12 + p.months
            return when {
                meses == 0 -> {
                    val semanas = p.days / 7
                    when (semanas) {
                        0 -> if (p.days == 1) "1 día" else "${p.days} días"
                        1 -> "1 semana"
                        else -> "$semanas semanas"
                    }
                }
                p.years == 0 -> if (meses == 1) "1 mes" else "$meses meses"
                else -> {
                    val años = if (p.years == 1) "1 año" else "${p.years} años"
                    when (p.months) {
                        0 -> años
                        1 -> "$años y 1 mes"
                        else -> "$años y ${p.months} meses"
                    }
                }
            }
        }
    }
}

/** Una toma de biberón. `quien` es el nombre de quien la apuntó (se guarda al apuntarla). */
data class Toma(val id: String, val hora: Instant, val uid: String, val quien: String, val ml: Int? = null)

/** Un rato dormido. Sin `fin` = está durmiendo ahora. */
data class Sueno(val id: String, val inicio: Instant, val fin: Instant?, val uid: String, val quien: String) {
    fun finO(ahora: Instant): Instant = fin ?: maxOf(ahora, inicio)
    fun duracion(ahora: Instant): Duration = Duration.between(inicio, finO(ahora))
}

/** Cara que puso al probar un alimento. */
enum class Cara(val clave: String, val texto: String) {
    ALEGRE("alegre", "Le gusta"),
    NEUTRA("neutra", "Ni fu ni fa"),
    ENFADADA("enfadada", "No le gusta");

    companion object {
        fun de(clave: String?): Cara = entries.firstOrNull { it.clave == clave } ?: NEUTRA
    }
}

/** Una vez que probó un alimento. `id` distingue pruebas del mismo día (para borrar una). */
data class Prueba(val id: String, val fecha: LocalDate, val cara: Cara, val reaccion: Boolean = false, val nota: String? = null) {
    fun aMapa(): Map<String, Any?> = mapOf(
        "id" to id, "fecha" to fecha.toString(), "cara" to cara.clave, "reaccion" to reaccion, "nota" to nota?.ifBlank { null },
    )

    companion object {
        fun desdeMapa(m: Map<*, *>): Prueba? {
            val fecha = (m["fecha"] as? String)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
            return Prueba(
                id = m["id"] as? String ?: fecha.toString(),
                fecha = fecha,
                cara = Cara.de(m["cara"] as? String),
                reaccion = m["reaccion"] == true,
                nota = (m["nota"] as? String)?.ifBlank { null },
            )
        }
    }
}

/** Un alimento de la alimentación complementaria. Sin pruebas = está «por probar». */
data class Alimento(
    val id: String,
    val nombre: String,
    val alergeno: Boolean,
    val pruebas: List<Prueba>,
) {
    /** Pruebas de la más reciente a la más antigua. */
    val historial: List<Prueba> get() = pruebas.sortedWith(compareByDescending<Prueba> { it.fecha }.thenByDescending { pruebas.indexOf(it) })
    val ultima: Prueba? get() = historial.firstOrNull()
    val porProbar: Boolean get() = pruebas.isEmpty()
    /** Alguna vez le sentó mal: se marca «vigilar». */
    val vigilar: Boolean get() = pruebas.any { it.reaccion }
}

object Alergenos {
    /**
     * Palabras de los alérgenos que se introducen con cuidado (uno cada vez, esperando unos días).
     * Se comparan con la clave normalizada del nombre, palabra a palabra o al principio («huevo cocido», «pan de trigo»).
     */
    private val PALABRAS = listOf(
        "huevo", "yema", "clara", "tortilla",
        "leche", "yogur", "queso", "mantequilla", "nata",
        "pescado", "merluza", "salmon", "bacalao", "atun", "sardina", "boqueron", "lenguado", "dorada", "lubina", "rape",
        "marisco", "gamba", "langostino", "mejillon", "almeja", "calamar", "sepia", "pulpo",
        "gluten", "trigo", "pan", "pasta", "galleta", "cebada", "centeno", "avena", "cuscus", "semola",
        "fruto seco", "nuez", "almendra", "avellana", "anacardo", "pistacho",
        "cacahuete", "mani",
        "soja", "sesamo", "tahini",
    ).map { Normalizacion.clave(it) }

    fun esAlergeno(nombre: String): Boolean {
        val clave = Normalizacion.clave(nombre)
        val palabras = clave.split(' ')
        return PALABRAS.any { a -> if (' ' in a) clave.contains(a) else a in palabras }
    }
}

/** Resumen de un día de tomas. Las duraciones en minutos. */
data class DiaTomas(
    val fecha: LocalDate,
    val tomas: List<Toma>,
    /** Minutos desde la toma anterior (aunque fuera la víspera) para cada toma del día, en orden. */
    val intervalos: List<Long>,
) {
    val numero: Int get() = tomas.size
    val media: Long? get() = intervalos.takeIf { it.isNotEmpty() }?.let { it.sum() / it.size }
    val masLarga: Long? get() = intervalos.maxOrNull()
    val mlTotal: Int get() = tomas.sumOf { it.ml ?: 0 }
}

object EstadisticasTomas {
    /** Intervalos más largos que esto no cuentan (p. ej. si un día no se apuntó nada): 12 h. */
    private const val INTERVALO_MAXIMO_MIN = 12 * 60L

    fun dia(fecha: LocalDate, todas: List<Toma>, zona: ZoneId): DiaTomas {
        val desde = fecha.atStartOfDay(zona).toInstant()
        val hasta = fecha.plusDays(1).atStartOfDay(zona).toInstant()
        val ordenadas = todas.sortedBy { it.hora }
        val delDia = ordenadas.filter { !it.hora.isBefore(desde) && it.hora.isBefore(hasta) }
        val intervalos = delDia.mapNotNull { t ->
            val anterior = ordenadas.lastOrNull { it.hora.isBefore(t.hora) } ?: return@mapNotNull null
            Duration.between(anterior.hora, t.hora).toMinutes().takeIf { it <= INTERVALO_MAXIMO_MIN }
        }
        return DiaTomas(fecha, delDia, intervalos)
    }

    /** Los `dias` días que acaban en `hasta` (incluido), del más antiguo al más reciente. */
    fun semana(hasta: LocalDate, todas: List<Toma>, zona: ZoneId, dias: Int = 7): List<DiaTomas> =
        (dias - 1 downTo 0).map { dia(hasta.minusDays(it.toLong()), todas, zona) }

    /** Media de las medias de los días que tienen intervalos (para «media entre tomas» de la semana). */
    fun mediaSemana(dias: List<DiaTomas>): Long? {
        val todos = dias.flatMap { it.intervalos }
        return todos.takeIf { it.isNotEmpty() }?.let { it.sum() / it.size }
    }
}

/**
 * Una noche: los sueños que tocan la franja de 22:00 a 9:00 que acaba la mañana de `fecha`
 * (la del domingo al lunes es la del lunes). Su duración es la suma de esos sueños enteros,
 * sin los ratos despierto entre medias; el que está en curso cuenta hasta ahora.
 */
data class Noche(val fecha: LocalDate, val suenos: List<Sueno>, val minutos: Long) {
    /** Veces que se despertó: los huecos entre sus sueños (el despertar de la mañana no cuenta). */
    val despertares: Int get() = (suenos.size - 1).coerceAtLeast(0)
}

/** Resumen de un día de sueño. Las duraciones en minutos. */
data class DiaSueno(
    val fecha: LocalDate,
    /** Sueños que tocan el día (empezados la víspera incluidos), por hora de inicio. */
    val suenos: List<Sueno>,
    /** Minutos dormido dentro del día (de medianoche a medianoche; el sueño en curso cuenta hasta ahora). */
    val total: Long,
    /** Siestas: sueños que empiezan este día y no tocan la franja de noche (22:00 a 9:00). */
    val siestas: Int,
    /** La noche que acaba esta mañana. */
    val noche: Noche?,
    /** El sueño más largo de los que tocan el día (entero). */
    val masLargo: Long?,
    /** Ids de los sueños del día que son de noche (para poner «Noche» o «Siesta» en la lista). */
    val nocturnos: Set<String>,
)

object EstadisticasSueno {
    /** La franja de noche va de las 22:00 de la víspera a las 9:00 del día. */
    val EMPIEZA_NOCHE: LocalTime = LocalTime.of(22, 0)
    val ACABA_NOCHE: LocalTime = LocalTime.of(9, 0)

    /** Inicio y fin de la franja de noche que acaba la mañana de `fecha`. */
    fun franjaNoche(fecha: LocalDate, zona: ZoneId): Pair<Instant, Instant> =
        fecha.minusDays(1).atTime(EMPIEZA_NOCHE).atZone(zona).toInstant() to fecha.atTime(ACABA_NOCHE).atZone(zona).toInstant()

    /**
     * La mañana de la noche a la que pertenece el sueño, o null si es siesta. Es noche todo sueño
     * que toque la franja de 22:00 a 9:00, empiece y acabe cuando sea (acabar justo a las 22:00 o
     * empezar justo a las 9:00 no la toca). Si tocara dos franjas, cuenta en la primera.
     */
    fun nocheDe(s: Sueno, ahora: Instant, zona: ZoneId): LocalDate? {
        val inicio = s.inicio.atZone(zona)
        // La primera franja que puede tocar: la de esta mañana si empieza antes de las 9:00; si no, la de esta noche.
        val manana = if (inicio.toLocalTime().isBefore(ACABA_NOCHE)) inicio.toLocalDate() else inicio.toLocalDate().plusDays(1)
        val (desde, hasta) = franjaNoche(manana, zona)
        return manana.takeIf { s.inicio.isBefore(hasta) && s.finO(ahora).isAfter(desde) }
    }

    fun dia(fecha: LocalDate, todos: List<Sueno>, ahora: Instant, zona: ZoneId): DiaSueno {
        val desde = fecha.atStartOfDay(zona).toInstant()
        val hasta = fecha.plusDays(1).atStartOfDay(zona).toInstant()
        val tocan = todos.filter { it.inicio.isBefore(hasta) && it.finO(ahora).isAfter(desde) }.sortedBy { it.inicio }
        val total = tocan.sumOf { s ->
            val ini = maxOf(s.inicio, desde)
            val fin = minOf(s.finO(ahora), hasta)
            if (fin.isAfter(ini)) Duration.between(ini, fin).toMinutes() else 0L
        }
        val nocturnos = tocan.filter { nocheDe(it, ahora, zona) != null }.map { it.id }.toSet()
        val siestas = tocan.count { !it.inicio.isBefore(desde) && it.id !in nocturnos }
        return DiaSueno(fecha, tocan, total, siestas, noche(fecha, todos, ahora, zona), tocan.maxOfOrNull { it.duracion(ahora).toMinutes() }, nocturnos)
    }

    /** La noche que acaba el día `fecha` por la mañana, o null si no se durmió en esa franja. */
    fun noche(fecha: LocalDate, todos: List<Sueno>, ahora: Instant, zona: ZoneId): Noche? {
        val suyos = todos.filter { nocheDe(it, ahora, zona) == fecha }.sortedBy { it.inicio }
        if (suyos.isEmpty()) return null
        return Noche(fecha, suyos, suyos.sumOf { it.duracion(ahora).toMinutes() })
    }

    fun semana(hasta: LocalDate, todos: List<Sueno>, ahora: Instant, zona: ZoneId, dias: Int = 7): List<DiaSueno> =
        (dias - 1 downTo 0).map { dia(hasta.minusDays(it.toLong()), todos, ahora, zona) }

    /** Sueño en curso (el más reciente sin fin), si lo hay. */
    fun enCurso(todos: List<Sueno>): Sueno? = todos.filter { it.fin == null }.maxByOrNull { it.inicio }
}

/** «45 min», «2 h 05». */
fun formatoDuracion(minutos: Long): String {
    val h = minutos / 60
    val m = minutos % 60
    return if (h == 0L) "$m min" else "$h h ${m.toString().padStart(2, '0')}"
}
