package com.juangarciaoro.elpalomar.ui.navigation

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.juangarciaoro.elpalomar.ui.EstadoApp
import com.juangarciaoro.elpalomar.ui.ajustes.AjustesScreen
import com.juangarciaoro.elpalomar.ui.compra.CompraScreen
import com.juangarciaoro.elpalomar.ui.components.BarraPestanas
import com.juangarciaoro.elpalomar.ui.components.Pestana
import com.juangarciaoro.elpalomar.ui.inicio.InicioScreen
import com.juangarciaoro.elpalomar.ui.menu.MenuScreen
import com.juangarciaoro.elpalomar.ui.recetas.RecetasScreen
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors

object Rutas {
    const val INICIO = "inicio"
    const val COMPRA = "compra"
    const val MENU = "menu"
    const val RECETAS = "recetas"
    const val AJUSTES = "ajustes"
}

private val PESTANAS = listOf(
    Pestana(Rutas.INICIO, "Inicio"),
    Pestana(Rutas.COMPRA, "Compra"),
    Pestana(Rutas.MENU, "Menú"),
    Pestana(Rutas.RECETAS, "Recetas"),
)

/** App con sesión iniciada: contenido de la pestaña actual + barra inferior. */
@Composable
fun AppPrincipal(estado: EstadoApp.ConSesion, onSalir: (Context) -> Unit) {
    val nav = rememberNavController()
    val entrada by nav.currentBackStackEntryAsState()
    val rutaActual = entrada?.destination?.route
    val cab = DatosCabecera.de(estado)

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal)) {
        Box(Modifier.weight(1f)) {
            NavHost(navController = nav, startDestination = Rutas.INICIO) {
                composable(Rutas.INICIO) { InicioScreen(cab, onAbrirAjustes = { nav.navigate(Rutas.AJUSTES) }) }
                composable(Rutas.COMPRA) { CompraScreen(cab) }
                composable(Rutas.MENU) { MenuScreen(cab) }
                composable(Rutas.RECETAS) { RecetasScreen(cab) }
                composable(Rutas.AJUSTES) { AjustesScreen(estado, onVolver = { nav.popBackStack() }, onSalir = onSalir) }
            }
        }
        if (PESTANAS.any { it.ruta == rutaActual }) {
            BarraPestanas(PESTANAS, rutaActual, onSeleccionar = { p ->
                nav.navigate(p.ruta) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            })
        }
    }
}
