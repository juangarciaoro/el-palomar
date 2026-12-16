package com.juangarciaoro.elpalomar.data.modelo

import java.time.Instant
import java.time.LocalDate

/*
 * Modelo de datos v2. Cada clase corresponde a un documento de Firestore bajo
 * hogares/{hogarId}/<colección>. Ver docs/PLAN-v2.md §4.
 */

/** Sección de la compra (hogares/{h}/secciones). Agrupa productos como en el súper. */
data class Seccion(
    val id: String,
    val nombre: String,
    /** Clave del icono propio: fresco, carne, pescado, lacteo, pan, conserva, limpieza, bebida, congelado, farmacia, varios. */
    val icono: String,
    val orden: Int,
)

/** Producto del catálogo (hogares/{h}/catalogo). Alimenta el autocompletado. */
data class Producto(
    val id: String,
    val nombre: String,
    /** Nombre normalizado (minúsculas, sin acentos) para buscar. */
    val nombreNorm: String,
    val seccionId: String,
    /** Veces que se ha añadido a la lista (para «lo de siempre»). */
    val usos: Int = 0,
)

/** Elemento de la lista de la compra (hogares/{h}/lista). */
data class ItemLista(
    val id: String,
    val nombre: String,
    val productoId: String?,
    val seccionId: String,
    val unidades: Int,
    val cogido: Boolean,
    /** uid de quien lo añadió; null si se desconoce (datos antiguos). */
    val anadidoPor: String?,
    val creado: Instant?,
)

/** En qué comida suele hacerse una receta. */
enum class Momento(val clave: String, val etiqueta: String) {
    ALMUERZO("almuerzo", "Almuerzo"),
    CENA("cena", "Cena"),
    AMBOS("ambos", "Ambos");

    companion object {
        fun de(clave: String?) = entries.firstOrNull { it.clave == clave } ?: AMBOS
    }
}

data class Ingrediente(
    val nombre: String,
    /** Cantidad libre ("250 g", "2"); vacía si no se indicó. */
    val cantidad: String,
    val productoId: String?,
)

/** Receta (hogares/{h}/recetario). La foto grande vive aparte en hogares/{h}/fotos/{id}. */
data class Receta(
    val id: String,
    val nombre: String,
    val enlace: String,
    val momento: Momento,
    val ingredientes: List<Ingrediente>,
    /** JPEG pequeño en base64 (~10 KB) para listas; null si no hay foto. */
    val miniatura: String?,
    val tieneFoto: Boolean,
    val creadoPor: String?,
    val creado: Instant?,
    /** Veces que se ha puesto en el menú como comida / cena (para sugerir primero lo habitual). */
    val usosComida: Int = 0,
    val usosCena: Int = 0,
)

/** Qué hay en un hueco del menú (comida o cena de un día). */
enum class TipoHueco(val clave: String) {
    RECETA("receta"),
    TEXTO("texto"),
    FUERA("fuera"),
    SOBRAS("sobras");

    companion object {
        fun de(clave: String?) = entries.firstOrNull { it.clave == clave } ?: TEXTO
    }
}

data class Hueco(
    val tipo: TipoHueco,
    /** Receta enlazada (solo si tipo == RECETA). */
    val recetaId: String? = null,
    /** Texto mostrado: nombre de la receta, plato libre, sitio donde se come fuera… */
    val texto: String = "",
)

/** Día del menú (hogares/{h}/menu/{yyyy-MM-dd}). Un hueco null significa "sin planear". */
data class DiaMenu(
    val fecha: LocalDate,
    val comida: Hueco?,
    val cena: Hueco?,
)

enum class Franja(val clave: String, val etiqueta: String) {
    COMIDA("comida", "Comida"),
    CENA("cena", "Cena"),
}
