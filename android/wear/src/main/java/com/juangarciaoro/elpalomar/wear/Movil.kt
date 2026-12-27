package com.juangarciaoro.elpalomar.wear

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.wear.tiles.TileService
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import com.juangarciaoro.elpalomar.reloj.EstadoReloj
import com.juangarciaoro.elpalomar.reloj.Marcar
import com.juangarciaoro.elpalomar.reloj.Problema
import com.juangarciaoro.elpalomar.reloj.Protocolo
import com.juangarciaoro.elpalomar.reloj.Rutas
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Habla con la app del móvil (docs/PLAN-v2.2.md, punto 21): busca el móvil que anuncia la capacidad
 * de El Palomar, le manda la petición y espera el estado. El último estado bueno se guarda para
 * enseñarlo al momento (y si el móvil no está a mano) mientras llega el nuevo.
 */
object Movil {
    /** Lo que se espera al móvil (él se da 18 s; recién arrancado puede tardar). */
    private const val ESPERA_MS = 25_000L
    private const val PREFS = "movil"
    private const val ULTIMO = "ultimo"
    private const val INTENTO = "intento"
    private const val PROBLEMA = "problema"

    /*
     * `avisarTiles`: tras una respuesta buena se repintan los tiles. Un tile que pide datos para pintarse
     * pasa false (si no, se pediría repintarse a sí mismo sin fin) y avisa solo al otro.
     */
    suspend fun estado(context: Context, avisarTiles: Boolean = true) = pedir(context, Rutas.ESTADO, avisarTiles = avisarTiles)
    suspend fun marcar(context: Context, id: String, cogido: Boolean) = pedir(context, Rutas.MARCAR, Protocolo.aJson(Marcar(id, cogido)))
    suspend fun comer(context: Context, avisarTiles: Boolean = true) = pedir(context, Rutas.COMER, avisarTiles = avisarTiles)
    suspend fun sueno(context: Context, avisarTiles: Boolean = true) = pedir(context, Rutas.SUENO, avisarTiles = avisarTiles)

    fun avisarTile(context: Context, tile: Class<out TileService>) = TileService.getUpdater(context.applicationContext).requestUpdate(tile)

    /** El último estado que contestó el móvil (sin problema), o null si nunca contestó. */
    fun ultimo(context: Context): EstadoReloj? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(ULTIMO, null)
            ?.let(Protocolo::deJson)?.takeIf { it.problema == null }

    /** Cuándo (hora del reloj, ms) se pidió algo al móvil por última vez, haya contestado o no. */
    fun ultimoIntento(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(INTENTO, 0L)

    /** Qué falló en la última petición (sin móvil, sin sesión…), o null si fue bien. */
    fun ultimoProblema(context: Context): Problema? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(PROBLEMA, null)
            .let(Problema::de)

    private suspend fun pedir(context: Context, ruta: String, cuerpo: String = "", avisarTiles: Boolean = true, esperaMs: Long = ESPERA_MS): EstadoReloj {
        val app = context.applicationContext
        val estado = withTimeoutOrNull(esperaMs) {
            runCatching {
                val nodo = Wearable.getCapabilityClient(app)
                    .getCapability(Rutas.CAPACIDAD_MOVIL, CapabilityClient.FILTER_REACHABLE).await()
                    .nodes.let { nodos -> nodos.firstOrNull { it.isNearby } ?: nodos.firstOrNull() }
                    ?: return@runCatching EstadoReloj(problema = Problema.SIN_MOVIL)
                val respuesta = Wearable.getMessageClient(app).sendRequest(nodo.id, ruta, cuerpo.toByteArray()).await()
                Protocolo.deJson(String(respuesta))
            }.onFailure { Log.w("Movil", "Falló $ruta", it) }.getOrDefault(EstadoReloj(problema = Problema.SIN_MOVIL))
        } ?: EstadoReloj(problema = Problema.SIN_MOVIL)

        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putLong(INTENTO, System.currentTimeMillis())
            putString(PROBLEMA, estado.problema?.clave)
        }
        if (estado.problema == null) {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(ULTIMO, Protocolo.aJson(estado)) }
            if (avisarTiles) {
                avisarTile(app, TileBebe::class.java)
                avisarTile(app, TileCompra::class.java)
            }
        }
        return estado
    }
}
