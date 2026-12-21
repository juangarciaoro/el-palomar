package com.juangarciaoro.elpalomar.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.platform.LocalContext
import com.juangarciaoro.elpalomar.data.estadoConexion
import com.juangarciaoro.elpalomar.ui.components.AvisoSinConexion
import com.juangarciaoro.elpalomar.ui.components.AvisoActualizacion
import com.juangarciaoro.elpalomar.Actualizaciones
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.juangarciaoro.elpalomar.widget.Destino
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.juangarciaoro.elpalomar.ui.bebe.AlimentoScreen
import com.juangarciaoro.elpalomar.ui.bebe.Apartado
import com.juangarciaoro.elpalomar.ui.bebe.BebeScreen
import com.juangarciaoro.elpalomar.ui.bebe.SemanaSuenoScreen
import com.juangarciaoro.elpalomar.ui.bebe.SemanaTomasScreen
import com.juangarciaoro.elpalomar.ui.catalogo.CatalogoScreen
import com.juangarciaoro.elpalomar.ui.compra.CompraScreen
import com.juangarciaoro.elpalomar.ui.components.BarraPestanas
import com.juangarciaoro.elpalomar.ui.components.Pestana
import com.juangarciaoro.elpalomar.ui.hogar.SinHogarScreen
import com.juangarciaoro.elpalomar.ui.inicio.InicioScreen
import com.juangarciaoro.elpalomar.ui.menu.MenuScreen
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.juangarciaoro.elpalomar.ui.recetas.EditarRecetaScreen
import com.juangarciaoro.elpalomar.ui.recetas.RecetaDetalleScreen
import com.juangarciaoro.elpalomar.ui.recetas.RecetasScreen
import com.juangarciaoro.elpalomar.ui.temporada.TemporadaScreen
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors

object Rutas {
    const val INICIO = "inicio"
    const val COMPRA = "compra"
    const val MENU = "menu"
    const val RECETAS = "recetas"
    const val RECETA = "receta" // detalle: receta/{id}
    const val EDITAR_RECETA = "editar-receta" // editar-receta/{id | nueva}?enlace=…
    const val NUEVA = "nueva"
    const val TEMPORADA = "temporada"
    const val CATALOGO = "catalogo"
    const val AJUSTES = "ajustes"
    const val OTRO_HOGAR = "otro-hogar"
    const val BEBE = "bebe"
    const val BEBE_SEMANA_TOMAS = "bebe-semana-tomas"
    const val BEBE_SEMANA_SUENO = "bebe-semana-sueno"
    const val BEBE_ALIMENTO = "bebe-alimento" // bebe-alimento/{id}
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
    val bebe = estado.perfil.bebe
    // La pestaña Bebé solo existe si el hogar tiene la sección encendida (Ajustes → Secciones del hogar).
    val pestanas = if (bebe.activo) PESTANAS + Pestana(Rutas.BEBE, bebe.titulo.takeIf { it.length <= 8 } ?: "Bebé") else PESTANAS
    // Apartado de Bebé pedido desde un widget (tomas o sueño).
    var apartadoBebe by remember { mutableStateOf<Apartado?>(null) }
    // Cambiar de pestaña como lo hace la barra (sin apilar pantallas y recordando dónde se estaba).
    val irAPestana = { ruta: String ->
        nav.navigate(ruta) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Desde el «+» del widget de la compra: la caja «¿Qué falta?» se abre con el teclado.
    var enfocarAnadir by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val hayRed by remember { estadoConexion(context.applicationContext) }
        .collectAsStateWithLifecycle(initialValue = true)
    Column(Modifier.fillMaxSize().background(PalomarColors.Cal)) {
        Box(Modifier.weight(1f)) {
            NavHost(navController = nav, startDestination = Rutas.INICIO) {
                composable(Rutas.INICIO) {
                    InicioScreen(
                        cab, estado.hogarId,
                        onAbrirAjustes = { nav.navigate(Rutas.AJUSTES) },
                        onAbrirReceta = { id -> nav.navigate("${Rutas.RECETA}/$id") },
                        onIrAlMenu = { irAPestana(Rutas.MENU) },
                        onIrALaCompra = { irAPestana(Rutas.COMPRA) },
                    )
                }
                composable(Rutas.COMPRA) {
                    CompraScreen(
                        cab, estado.hogarId, estado.perfil.inicioSemana,
                        onTemporada = { nav.navigate(Rutas.TEMPORADA) },
                        enfocarAnadir = enfocarAnadir,
                        onEnfocado = { enfocarAnadir = false },
                    )
                }
                composable(Rutas.CATALOGO) { CatalogoScreen(estado.hogarId, onVolver = { nav.popBackStack() }) }
                composable(Rutas.TEMPORADA) { TemporadaScreen(estado.hogarId, onVolver = { nav.popBackStack() }) }
                composable(Rutas.MENU) { MenuScreen(cab, estado.hogarId, estado.perfil.inicioSemana) }
                composable(Rutas.RECETAS) {
                    RecetasScreen(
                        cab, estado.hogarId,
                        onAbrir = { id -> nav.navigate("${Rutas.RECETA}/$id") },
                        onNueva = { nav.navigate("${Rutas.EDITAR_RECETA}/${Rutas.NUEVA}") },
                    )
                }
                composable("${Rutas.RECETA}/{id}") { entrada ->
                    val id = entrada.arguments?.getString("id").orEmpty()
                    RecetaDetalleScreen(
                        estado.hogarId, id,
                        onVolver = { nav.popBackStack() },
                        onEditar = { nav.navigate("${Rutas.EDITAR_RECETA}/$id") },
                    )
                }
                composable(
                    "${Rutas.EDITAR_RECETA}/{id}?enlace={enlace}",
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType },
                        navArgument("enlace") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entrada ->
                    val id = entrada.arguments?.getString("id")?.takeIf { it != Rutas.NUEVA }
                    EditarRecetaScreen(
                        hogarId = estado.hogarId,
                        recetaId = id,
                        enlaceInicial = entrada.arguments?.getString("enlace"),
                        onVolver = { nav.popBackStack() },
                        // Al guardar se va al detalle de la receta (sustituyendo al formulario).
                        onGuardada = { guardada ->
                            nav.popBackStack()
                            if (id == null) nav.navigate("${Rutas.RECETA}/$guardada")
                        },
                        onBorrada = { nav.popBackStack(Rutas.RECETAS, inclusive = false) },
                    )
                }
                composable(Rutas.AJUSTES) {
                    AjustesScreen(
                        estado = estado,
                        onVolver = { nav.popBackStack() },
                        onOtroHogar = { nav.navigate(Rutas.OTRO_HOGAR) },
                        onCatalogo = { nav.navigate(Rutas.CATALOGO) },
                        onActivarHogar = { id -> vm.activarHogar(id); nav.popBackStack(Rutas.INICIO, inclusive = false) },
                        onCambiarMiNombre = vm::cambiarMiNombre,
                        onSalirDelHogar = vm::salirDelHogar,
                        onCerrarSesion = vm::salir,
                        onBorrarCuenta = vm::borrarCuenta,
                    )
                }
                composable(Rutas.BEBE) { entrada ->
                    // Día elegido en la tabla de «La semana» (lo deja allí al volver).
                    val diaPedido by entrada.savedStateHandle.getStateFlow<Long?>(DIA_BEBE, null).collectAsStateWithLifecycle()
                    BebeScreen(
                        cab, estado.hogarId, bebe,
                        apartadoInicial = apartadoBebe,
                        onApartadoAtendido = { apartadoBebe = null },
                        onSemanaTomas = { nav.navigate(Rutas.BEBE_SEMANA_TOMAS) },
                        onSemanaSueno = { nav.navigate(Rutas.BEBE_SEMANA_SUENO) },
                        onAlimento = { id -> nav.navigate("${Rutas.BEBE_ALIMENTO}/$id") },
                        diaPedido = diaPedido?.let(java.time.LocalDate::ofEpochDay),
                        onDiaAtendido = { entrada.savedStateHandle[DIA_BEBE] = null },
                    )
                }
                // Al tocar un día de la tabla, se lo deja a la pantalla del bebé y se vuelve a ella.
                val verDiaBebe: (java.time.LocalDate) -> Unit = { dia ->
                    nav.previousBackStackEntry?.savedStateHandle?.set(DIA_BEBE, dia.toEpochDay())
                    nav.popBackStack()
                }
                composable(Rutas.BEBE_SEMANA_TOMAS) { SemanaTomasScreen(estado.hogarId, cab.nombreUsuario, onVolver = { nav.popBackStack() }, onVerDia = verDiaBebe) }
                composable(Rutas.BEBE_SEMANA_SUENO) { SemanaSuenoScreen(estado.hogarId, cab.nombreUsuario, onVolver = { nav.popBackStack() }, onVerDia = verDiaBebe) }
                composable("${Rutas.BEBE_ALIMENTO}/{id}") { entrada ->
                    AlimentoScreen(estado.hogarId, entrada.arguments?.getString("id").orEmpty(), cab.nombreUsuario, onVolver = { nav.popBackStack() })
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
        val conBarra = pestanas.any { it.ruta == rutaActual } && !WindowInsets.isImeVisible
        // Sin red, una franja encima de la barra (o del borde inferior si no hay barra).
        val actualizacionLista by Actualizaciones.lista.collectAsStateWithLifecycle()
        if (actualizacionLista) {
            AvisoActualizacion(
                onReiniciar = Actualizaciones::reiniciar,
                modifier = if (conBarra || !hayRed) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars),
            )
        }
        if (!hayRed) {
            AvisoSinConexion(
                if (conBarra) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars),
            )
        }
        if (conBarra) {
            BarraPestanas(pestanas, rutaActual, onSeleccionar = { p -> irAPestana(p.ruta) })
        }
    }

    // Enlace compartido desde otra app → formulario de receta nueva con el enlace ya puesto.
    val enlace by vm.enlaceCompartido.collectAsStateWithLifecycle()
    LaunchedEffect(enlace) {
        val e = enlace ?: return@LaunchedEffect
        nav.navigate("${Rutas.EDITAR_RECETA}/${Rutas.NUEVA}?enlace=${Uri.encode(e)}")
        vm.enlaceAtendido()
    }

    // Toque en un widget → la pestaña o receta correspondiente (ver widget/Comun.kt, Destino).
    val destino by vm.destino.collectAsStateWithLifecycle()
    LaunchedEffect(destino) {
        val d = destino ?: return@LaunchedEffect
        when {
            d == Destino.COMPRA -> irAPestana(Rutas.COMPRA)
            d == Destino.COMPRA_ANADIR -> { enfocarAnadir = true; irAPestana(Rutas.COMPRA) }
            d == Destino.MENU -> irAPestana(Rutas.MENU)
            d == Destino.BEBE_TOMAS || d == Destino.BEBE_SUENO -> {
                if (bebe.activo) {
                    apartadoBebe = if (d == Destino.BEBE_SUENO) Apartado.SUENO else Apartado.TOMAS
                    irAPestana(Rutas.BEBE)
                } else {
                    nav.navigate(Rutas.AJUSTES) // sección apagada: el widget lo dice y abre Ajustes
                }
            }
            d.startsWith("receta:") -> nav.navigate("${Rutas.RECETA}/${d.removePrefix("receta:")}")
            else -> irAPestana(Rutas.INICIO)
        }
        vm.destinoAtendido()
    }
}

/** Clave del savedStateHandle con el día (epochDay) que «La semana» pide enseñar en la pantalla del bebé. */
private const val DIA_BEBE = "diaBebe"
