package com.juangarciaoro.elpalomar.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.juangarciaoro.elpalomar.ui.AppViewModel
import com.juangarciaoro.elpalomar.ui.EstadoApp
import com.juangarciaoro.elpalomar.ui.ajustes.AjustesScreen
import com.juangarciaoro.elpalomar.ui.compra.CompraScreen
import com.juangarciaoro.elpalomar.ui.components.BarraPestanas
import com.juangarciaoro.elpalomar.ui.components.Pestana
import com.juangarciaoro.elpalomar.ui.hogar.SinHogarScreen
import com.juangarciaoro.elpalomar.ui.inicio.InicioScreen
import com.juangarciaoro.elpalomar.ui.menu.MenuScreen
import com.juangarciaoro.elpalomar.ui.recetas.RecetaDetalleScreen
import com.juangarciaoro.elpalomar.ui.recetas.RecetasScreen
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors

object Rutas {
    const val INICIO = "inicio"
    const val COMPRA = "compra"
    const val MENU = "menu"
    const val RECETAS = "recetas"
    const val RECETA = "receta" // detalle: receta/{id}
    const val AJUSTES = "ajustes"
    const val OTRO_HOGAR = "otro-hogar"
}

private val PESTANAS = listOf(
    Pestana(Rutas.INICIO, "Inicio"),
    Pestana(Rutas.COMPRA, "Compra"),
    Pestana(Rutas.MENU, "Menú"),
    Pestana(Rutas.RECETAS, "Recetas"),
)

/** App con hogar activo: contenido de la pestaña actual + barra inferior. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppPrincipal(estado: EstadoApp.ConHogar, vm: AppViewModel) {
    val nav = rememberNavController()
    val entrada by nav.currentBackStackEntryAsState()
    val rutaActual = entrada?.destination?.route
    val cab = DatosCabecera.de(estado)

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal)) {
        Box(Modifier.weight(1f)) {
            NavHost(navController = nav, startDestination = Rutas.INICIO) {
                composable(Rutas.INICIO) { InicioScreen(cab, onAbrirAjustes = { nav.navigate(Rutas.AJUSTES) }) }
                composable(Rutas.COMPRA) { CompraScreen(cab, estado.hogarId) }
                composable(Rutas.MENU) { MenuScreen(cab, estado.hogarId) }
                composable(Rutas.RECETAS) { RecetasScreen(cab, estado.hogarId, onAbrir = { id -> nav.navigate("${Rutas.RECETA}/$id") }) }
                composable("${Rutas.RECETA}/{id}") { entrada ->
                    RecetaDetalleScreen(estado.hogarId, entrada.arguments?.getString("id").orEmpty(), onVolver = { nav.popBackStack() })
                }
                composable(Rutas.AJUSTES) {
                    AjustesScreen(
                        estado = estado,
                        onVolver = { nav.popBackStack() },
                        onOtroHogar = { nav.navigate(Rutas.OTRO_HOGAR) },
                        onActivarHogar = { id -> vm.activarHogar(id); nav.popBackStack(Rutas.INICIO, inclusive = false) },
                        onCambiarMiNombre = vm::cambiarMiNombre,
                        onSalirDelHogar = vm::salirDelHogar,
                        onCerrarSesion = vm::salir,
                    )
                }
                composable(Rutas.OTRO_HOGAR) {
                    SinHogarScreen(
                        nombreUsuario = cab.nombreUsuario,
                        otrosHogares = emptyList(),
                        onCrear = vm::crearHogar,
                        onUnirse = vm::unirse,
                        onActivar = vm::activarHogar,
                        onVolver = { nav.popBackStack(Rutas.INICIO, inclusive = false) },
                    )
                }
            }
        }
        // Con el teclado abierto se oculta la barra para dejar sitio a lo que se escribe.
        if (PESTANAS.any { it.ruta == rutaActual } && !WindowInsets.isImeVisible) {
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
