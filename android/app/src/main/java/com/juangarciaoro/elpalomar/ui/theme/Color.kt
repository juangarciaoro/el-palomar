package com.juangarciaoro.elpalomar.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Paleta de la dirección "Azulejo y mercado" (ver docs/PLAN-v2.md §2).
 * Usar siempre estos nombres; no introducir colores sueltos en las pantallas.
 */
object PalomarColors {
    /** Fondo: blanco cal. */
    val Cal = Color(0xFFFFFFFF)

    /** Marca, cabeceras, acciones principales. */
    val Cobalto = Color(0xFF1F3FAE)

    /** Texto secundario sobre cobalto. */
    val CobaltoClaro = Color(0xFFC9D4F5)

    /** Destacado: hoy, unidades (etiqueta de precio), pestaña activa. */
    val Albero = Color(0xFFF2B630)

    /** Marcado / cogido, "fuera de casa", acciones destructivas. */
    val Almagra = Color(0xFFA8361F)

    /** Texto principal. */
    val Tinta = Color(0xFF14204A)

    /** Texto secundario. */
    val Secundario = Color(0xFF5D6788)

    /** Separadores y fondos de relleno suaves. */
    val Linea = Color(0xFFE6EAF6)

    /** Texto de elementos ya marcados (tachados). */
    val Apagado = Color(0xFF8F98B8)
}
