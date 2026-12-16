package com.juangarciaoro.elpalomar.data.modelo

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Cómo encaja una receta con la temporada de un mes: qué ingredientes están en su punto, en temporada o fuera. */
data class TemporadaReceta(val enSuPunto: List<String>, val enTemporada: List<String>, val fuera: List<String>) {
    /** +2 por ingrediente en su punto, +1 en temporada, −2 fuera de temporada. */
    val puntos: Int get() = 2 * enSuPunto.size + enTemporada.size - 2 * fuera.size
}

/** Una receta propuesta para un hueco, con el porqué en una línea. */
data class RecetaSugerida(
    val receta: Receta,
    val temporada: TemporadaReceta,
    /** Días desde la última vez que estuvo en el menú (sin contar este hueco); null si nunca. */
    val diasDesde: Long?,
    /** Ya está en el menú hace menos de [Sugerencias.DIAS_RECIENTE] días (antes o después). */
    val reciente: Boolean,
    /** "de temporada: alcachofas · hace 6 semanas" (vacío si no hay nada que destacar). */
    val motivo: String,
) {
    /** El motivo es un aviso (repetida hace poco o con algo fuera de temporada), no una razón para elegirla. */
    val esAviso: Boolean get() = reciente || temporada.fuera.isNotEmpty()
}

/**
 * Sugerencias al elegir plato en un hueco del menú. Orden (de más a menos peso):
 * franja → no repetida hace poco → temporada del mes del hueco → costumbre en esa franja → nombre.
 */
object Sugerencias {
    const val DIAS_RECIENTE = 14
    const val CUANTAS = 5
    /** Productos que hay casi todo el año (cebolla, patata, lechuga…): no cuentan para la temporada. */
    private const val MESES_CASI_TODO_EL_AÑO = 9
    /** A partir de cuántos usos en una franja se dice "la hacéis a menudo". */
    private const val USOS_A_MENUDO = 5

    /** Se usan para condimentar (un chorro de limón, un diente de ajo): no hacen que un plato sea de temporada. */
    private val CONDIMENTOS = setOf("ajo", "limon")

    /** Ingredientes que se llaman distinto en las recetas y en el catálogo de temporada (clave normalizada). */
    private val ALIAS = mapOf("col" to "repollo")

    fun encaja(r: Receta, franja: Franja) =
        r.momento == Momento.AMBOS || (franja == Franja.COMIDA) == (r.momento == Momento.ALMUERZO)

    /** Producto de temporada de un ingrediente: mismo nombre, o el nombre empieza por él ("Tomate pera" → Tomate). */
    fun productoDe(ingrediente: String, temporada: List<ProductoTemporada>): ProductoTemporada? {
        val k = Normalizacion.clave(ingrediente).let { ALIAS[it] ?: it }
        if (k.isEmpty()) return null
        return temporada
            .filter { val t = Normalizacion.clave(it.nombre); t == k || k.startsWith("$t ") }
            .maxByOrNull { it.nombre.length }
    }

    fun temporadaDe(r: Receta, temporada: List<ProductoTemporada>, mes: Int): TemporadaReceta {
        val enSuPunto = mutableListOf<String>(); val enTemporada = mutableListOf<String>(); val fuera = mutableListOf<String>()
        r.ingredientes.forEach { ing ->
            val p = productoDe(ing.nombre, temporada) ?: return@forEach
            if (p.meses.size >= MESES_CASI_TODO_EL_AÑO || Normalizacion.clave(p.nombre) in CONDIMENTOS) return@forEach
            val nombre = ing.nombre.lowercase()
            when {
                mes in p.optimo -> enSuPunto += nombre
                mes in p.meses -> enTemporada += nombre
                else -> fuera += nombre
            }
        }
        return TemporadaReceta(enSuPunto.distinct(), enTemporada.distinct(), fuera.distinct())
    }

    /**
     * Todas las recetas ordenadas para el hueco (`fecha`, `franja`), con su información.
     * Las primeras [CUANTAS] que no son recientes ni están fuera de temporada son las sugerencias.
     */
    fun ordenar(
        recetas: Collection<Receta>,
        fecha: LocalDate,
        franja: Franja,
        historial: List<DiaMenu>,
        temporada: List<ProductoTemporada>,
    ): List<RecetaSugerida> {
        // Fechas en que aparece cada receta en el menú, sin contar el propio hueco que se está editando.
        val apariciones = mutableMapOf<String, MutableList<LocalDate>>()
        historial.forEach { dia ->
            for (fr in Franja.entries) {
                if (dia.fecha == fecha && fr == franja) continue
                val h = if (fr == Franja.COMIDA) dia.comida else dia.cena
                if (h?.tipo == TipoHueco.RECETA && h.recetaId != null) apariciones.getOrPut(h.recetaId) { mutableListOf() } += dia.fecha
            }
        }
        val mes = fecha.monthValue
        val usos = { r: Receta -> if (franja == Franja.COMIDA) r.usosComida else r.usosCena }

        return recetas.map { r ->
            val fechas = apariciones[r.id].orEmpty()
            val antes = fechas.filter { it < fecha }.maxOrNull()
            val diasDesde = antes?.let { ChronoUnit.DAYS.between(it, fecha) }
            val reciente = fechas.any { kotlin.math.abs(ChronoUnit.DAYS.between(it, fecha)) < DIAS_RECIENTE }
            val t = temporadaDe(r, temporada, mes)
            RecetaSugerida(r, t, diasDesde, reciente, motivo(t, diasDesde, reciente, usos(r), franja))
        }.sortedWith(
            compareBy<RecetaSugerida>({ !encaja(it.receta, franja) }, { it.reciente })
                .thenByDescending { it.temporada.puntos }
                .thenByDescending { usos(it.receta) }
                .thenBy { Normalizacion.normalizar(it.receta.nombre) },
        )
    }

    /** Las sugerencias: encajan con la franja, no se han comido hace poco y no tienen nada fuera de temporada. */
    fun sugerencias(ordenadas: List<RecetaSugerida>, franja: Franja): List<RecetaSugerida> =
        ordenadas.filter { encaja(it.receta, franja) && !it.reciente && it.temporada.fuera.isEmpty() }.take(CUANTAS)

    private fun motivo(t: TemporadaReceta, diasDesde: Long?, reciente: Boolean, usos: Int, franja: Franja): String {
        val partes = mutableListOf<String>()
        val deTemporada = (t.enSuPunto + t.enTemporada).take(3)
        if (deTemporada.isNotEmpty()) partes += "de temporada: ${deTemporada.joinToString(", ")}"
        if (t.fuera.isNotEmpty()) partes += "fuera de temporada: ${t.fuera.take(3).joinToString(", ")}"
        when {
            reciente && diasDesde != null -> partes += cuandoFue(diasDesde)
            reciente -> partes += "ya está en el menú"
            diasDesde != null && diasDesde >= 21 -> partes += cuandoFue(diasDesde)
        }
        if (partes.isEmpty() && usos >= USOS_A_MENUDO) partes += "la hacéis a menudo en ${franja.etiqueta.lowercase()}"
        return partes.joinToString(" · ")
    }

    /** "hoy" · "ayer" · "hace 5 días" · "hace 3 semanas" */
    fun cuandoFue(dias: Long): String = when {
        dias <= 0 -> "hoy"
        dias == 1L -> "ayer"
        dias < 14 -> "hace $dias días"
        else -> "hace ${dias / 7} semanas"
    }
}
