package com.juangarciaoro.elpalomar.reloj

import com.juangarciaoro.elpalomar.data.modelo.ConfigBebe
import com.juangarciaoro.elpalomar.data.modelo.EstadisticasSueno
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Seccion
import com.juangarciaoro.elpalomar.data.modelo.Sueno
import com.juangarciaoro.elpalomar.data.modelo.Toma

/**
 * Arma lo que se le manda al reloj (docs/PLAN-v2.2.md, punto 21). Puro, con pruebas en EstadoParaRelojTest.
 * La compra va agrupada como en la app: secciones en su orden (sin las vacías), lo de secciones que ya no
 * existen al final en «Otros», y en cada sección lo pendiente antes que lo cogido.
 */
object EstadoParaReloj {
    fun crear(
        hogar: String,
        secciones: List<Seccion>,
        items: List<ItemLista>,
        config: ConfigBebe,
        tomas: List<Toma>,
        suenos: List<Sueno>,
        ahora: Long,
    ): EstadoReloj = EstadoReloj(
        hogar = hogar,
        compra = compra(secciones, items),
        bebe = if (config.activo) bebe(config, tomas, suenos) else null,
        hora = ahora,
    )

    fun compra(secciones: List<Seccion>, items: List<ItemLista>): List<SeccionReloj> {
        fun aReloj(nombre: String, de: List<ItemLista>) = SeccionReloj(
            nombre,
            (de.filter { !it.cogido } + de.filter { it.cogido }).map { ProductoReloj(it.id, it.nombre, it.unidades, it.cogido) },
        )
        val ids = secciones.map { it.id }.toSet()
        val grupos = secciones.sortedBy { it.orden }.map { s -> aReloj(s.nombre, items.filter { it.seccionId == s.id }) }
        val otros = items.filter { it.seccionId !in ids }
        return (grupos + aReloj("Otros", otros)).filter { it.productos.isNotEmpty() }
    }

    fun bebe(config: ConfigBebe, tomas: List<Toma>, suenos: List<Sueno>): BebeReloj {
        val enCurso = EstadisticasSueno.enCurso(suenos)
        return BebeReloj(
            nombre = config.titulo,
            ultimaToma = tomas.maxOfOrNull { it.hora }?.toEpochMilli(),
            dormidoDesde = enCurso?.inicio?.toEpochMilli(),
            despiertoDesde = if (enCurso == null) suenos.mapNotNull { it.fin }.maxOrNull()?.toEpochMilli() else null,
        )
    }
}
