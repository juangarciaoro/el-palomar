package com.juangarciaoro.elpalomar

import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Versión nueva en Google Play, con la actualización «flexible»:
 * 1. Al abrir la app, si Play tiene una versión más nueva, Google pregunta si se quiere actualizar
 *    (solo una vez por versión: si se dice que no, no vuelve a preguntar hasta la siguiente).
 * 2. Se descarga en segundo plano mientras se usa la app.
 * 3. Al terminar, [lista] pasa a true y la app enseña «Reiniciar» ([reiniciar] instala y reabre).
 *
 * Solo funciona con la app instalada desde Play; en las pruebas con adb falla en silencio.
 */
class Actualizaciones(private val activity: ComponentActivity) {

    private val gestor: AppUpdateManager = AppUpdateManagerFactory.create(activity)
    private val prefs = activity.getSharedPreferences("actualizaciones", Context.MODE_PRIVATE)

    private val escucha = InstallStateUpdatedListener { estado ->
        if (estado.installStatus() == InstallStatus.DOWNLOADED) _lista.value = true
    }

    // Hay que registrarlo antes de que la Activity arranque (se crea en onCreate).
    private val lanzador: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }

    /** Al abrir: pregunta por la versión nueva si no se ha preguntado ya por ella. */
    fun comprobar() {
        gestor.registerListener(escucha)
        gestor.appUpdateInfo.addOnSuccessListener { info ->
            val version = info.availableVersionCode()
            val nueva = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
            if (!nueva || prefs.getInt(PREGUNTADA, 0) == version) return@addOnSuccessListener
            prefs.edit().putInt(PREGUNTADA, version).apply()
            gestor.startUpdateFlowForResult(info, lanzador, AppUpdateOptions.defaultOptions(AppUpdateType.FLEXIBLE))
        }.addOnFailureListener { Log.i(TAG, "Sin información de Play: ${it.message}") }
    }

    /** Al volver a la app: si se descargó mientras estaba en segundo plano, ofrecer reiniciar. */
    fun alVolver() {
        gestor.appUpdateInfo.addOnSuccessListener { info ->
            if (info.installStatus() == InstallStatus.DOWNLOADED) _lista.value = true
        }
    }

    fun soltar() = gestor.unregisterListener(escucha)

    companion object {
        private const val TAG = "Actualizaciones"
        private const val PREGUNTADA = "versionPreguntada"

        private val _lista = MutableStateFlow(false)
        /** La versión nueva ya está descargada y falta reiniciar para instalarla. */
        val lista: StateFlow<Boolean> = _lista.asStateFlow()

        private var actual: Actualizaciones? = null

        fun iniciar(activity: ComponentActivity): Actualizaciones = Actualizaciones(activity).also { actual = it }

        /** Instala la versión descargada; la app se cierra y se vuelve a abrir sola. */
        fun reiniciar() { actual?.gestor?.completeUpdate() }
    }
}
