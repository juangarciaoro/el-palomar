package com.juangarciaoro.elpalomar

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.juangarciaoro.elpalomar.data.modelo.EnlaceCompartido
import com.juangarciaoro.elpalomar.ui.AppViewModel
import com.juangarciaoro.elpalomar.ui.EstadoApp
import com.juangarciaoro.elpalomar.ui.PalomarRoot
import com.juangarciaoro.elpalomar.ui.theme.PalomarTheme

class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels { AppViewModel.Factory }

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

        setContent {
            PalomarTheme {
                PalomarRoot(appViewModel)
            }
        }
        AccesoPruebas.procesar(intent, this) // solo hace algo en debug
        // Solo la primera vez: al recrearse la Activity (girar pantalla…) el intent sería el mismo.
        if (savedInstanceState == null) recibirCompartido(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AccesoPruebas.procesar(intent, this)
        recibirCompartido(intent)
    }

    /** «Compartir → El Palomar» desde otra app: si el texto trae un enlace, se abre una receta nueva con él. */
    private fun recibirCompartido(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        EnlaceCompartido.extraer(intent.getStringExtra(Intent.EXTRA_TEXT))?.let(appViewModel::recibirEnlace)
    }
}
