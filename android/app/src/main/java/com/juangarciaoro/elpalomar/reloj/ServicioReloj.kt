package com.juangarciaoro.elpalomar.reloj

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.WearableListenerService
import com.juangarciaoro.elpalomar.PalomarApp
import com.juangarciaoro.elpalomar.data.modelo.ConfigBebe
import com.juangarciaoro.elpalomar.data.modelo.EstadisticasSueno
import com.juangarciaoro.elpalomar.data.firestore.leer
import com.juangarciaoro.elpalomar.widget.actualizarWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (!path.startsWith("/palomar/")) return null
        val respuesta = TaskCompletionSource<ByteArray>()
        val app = application as PalomarApp
        ambito.launch {
            val estado = runCatching { withTimeout(ESPERA_MS) { atender(app, path, request) } }
                .onFailure { Log.w("Reloj", "No se pudo atender $path", it) }
                .getOrDefault(EstadoReloj(problema = Problema.ERROR))
            respuesta.setResult(Protocolo.aJson(estado).toByteArray())
            // Lo apuntado se guarda al momento en la caché de Firestore; se le da un rato para que suba al
            // servidor antes de que Android pare el servicio. Y los widgets del móvil, al día.
            if (path != Rutas.ESTADO) {
                app.container.esperarEscrituras(ESPERA_MS)
                runCatching { actualizarWidgets(app) }
            }
        }
        return respuesta.task
    }

    private suspend fun atender(app: PalomarApp, path: String, cuerpo: ByteArray): EstadoReloj {
        val c = app.container
        if (c.uidActual() == null) return EstadoReloj(problema = Problema.SIN_SESION)
        val hogarId = c.hogarActivo() ?: return EstadoReloj(problema = Problema.SIN_HOGAR)
        val d = c.datosDe(hogarId)
        val ahora = Instant.now()
        val desde = ahora.minus(Duration.ofDays(2))

        when (path) {
            Rutas.MARCAR -> Protocolo.marcarDeJson(String(cuerpo))?.let { d.compra.marcarCogido(it.id, it.cogido) }
            Rutas.COMER -> d.bebe.anadirToma(ahora, c.nombreUsuario())
            Rutas.SUENO -> {
                val enCurso = EstadisticasSueno.enCurso(d.bebe.leerSuenos(desde))
                if (enCurso != null) d.bebe.despertar(enCurso.id, ahora) else d.bebe.dormir(ahora, c.nombreUsuario())
            }
        }

        val hogar = c.hogarDoc(hogarId).leer()
        val config = ConfigBebe.desdeMapa(hogar?.get("bebe") as? Map<*, *>)
        return EstadoParaReloj.crear(
            hogar = hogar?.getString("nombre").orEmpty(),
            secciones = d.compra.leerSecciones(),
            items = d.compra.leerLista(),
            config = config,
            tomas = if (config.activo) d.bebe.leerTomas(desde) else emptyList(),
            suenos = if (config.activo) d.bebe.leerSuenos(desde) else emptyList(),
            ahora = ahora.toEpochMilli(),
        )
    }

    companion object {
        private const val ESPERA_MS = 12_000L
        /** Vive con el proceso: el servicio puede pararse antes de que acabe una petición. */
        private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
