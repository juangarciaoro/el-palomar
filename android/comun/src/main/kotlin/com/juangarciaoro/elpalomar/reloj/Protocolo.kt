package com.juangarciaoro.elpalomar.reloj

import org.json.JSONArray
import org.json.JSONObject

/*
 * Lo que se dicen el reloj y el móvil (docs/PLAN-v2.2.md, punto 21).
 *
 * El reloj no habla con Firebase: manda una petición al móvil por el Wearable Data Layer
 * (MessageClient.sendRequest) con una de las RUTAS y, si hace falta, un JSON. El móvil hace
 * el trabajo con su sesión y contesta SIEMPRE con el estado entero en JSON (EstadoReloj), así el
 * reloj se pone al día tras cada acción. Las horas van en milisegundos desde 1970 (UTC).
 */

object Rutas {
    /** Pedir el estado (compra y bebé). Sin cuerpo. */
    const val ESTADO = "/palomar/estado"
    /** Marcar o desmarcar un producto como cogido. Cuerpo: Marcar. */
    const val MARCAR = "/palomar/marcar"
    /** «A comer»: apunta una toma ahora. Sin cuerpo. */
    const val COMER = "/palomar/comer"
    /** «Se ha dormido» / «Se ha despertado», según esté. Sin cuerpo. */
    const val SUENO = "/palomar/sueno"

    /** La capacidad que anuncia la app del móvil (res/values/wear.xml) para que el reloj la encuentre. */
    const val CAPACIDAD_MOVIL = "el_palomar_movil"
}

/** Por qué el móvil no puede contestar con datos. */
enum class Problema(val clave: String, val texto: String) {
    SIN_SESION("sin_sesion", "Entra en El Palomar en el móvil"),
    SIN_HOGAR("sin_hogar", "Elige un hogar en el móvil"),
    ERROR("error", "No se pudo hablar con El Palomar"),
    /** Lo pone el reloj cuando no encuentra el móvil (lejos, sin Bluetooth o sin la app nueva). */
    SIN_MOVIL("sin_movil", "No encuentro el móvil");

    companion object {
        fun de(clave: String?): Problema? = entries.firstOrNull { it.clave == clave }
    }
}

data class ProductoReloj(val id: String, val nombre: String, val unidades: Int, val cogido: Boolean)

data class SeccionReloj(val nombre: String, val productos: List<ProductoReloj>)

data class BebeReloj(
    val nombre: String,
    /** Hora de la última toma, o null si no hay ninguna. */
    val ultimaToma: Long?,
    /** Si está dormido, desde cuándo; null si está despierto. */
    val dormidoDesde: Long?,
    /** Si está despierto, cuándo se despertó por última vez (null si no se sabe). */
    val despiertoDesde: Long?,
)

data class EstadoReloj(
    val hogar: String = "",
    /** Secciones con lo de la lista, en el orden del hogar; dentro, lo pendiente antes que lo cogido. */
    val compra: List<SeccionReloj> = emptyList(),
    /** Null si el hogar no tiene la sección Bebé. */
    val bebe: BebeReloj? = null,
    val problema: Problema? = null,
    /** Cuándo se preparó en el móvil. */
    val hora: Long = 0,
) {
    val pendientes: Int get() = compra.sumOf { s -> s.productos.count { !it.cogido } }
    val nombresPendientes: List<String> get() = compra.flatMap { s -> s.productos.filter { !it.cogido }.map { it.nombre } }
}

data class Marcar(val id: String, val cogido: Boolean)

object Protocolo {
    fun aJson(e: EstadoReloj): String = JSONObject().apply {
        put("hogar", e.hogar)
        put("hora", e.hora)
        e.problema?.let { put("problema", it.clave) }
        put("compra", JSONArray().apply {
            e.compra.forEach { s ->
                put(JSONObject().apply {
                    put("nombre", s.nombre)
                    put("productos", JSONArray().apply {
                        s.productos.forEach { p ->
                            put(JSONObject().put("id", p.id).put("nombre", p.nombre).put("unidades", p.unidades).put("cogido", p.cogido))
                        }
                    })
                })
            }
        })
        e.bebe?.let { b ->
            put("bebe", JSONObject().apply {
                put("nombre", b.nombre)
                b.ultimaToma?.let { put("ultimaToma", it) }
                b.dormidoDesde?.let { put("dormidoDesde", it) }
                b.despiertoDesde?.let { put("despiertoDesde", it) }
            })
        }
    }.toString()

    /** Si el texto no se entiende, un estado con Problema.ERROR. */
    fun deJson(texto: String): EstadoReloj = runCatching {
        val o = JSONObject(texto)
        val compra = o.optJSONArray("compra")?.let { a ->
            (0 until a.length()).map { i ->
                val s = a.getJSONObject(i)
                val ps = s.optJSONArray("productos") ?: JSONArray()
                SeccionReloj(
                    s.optString("nombre"),
                    (0 until ps.length()).map { j ->
                        val p = ps.getJSONObject(j)
                        ProductoReloj(p.getString("id"), p.optString("nombre"), p.optInt("unidades", 1), p.optBoolean("cogido"))
                    },
                )
            }
        }.orEmpty()
        val bebe = o.optJSONObject("bebe")?.let { b ->
            BebeReloj(b.optString("nombre"), b.largo("ultimaToma"), b.largo("dormidoDesde"), b.largo("despiertoDesde"))
        }
        EstadoReloj(o.optString("hogar"), compra, bebe, Problema.de(o.optString("problema").ifEmpty { null }), o.optLong("hora"))
    }.getOrElse { EstadoReloj(problema = Problema.ERROR) }

    fun aJson(m: Marcar): String = JSONObject().put("id", m.id).put("cogido", m.cogido).toString()

    fun marcarDeJson(texto: String): Marcar? = runCatching {
        val o = JSONObject(texto)
        Marcar(o.getString("id"), o.getBoolean("cogido"))
    }.getOrNull()

    private fun JSONObject.largo(clave: String): Long? = if (has(clave) && !isNull(clave)) getLong(clave) else null
}

/** Textos cortos para la pantalla pequeña. */
object TextosReloj {
    /** «45 min», «2 h 05». */
    fun duracion(minutos: Long): String {
        val m = minutos.coerceAtLeast(0)
        return if (m < 60) "$m min" else "${m / 60} h ${(m % 60).toString().padStart(2, '0')}"
    }

    /** «Hace 2 h 05», «Ahora mismo». */
    fun hace(desde: Long, ahora: Long): String {
        val min = (ahora - desde) / 60_000
        return if (min < 1) "Ahora mismo" else "Hace ${duracion(min)}"
    }
}
