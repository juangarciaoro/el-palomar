package com.juangarciaoro.elpalomar.ui.recetas

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.CompraRepository
import com.juangarciaoro.elpalomar.data.DescargaRecetaWeb
import com.juangarciaoro.elpalomar.data.RecetasRepository
import com.juangarciaoro.elpalomar.data.modelo.Ingrediente
import com.juangarciaoro.elpalomar.data.modelo.Momento
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.Producto
import com.juangarciaoro.elpalomar.data.modelo.Receta
import com.juangarciaoro.elpalomar.ui.components.CacheFotos
import com.juangarciaoro.elpalomar.ui.components.decodificarBase64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Formulario de alta / edición de una receta.
 * Los campos son estado de Compose (síncrono): así no se pierden letras al escribir rápido.
 *
 * @param recetaId null para una receta nueva.
 * @param enlaceInicial enlace recibido al compartir desde otra app (TikTok, Instagram…).
 */
class EditarRecetaViewModel(
    private val app: Application,
    private val recetas: RecetasRepository,
    compra: CompraRepository,
    val recetaId: String?,
    enlaceInicial: String?,
) : ViewModel() {

    var nombre by mutableStateOf("")
    var momento by mutableStateOf(Momento.AMBOS)
    var enlace by mutableStateOf(enlaceInicial.orEmpty())
    var ingredientes by mutableStateOf<List<Ingrediente>>(emptyList())
        private set

    /** Foto elegida en este formulario (aún sin guardar). */
    var fotoNueva by mutableStateOf<FotoPreparada?>(null)
        private set
    var fotoNuevaImagen by mutableStateOf<ImageBitmap?>(null)
        private set
    var procesandoFoto by mutableStateOf(false)
        private set
    var cargando by mutableStateOf(recetaId != null)
        private set
    var error by mutableStateOf<String?>(null)

    /** Receta original (al editar), para mostrar su foto actual. */
    var original by mutableStateOf<Receta?>(null)
        private set

    private val cacheFotos = CacheFotos(viewModelScope, recetas)
    val fotos: StateFlow<Map<String, ImageBitmap>> = cacheFotos.fotos

    val catalogo: StateFlow<List<Producto>> = compra.observarCatalogo()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        if (recetaId != null) viewModelScope.launch {
            val r = runCatching { recetas.observarRecetas().first().firstOrNull { it.id == recetaId } }.getOrNull()
            if (r != null) {
                original = r
                nombre = r.nombre
                momento = r.momento
                enlace = r.enlace
                ingredientes = r.ingredientes
                if (r.tieneFoto) cacheFotos.pedir(r.id)
            }
            cargando = false
        }
    }

    // ─── rellenar desde el enlace ───

    var leyendoEnlace by mutableStateOf(false)
        private set
    /** Resultado de la última lectura del enlace («Rellenado…» o por qué no se pudo). */
    var avisoEnlace by mutableStateOf<String?>(null)
        private set

    init {
        // Receta nueva compartida desde una web: se lee sola (plan v2.2, punto 17).
        // (Va aquí, tras declarar su estado: los init se ejecutan en orden.)
        if (recetaId == null && enlaceInicial != null && DescargaRecetaWeb.sePuedeLeer(enlaceInicial)) rellenarDesdeEnlace()
    }

    fun enlaceLegible(): Boolean = DescargaRecetaWeb.sePuedeLeer(enlace)

    /**
     * Lee la receta de la página del enlace y rellena lo que esté vacío: el nombre, los ingredientes
     * que falten (casados con el catálogo, como al añadirlos a mano) y la foto si no hay. Se revisa antes de guardar.
     */
    fun rellenarDesdeEnlace() {
        if (leyendoEnlace) return
        val url = enlace.trim()
        leyendoEnlace = true
        avisoEnlace = null
        viewModelScope.launch {
            val web = DescargaRecetaWeb.receta(url)
            if (web == null) {
                avisoEnlace = "Esta página no trae la receta en un formato que se pueda leer. Rellénala a mano."
                leyendoEnlace = false
                return@launch
            }
            val hecho = mutableListOf<String>()
            if (nombre.isBlank() && web.nombre.isNotBlank()) { nombre = web.nombre.take(100); hecho += "nombre" }

            // El catálogo puede no haber llegado aún (se acaba de abrir el formulario).
            val cat = withTimeoutOrNull(3_000) { catalogo.first { it.isNotEmpty() } } ?: catalogo.value
            val yaHay = ingredientes.map { Normalizacion.clave(it.nombre) }.toMutableSet()
            val nuevos = web.ingredientes.mapNotNull { ing ->
                val clave = Normalizacion.clave(ing.nombre)
                if (clave.isEmpty() || !yaHay.add(clave)) return@mapNotNull null
                val producto = cat.firstOrNull { Normalizacion.clave(it.nombre) == clave }
                Ingrediente(producto?.nombre ?: ing.nombre, ing.cantidad, producto?.id)
            }
            if (nuevos.isNotEmpty()) {
                ingredientes = ingredientes + nuevos
                hecho += if (nuevos.size == 1) "1 ingrediente" else "${nuevos.size} ingredientes"
            }

            if (fotoNueva == null && original?.tieneFoto != true && web.foto != null) {
                val imagen = DescargaRecetaWeb.foto(web.foto)
                if (imagen != null) {
                    // Cuadrado centrado: el mismo formato que deja el encuadre. Se puede cambiar con Galería o Cámara.
                    val lado = minOf(imagen.width, imagen.height)
                    val x = (imagen.width - lado) / 2
                    val y = (imagen.height - lado) / 2
                    val preparada = withContext(Dispatchers.Default) { Fotos.preparar(imagen, Recorte(x, y, x + lado, y + lado)) }
                    fotoNueva = preparada
                    fotoNuevaImagen = withContext(Dispatchers.Default) { decodificarBase64(preparada.foto) }
                    hecho += "foto"
                }
            }

            avisoEnlace = if (hecho.isEmpty()) "La página no trae nada que no tengas ya."
            else "Rellenado desde la web: " + hecho.joinToString(", ").replaceLast(", ", " y ") + ". Revísalo antes de guardar."
            leyendoEnlace = false
        }
    }

    private fun String.replaceLast(viejo: String, nuevo: String): String {
        val i = lastIndexOf(viejo)
        return if (i < 0) this else substring(0, i) + nuevo + substring(i + viejo.length)
    }

    // ─── foto ───

    /** Foto recién elegida, pendiente de encuadrar (mientras no sea null se muestra la pantalla de encuadre). */
    var fotoAEncuadrar by mutableStateOf<Bitmap?>(null)
        private set

    /** Carga la foto elegida (galería o cámara) y abre el encuadre. */
    fun elegirFoto(uri: Uri) {
        procesandoFoto = true
        viewModelScope.launch {
            val imagen = withContext(Dispatchers.Default) { Fotos.cargar(app, uri) }
            if (imagen == null) error = "No se pudo leer la foto."
            else fotoAEncuadrar = imagen
            procesandoFoto = false
        }
    }

    /** Recorta lo encuadrado y lo deja como foto nueva de la receta (se guarda al pulsar Guardar). */
    fun usarEncuadre(recorte: Recorte) {
        val imagen = fotoAEncuadrar ?: return
        fotoAEncuadrar = null
        procesandoFoto = true
        viewModelScope.launch {
            val preparada = withContext(Dispatchers.Default) { Fotos.preparar(imagen, recorte) }
            fotoNueva = preparada
            fotoNuevaImagen = withContext(Dispatchers.Default) { decodificarBase64(preparada.foto) }
            procesandoFoto = false
        }
    }

    fun cancelarEncuadre() { fotoAEncuadrar = null }

    // ─── ingredientes ───

    /** Productos del catálogo que encajan con lo escrito (para autocompletar). */
    fun sugerencias(texto: String): List<Producto> {
        val q = Normalizacion.normalizar(texto)
        if (q.isEmpty()) return emptyList()
        return catalogo.value.filter { it.nombreNorm.contains(q) }
            .sortedWith(compareBy({ !it.nombreNorm.startsWith(q) }, { it.nombreNorm.length }))
            .take(5)
    }

    fun anadirIngrediente(nombreIngrediente: String, cantidad: String) {
        val limpio = Normalizacion.capitalizar(Normalizacion.limpiar(nombreIngrediente))
        if (limpio.isEmpty()) return
        val clave = Normalizacion.clave(limpio)
        val producto = catalogo.value.firstOrNull { Normalizacion.clave(it.nombre) == clave }
        ingredientes = ingredientes + Ingrediente(producto?.nombre ?: limpio, cantidad.trim(), producto?.id)
    }

    fun quitarIngrediente(indice: Int) {
        ingredientes = ingredientes.filterIndexed { i, _ -> i != indice }
    }

    /** ¿Hay algo escrito o cambiado que se perdería al salir? */
    fun hayCambios(): Boolean {
        val o = original
        return if (o == null) nombre.isNotBlank() || ingredientes.isNotEmpty() || fotoNueva != null
        else nombre != o.nombre || momento != o.momento || enlace != o.enlace || ingredientes != o.ingredientes || fotoNueva != null
    }

    // ─── guardar / borrar ───

    /** Guarda y devuelve el id de la receta, o null si falta algo. */
    fun guardar(): String? {
        if (nombre.isBlank()) { error = "Ponle un nombre a la receta."; return null }
        val receta = (original ?: Receta("", "", "", Momento.AMBOS, emptyList(), null, false, null, null))
            .copy(nombre = nombre, momento = momento, enlace = enlace, ingredientes = ingredientes)
        val id = recetas.guardar(receta)
        fotoNueva?.let { recetas.guardarFoto(id, it.foto, it.miniatura) }
        return id
    }

    fun borrar() { recetaId?.let(recetas::borrar) }

    companion object {
        fun factory(hogarId: String, recetaId: String?, enlaceInicial: String?) = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PalomarApp
                val d = app.container.datosDe(hogarId)
                EditarRecetaViewModel(app, d.recetas, d.compra, recetaId, enlaceInicial)
            }
        }
    }
}
