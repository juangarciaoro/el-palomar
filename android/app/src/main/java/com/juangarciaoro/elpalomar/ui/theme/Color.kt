package com.juangarciaoro.elpalomar.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.juangarciaoro.elpalomar.data.modelo.EstadisticasSueno
import java.time.LocalTime

/**
 * Paleta de la dirección "Azulejo y mercado" (ver docs/PLAN-v2.md §2).
 * Usar siempre estos nombres; no introducir colores sueltos en las pantallas.
 *
 * **Modo noche** (plan v2.2, punto 15): de 22:00 a 9:00 cada color devuelve su versión
 * oscura. Solo cambian los colores; textos, tamaños y botones son los mismos.
 * [noche] es estado de Compose: al cambiar, se redibuja todo lo que lee un color.
 *
 * Por eso cada nombre tiene un papel fijo, y de noche se mantiene el par fondo/texto:
 * - Texto sobre [Albero] → [SobreAlbero] (de noche el albero sigue claro y el texto, oscuro).
 * - Superficies grandes de marca (cabeceras, bloque de la compra en Inicio) → [Marca],
 *   con [SobreMarca] y [SobreMarcaSuave] encima. De día son el cobalto y el blanco de siempre.
 * - Barras oscuras (deshacer, aviso de versión, «Se ha dormido») → [Barra] con [SobreMarca].
 * - [Cobalto] como acento (texto, bordes, botones) se aclara de noche, y lo que va encima en
 *   [Cal] pasa a oscuro: sigue leyéndose.
 *
 * Los widgets usan siempre [ColoresDia]: viven fuera de la app y no cambian.
 */
object PalomarColors {
    /** true de 22:00 a 9:00. Lo mantiene al día [PalomarTheme]. */
    var noche by mutableStateOf(false)

    private fun elegir(dia: Color, noche: Color) = if (this.noche) noche else dia

    /** Fondo: blanco cal. */
    val Cal get() = elegir(ColoresDia.Cal, ColoresNoche.Cal)

    /** Marca como acento: texto destacado, bordes, botones, iconos. */
    val Cobalto get() = elegir(ColoresDia.Cobalto, ColoresNoche.Cobalto)

    /** Relleno claro de marca (etiquetas «de temporada», meses en temporada). */
    val CobaltoClaro get() = elegir(ColoresDia.CobaltoClaro, ColoresNoche.CobaltoClaro)

    /** Destacado: hoy, unidades (etiqueta de precio), pestaña activa. */
    val Albero get() = elegir(ColoresDia.Albero, ColoresNoche.Albero)

    /** Marcado / cogido, "fuera de casa", acciones destructivas. */
    val Almagra get() = elegir(ColoresDia.Almagra, ColoresNoche.Almagra)

    /** Texto principal. */
    val Tinta get() = elegir(ColoresDia.Tinta, ColoresNoche.Tinta)

    /** Texto secundario. */
    val Secundario get() = elegir(ColoresDia.Secundario, ColoresNoche.Secundario)

    /** Separadores y fondos de relleno suaves. */
    val Linea get() = elegir(ColoresDia.Linea, ColoresNoche.Linea)

    /** Texto de elementos ya marcados (tachados). */
    val Apagado get() = elegir(ColoresDia.Apagado, ColoresNoche.Apagado)

    /** Texto e iconos sobre [Albero]. */
    val SobreAlbero get() = elegir(ColoresDia.Tinta, ColoresNoche.Cal)

    /** Fondo de las superficies grandes de marca (cabeceras…). */
    val Marca get() = elegir(ColoresDia.Cobalto, ColoresNoche.Marca)

    /** Texto principal sobre [Marca] y [Barra]. */
    val SobreMarca get() = elegir(ColoresDia.Cal, ColoresNoche.Tinta)

    /** Texto secundario sobre [Marca] (subtítulo de la cabecera). */
    val SobreMarcaSuave get() = elegir(ColoresDia.CobaltoClaro, ColoresNoche.Secundario)

    /** Barras oscuras (deshacer, aviso de versión nueva, «Se ha dormido»). */
    val Barra get() = elegir(ColoresDia.Tinta, ColoresNoche.Barra)
}

/** Si a esa hora toca el modo noche: la misma franja que la noche del bebé (22:00 a 9:00). */
fun esHoraDeNoche(hora: LocalTime): Boolean =
    hora >= EstadisticasSueno.EMPIEZA_NOCHE || hora < EstadisticasSueno.ACABA_NOCHE

/** La paleta de día, fija (la de siempre). */
object ColoresDia {
    val Cal = Color(0xFFFFFFFF)
    val Cobalto = Color(0xFF1F3FAE)
    val CobaltoClaro = Color(0xFFC9D4F5)
    val Albero = Color(0xFFF2B630)
    val Almagra = Color(0xFFA8361F)
    val Tinta = Color(0xFF14204A)
    val Secundario = Color(0xFF5D6788)
    val Linea = Color(0xFFE6EAF6)
    val Apagado = Color(0xFF8F98B8)
}

/** La paleta de noche: fondo azul casi negro, texto crema y acentos apagados. */
private object ColoresNoche {
    val Cal = Color(0xFF0A0F24)
    val Cobalto = Color(0xFF8197DE)
    val CobaltoClaro = Color(0xFF26346E)
    val Albero = Color(0xFFC8952F)
    val Almagra = Color(0xFFC9634F)
    val Tinta = Color(0xFFEADFC4)
    val Secundario = Color(0xFF9A9DB3)
    val Linea = Color(0xFF1E2850)
    val Apagado = Color(0xFF6E7393)
    val Marca = Color(0xFF121A38)
    val Barra = Color(0xFF1E2850)
}
