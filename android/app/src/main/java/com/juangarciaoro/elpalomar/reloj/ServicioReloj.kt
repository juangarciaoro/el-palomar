package com.juangarciaoro.elpalomar.reloj

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.WearableListenerService
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.modelo.ConfigBebe
import com.juangarciaoro.elpalomar.data.modelo.EstadisticasSueno
import com.juangarciaoro.elpalomar.data.firestore.leer
import com.juangarciaoro.elpalomar.widget.actualizarWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.time.Duration
import java.time.Instant

/**
 * Contesta a la app del reloj (docs/PLAN-v2.2.md, punto 21). Android lo arranca solo cuando llega una
 * petición del reloj, aunque la app del móvil esté cerrada. Lee y escribe con los repositorios de siempre
 * y la sesión de quien usa el móvil; lo que apunta firma con su nombre. Siempre contesta con el estado
 * entero (Protocolo.aJson), o con un Problema si no hay sesión u hogar.
 */
class ServicioReloj : WearableListenerService() {

    /*
     * Se atiende entero aquí, antes de devolver la respuesta: en cuanto onRequest vuelve, Android puede
     * congelar la app (si está cerrada o en segundo plano) y lo que quedara a medias no acababa nunca:
     * la toma se guardaba, pero el reloj no recibía respuesta. onRequest corre en un hilo aparte
     * (no en el de la pantalla), así que puede esperar.
     */
    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (!path.startsWith("/palomar/")) return null
        val app = application as PalomarApp
        val estado = runBlocking {
            val e = runCatching { withTimeout(ESPERA_MS) { atender(app, path, request) } }
                .onFailure { Log.w("Reloj", "No se pudo atender $path", it) }
                .getOrDefault(EstadoReloj(problema = Problema.ERROR))
            // Lo apuntado ya está en la caché de Firestore; se espera un poco a que suba al servidor
            // (para que lo vea el resto de la casa) antes de contestar.
            if (path != Rutas.ESTADO) app.container.esperarEscrituras(ESPERA_SUBIDA_MS)
            e
        }
        // Los widgets del móvil, al día (si la app se congela antes, se ponen al día al abrirla).
        if (path != Rutas.ESTADO) ambito.launch { runCatching { actualizarWidgets(app) } }
        return Tasks.forResult(Protocolo.aJson(estado).toByteArray())
    }

    /*
     * Las lecturas van en paralelo: con la app recién arrancada cada una puede tardar unos segundos
     * en llegar del servidor, y una detrás de otra la respuesta tardaba más de lo que espera el reloj.
     */
    private suspend fun atender(app: PalomarApp, path: String, cuerpo: ByteArray): EstadoReloj = coroutineScope {
        val c = app.container
        if (c.uidActual() == null) return@coroutineScope EstadoReloj(problema = Problema.SIN_SESION)
        val nombre = async { c.nombreUsuario() }
        val hogarId = c.hogarActivo() ?: return@coroutineScope EstadoReloj(problema = Problema.SIN_HOGAR).also { nombre.cancel() }
        val d = c.datosDe(hogarId)
        val ahora = Instant.now()
        val desde = ahora.minus(Duration.ofDays(2))
        // El hogar y la compra no cambian con la acción: se piden ya.
        val hogar = async { c.hogarDoc(hogarId).leer() }
        val secciones = async { d.compra.leerSecciones() }

        when (path) {
            Rutas.MARCAR -> Protocolo.marcarDeJson(String(cuerpo))?.let { d.compra.marcarCogido(it.id, it.cogido) }
            Rutas.COMER -> d.bebe.anadirToma(ahora, nombre.await())
            Rutas.SUENO -> {
                val enCurso = EstadisticasSueno.enCurso(d.bebe.leerSuenos(desde))
                if (enCurso != null) d.bebe.despertar(enCurso.id, ahora) else d.bebe.dormir(ahora, nombre.await())
            }
        }
        nombre.cancel()

        // Después de la acción, para que salga en lo que se contesta (la escritura local ya cuenta).
        val items = async { d.compra.leerLista() }
        val tomas = async { d.bebe.leerTomas(desde) }
        val suenos = async { d.bebe.leerSuenos(desde) }
        val h = hogar.await()
        val config = ConfigBebe.desdeMapa(h?.get("bebe") as? Map<*, *>)
        EstadoParaReloj.crear(
            hogar = h?.getString("nombre").orEmpty(),
            secciones = secciones.await(),
            items = items.await(),
            config = config,
            tomas = if (config.activo) tomas.await() else emptyList(),
            suenos = if (config.activo) suenos.await() else emptyList(),
            ahora = ahora.toEpochMilli(),
        )
    }

    companion object {
        /** Lo que se da para atender (el reloj espera 25 s en total). */
        private const val ESPERA_MS = 15_000L
        private const val ESPERA_SUBIDA_MS = 5_000L
        /** Vive con el proceso: el servicio puede pararse antes de que acabe una petición. */
        private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
