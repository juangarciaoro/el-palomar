package com.juangarciaoro.elpalomar

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.juangarciaoro.elpalomar.data.modelo.EnlaceCompartido
import com.juangarciaoro.elpalomar.ui.AppViewModel
import com.juangarciaoro.elpalomar.ui.EstadoApp
import com.juangarciaoro.elpalomar.ui.PalomarRoot
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarTheme
import com.juangarciaoro.elpalomar.ui.theme.esHoraDeNoche
import com.juangarciaoro.elpalomar.widget.Destino
import com.juangarciaoro.elpalomar.widget.actualizarWidgets
import kotlinx.coroutines.launch
import java.time.LocalTime

class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels { AppViewModel.Factory }
    private lateinit var actualizaciones: Actualizaciones

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Mantener la pantalla de arranque hasta saber si hay sesión: evita un parpadeo del login.
        splash.setKeepOnScreenCondition { appViewModel.estado.value is EstadoApp.Cargando }

        // Cabeceras cobalto bajo la barra de estado → iconos claros arriba; barra inferior blanca → iconos oscuros abajo.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )

        actualizaciones = Actualizaciones.iniciar(this)
        if (savedInstanceState == null) actualizaciones.comprobar()

        // Modo noche ya decidido antes de la primera pantalla (sin parpadeo de colores).
        PalomarColors.noche = esHoraDeNoche(LocalTime.now())
        setContent {
            PalomarTheme {
                PalomarRoot(appViewModel)
            }
        }
        AccesoPruebas.procesar(intent, this) // solo hace algo en debug
        // Solo la primera vez: al recrearse la Activity (girar pantalla…) el intent sería el mismo.
        if (savedInstanceState == null) {
            recibirCompartido(intent)
            recibirDestino(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        PalomarColors.noche = esHoraDeNoche(LocalTime.now())
        actualizaciones.alVolver()
    }

    override fun onDestroy() {
        actualizaciones.soltar()
        super.onDestroy()
    }

    /** Al salir de la app, los widgets se repintan con lo último (compra marcada, menú cambiado…). */
    override fun onStop() {
        super.onStop()
        val app = applicationContext
        lifecycleScope.launch { actualizarWidgets(app) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AccesoPruebas.procesar(intent, this)
        recibirCompartido(intent)
        recibirDestino(intent)
    }

    /** Toque en un widget: abrir la app en la compra, el menú o una receta. */
    private fun recibirDestino(intent: Intent?) {
        intent?.getStringExtra(Destino.EXTRA)?.let(appViewModel::recibirDestino)
    }

    /** «Compartir → El Palomar» desde otra app: si el texto trae un enlace, se abre una receta nueva con él. */
    private fun recibirCompartido(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        EnlaceCompartido.extraer(intent.getStringExtra(Intent.EXTRA_TEXT))?.let(appViewModel::recibirEnlace)
    }
}
