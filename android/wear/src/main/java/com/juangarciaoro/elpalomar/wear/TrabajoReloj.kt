package com.juangarciaoro.elpalomar.wear

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Lo que los tiles piden al móvil por detrás (docs/PLAN-v2.2.md, punto 21). Va en un trabajo de
 * JobScheduler porque, en cuanto el tile está pintado, Android congela la app del reloj y una
 * corrutina suelta se quedaría parada a medias (la toma no llegaba al móvil o el tile no se enteraba).
 * Mientras dura el trabajo, la app no se congela.
 */
class TrabajoReloj : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext
        ambito.launch {
            try {
                when (params.jobId) {
                    COMER, SUENO -> TileBebe.apuntar(app, if (params.jobId == COMER) TileBebe.COMER else TileBebe.SUENO)
                    ESTADO -> Movil.estado(app, avisarTiles = false)
                }
            } catch (e: Exception) {
                Log.w("TrabajoReloj", "Falló el trabajo ${params.jobId}", e)
            } finally {
                repintarTiles(app)
                jobFinished(params, false)
            }
        }
        return true // sigue en marcha hasta jobFinished
    }

    /** Si Android lo para antes de acabar, no se repite (la orden puede haber llegado ya al móvil). */
    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        const val COMER = 1
        const val SUENO = 2
        const val ESTADO = 3

        private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** ¿Hay ya un trabajo de este tipo esperando o en marcha? */
        fun enMarcha(context: Context, id: Int): Boolean =
            context.getSystemService(JobScheduler::class.java).getPendingJob(id) != null

        /**
         * Programa el trabajo. Las órdenes van «urgentes» (expedited, Wear OS 4 y siguientes): Android
         * las arranca al momento. Si no deja (sin cupo), va como trabajo normal, que suele ser enseguida.
         */
        fun programar(context: Context, id: Int) {
            val js = context.getSystemService(JobScheduler::class.java)
            fun info(urgente: Boolean) = JobInfo.Builder(id, ComponentName(context, TrabajoReloj::class.java)).apply {
                if (urgente && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setExpedited(true)
            }.build()
            val ok = runCatching { js.schedule(info(true)) == JobScheduler.RESULT_SUCCESS }.getOrDefault(false)
            if (!ok) runCatching { js.schedule(info(false)) }
        }

        fun repintarTiles(context: Context) {
            Movil.avisarTile(context, TileBebe::class.java)
            Movil.avisarTile(context, TileCompra::class.java)
        }
    }
}
