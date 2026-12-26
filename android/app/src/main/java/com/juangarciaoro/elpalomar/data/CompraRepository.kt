package com.juangarciaoro.elpalomar.data

import com.juangarciaoro.elpalomar.data.modelo.PlatosCompra
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.juangarciaoro.elpalomar.data.firestore.aInstant
import com.juangarciaoro.elpalomar.data.firestore.entero
import com.juangarciaoro.elpalomar.data.firestore.leer
import com.juangarciaoro.elpalomar.data.firestore.observar
import com.juangarciaoro.elpalomar.data.firestore.sinEsperar
import com.juangarciaoro.elpalomar.data.firestore.texto
import com.juangarciaoro.elpalomar.data.modelo.Ingrediente
import com.juangarciaoro.elpalomar.data.modelo.ItemLista
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Producto
import com.juangarciaoro.elpalomar.data.modelo.Seccion
import kotlinx.coroutines.flow.Flow

/**
 * Lista de la compra, catálogo de productos y secciones de un hogar.
 * Colecciones: hogares/{h}/lista, /catalogo, /secciones.
 */
class CompraRepository(
    private val secciones: CollectionReference,
    private val catalogo: CollectionReference,
    private val lista: CollectionReference,
    private val uidActual: () -> String?,
) {
    // ─── lectura ───

    fun observarSecciones(): Flow<List<Seccion>> = secciones.orderBy("orden").observar(::aSeccion)

    fun observarCatalogo(): Flow<List<Producto>> =
        catalogo.orderBy("nombreNorm").observar { d ->
            Producto(d.id, d.texto("nombre"), d.texto("nombreNorm"), d.texto("seccionId"), d.entero("usos", 0))
        }

    fun observarLista(): Flow<List<ItemLista>> =
        lista.orderBy("creado", Query.Direction.ASCENDING).observar(::aItem)

    /** Secciones y lista leídas una vez (para el reloj, que no escucha en tiempo real). */
    suspend fun leerSecciones(): List<Seccion> = secciones.orderBy("orden").leer(::aSeccion)
    suspend fun leerLista(): List<ItemLista> = lista.orderBy("creado", Query.Direction.ASCENDING).leer(::aItem)

    private fun aSeccion(d: DocumentSnapshot) = Seccion(d.id, d.texto("nombre"), d.getString("icono") ?: "varios", d.entero("orden", 999))

    // ─── escritura (sin esperar al servidor: ver sinEsperar) ───

    /**
     * Añade a la lista. Si ya hay un elemento pendiente con el mismo producto o nombre, suma unidades.
     * También da de alta el producto en el catálogo si no existía.
     */
    fun anadir(nombre: String, unidades: Int, seccionId: String, pendientes: List<ItemLista>, catalogoActual: List<Producto>) {
        val limpio = Normalizacion.capitalizar(Normalizacion.limpiar(nombre))
        if (limpio.isEmpty()) return
        val clave = Normalizacion.clave(limpio)
        val producto = catalogoActual.firstOrNull { Normalizacion.clave(it.nombre) == clave }
            ?: crearProducto(limpio, seccionId)
        // Cuenta la vez para «lo de siempre» (también si solo se suman unidades).
        catalogo.document(producto.id).update("usos", FieldValue.increment(1)).sinEsperar("uso ${producto.id}")

        val existente = pendientes.firstOrNull { !it.cogido && (it.productoId == producto.id || Normalizacion.clave(it.nombre) == clave) }
        if (existente != null) {
            cambiarUnidades(existente.id, existente.unidades + unidades)
            return
        }
        lista.document().set(
            mapOf(
                "nombre" to producto.nombre,
                "productoId" to producto.id,
                "seccionId" to producto.seccionId,
                "unidades" to unidades.coerceIn(1, 99),
                "cogido" to false,
                "anadidoPor" to uidActual(),
                "creado" to FieldValue.serverTimestamp(),
            ),
        ).sinEsperar("añadir $limpio")
    }

    /** ¿El ingrediente ya está pendiente en la lista? (por producto del catálogo o por nombre). */
    fun estaEnLista(ing: Ingrediente, items: List<ItemLista>): Boolean {
        return items.any { !it.cogido && PlatosCompra.casa(ing, it) }
    }

    /**
     * Añade a la lista los ingredientes que aún no están, cada uno en la sección de su producto
     * (o en `seccionPorDefecto` si no está en el catálogo). Lo usan el Menú y las Recetas.
     */
    fun anadirIngredientes(ingredientes: List<Ingrediente>, items: List<ItemLista>, catalogoActual: List<Producto>, seccionPorDefecto: String) {
        ingredientes.filterNot { estaEnLista(it, items) }.forEach { ing ->
            val seccion = catalogoActual.firstOrNull { it.id == ing.productoId }?.seccionId ?: seccionPorDefecto
            anadir(ing.nombre, 1, seccion, items, catalogoActual)
        }
    }

    fun marcarCogido(id: String, cogido: Boolean) =
        lista.document(id).update("cogido", cogido).sinEsperar("marcar $id")

    fun cambiarUnidades(id: String, unidades: Int) =
        lista.document(id).update("unidades", unidades.coerceIn(1, 99)).sinEsperar("unidades $id")

    fun quitar(id: String) = lista.document(id).delete().sinEsperar("quitar $id")

    /** Vuelve a poner en la lista elementos quitados (para «Deshacer»), con su mismo id y datos. */
    fun restaurar(items: List<ItemLista>) {
        if (items.isEmpty()) return
        val batch = lista.firestore.batch()
        items.forEach { i ->
            batch.set(
                lista.document(i.id),
                mapOf(
                    "nombre" to i.nombre,
                    "productoId" to i.productoId,
                    "seccionId" to i.seccionId,
                    "unidades" to i.unidades,
                    "cogido" to i.cogido,
                    "anadidoPor" to i.anadidoPor,
                    "creado" to (i.creado?.let { Timestamp(it.epochSecond, it.nano) } ?: FieldValue.serverTimestamp()),
                ),
            )
        }
        batch.commit().sinEsperar("restaurar ${items.size}")
    }

    /** Borra de la lista todo lo ya cogido (al volver del súper). */
    fun limpiarCogidos(items: List<ItemLista>) {
        val cogidos = items.filter { it.cogido }
        if (cogidos.isEmpty()) return
        val batch = lista.firestore.batch()
        cogidos.forEach { batch.delete(lista.document(it.id)) }
        batch.commit().sinEsperar("limpiar ${cogidos.size} cogidos")
    }

    /** Cambia la sección de un producto del catálogo y de sus elementos pendientes en la lista. */
    fun moverProducto(producto: Producto, seccionId: String, items: List<ItemLista>) {
        val batch = lista.firestore.batch()
        batch.update(catalogo.document(producto.id), "seccionId", seccionId)
        items.filter { it.productoId == producto.id }.forEach { batch.update(lista.document(it.id), "seccionId", seccionId) }
        batch.commit().sinEsperar("mover ${producto.id}")
    }

    /**
     * Cambia la sección de un elemento de la lista. Si viene del catálogo, el producto también
     * se mueve (la próxima vez que se añada ya irá a la sección nueva).
     */
    fun cambiarSeccion(item: ItemLista, seccionId: String, catalogoActual: List<Producto>, items: List<ItemLista>) {
        val producto = catalogoActual.firstOrNull { it.id == item.productoId }
        if (producto != null) moverProducto(producto, seccionId, items)
        else lista.document(item.id).update("seccionId", seccionId).sinEsperar("sección ${item.id}")
    }

    /** Renombra un producto del catálogo y, de paso, los elementos de la lista que vienen de él. */
    fun renombrarProducto(producto: Producto, nombre: String, items: List<ItemLista>) {
        val limpio = Normalizacion.capitalizar(Normalizacion.limpiar(nombre))
        if (limpio.isEmpty()) return
        val batch = lista.firestore.batch()
        batch.update(catalogo.document(producto.id), mapOf("nombre" to limpio, "nombreNorm" to Normalizacion.normalizar(limpio)))
        items.filter { it.productoId == producto.id }.forEach { batch.update(lista.document(it.id), "nombre", limpio) }
        batch.commit().sinEsperar("renombrar ${producto.id}")
    }

    fun borrarProducto(id: String) = catalogo.document(id).delete().sinEsperar("borrar producto $id")

    // ─── secciones ───

    /** Crea una sección al final. El id sale del nombre (con sufijo si ya existe). */
    fun crearSeccion(nombre: String, existentes: List<Seccion>) {
        val limpio = Normalizacion.capitalizar(Normalizacion.limpiar(nombre))
        if (limpio.isEmpty()) return
        val base = Normalizacion.slug(limpio)
        val ids = existentes.map { it.id }.toSet()
        val id = generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base-$it" }.first { it !in ids }
        val orden = (existentes.maxOfOrNull { it.orden } ?: 0) + 1
        secciones.document(id).set(mapOf("nombre" to limpio, "icono" to "varios", "orden" to orden))
            .sinEsperar("crear sección $id")
    }

    fun renombrarSeccion(id: String, nombre: String) {
        val limpio = Normalizacion.capitalizar(Normalizacion.limpiar(nombre))
        if (limpio.isEmpty()) return
        secciones.document(id).update("nombre", limpio).sinEsperar("renombrar sección $id")
    }

    fun cambiarIconoSeccion(id: String, icono: String) =
        secciones.document(id).update("icono", icono).sinEsperar("icono sección $id")

    /** Guarda el orden de las secciones tal como vienen en la lista (0, 1, 2…). */
    fun ordenarSecciones(ordenadas: List<Seccion>) {
        val batch = secciones.firestore.batch()
        ordenadas.forEachIndexed { i, s -> if (s.orden != i) batch.update(secciones.document(s.id), "orden", i) }
        batch.commit().sinEsperar("ordenar secciones")
    }

    /** Borra una sección; sus productos y lo que haya en la lista pasan a `destinoId`. */
    fun borrarSeccion(seccion: Seccion, destinoId: String, catalogoActual: List<Producto>, items: List<ItemLista>) {
        val batch = secciones.firestore.batch()
        catalogoActual.filter { it.seccionId == seccion.id }.forEach { batch.update(catalogo.document(it.id), "seccionId", destinoId) }
        items.filter { it.seccionId == seccion.id }.forEach { batch.update(lista.document(it.id), "seccionId", destinoId) }
        batch.delete(secciones.document(seccion.id))
        batch.commit().sinEsperar("borrar sección ${seccion.id}")
    }

    // ─── privado ───

    private fun crearProducto(nombre: String, seccionId: String): Producto {
        val p = Producto(Normalizacion.slug(nombre), nombre, Normalizacion.normalizar(nombre), seccionId)
        catalogo.document(p.id).set(
            mapOf("nombre" to p.nombre, "nombreNorm" to p.nombreNorm, "seccionId" to p.seccionId, "creado" to FieldValue.serverTimestamp()),
            SetOptions.merge(),
        ).sinEsperar("crear producto ${p.id}")
        return p
    }

    private fun aItem(d: DocumentSnapshot) = ItemLista(
        id = d.id,
        nombre = d.texto("nombre"),
        productoId = d.getString("productoId"),
        seccionId = d.getString("seccionId") ?: "varios",
        unidades = d.entero("unidades", 1),
        cogido = d.getBoolean("cogido") ?: false,
        anadidoPor = d.getString("anadidoPor"),
        creado = d.getTimestamp("creado").aInstant(),
    )
}
