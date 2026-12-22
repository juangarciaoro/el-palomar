package com.juangarciaoro.elpalomar.ui.ajustes

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juangarciaoro.elpalomar.data.Invitacion
import com.juangarciaoro.elpalomar.data.Miembro
import com.juangarciaoro.elpalomar.data.modelo.ConfigBebe
import com.juangarciaoro.elpalomar.data.modelo.Franja
import com.juangarciaoro.elpalomar.data.modelo.InicioSemana
import com.juangarciaoro.elpalomar.ui.EstadoApp
import com.juangarciaoro.elpalomar.ui.components.BotonPrincipal
import com.juangarciaoro.elpalomar.ui.components.BotonSecundario
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.DialogoConfirmar
import com.juangarciaoro.elpalomar.ui.components.DialogoTexto
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Opcion
import androidx.compose.ui.graphics.RectangleShape
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.components.TituloSeccion
import com.juangarciaoro.elpalomar.ui.hogar.HogarViewModel
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Política de privacidad publicada en GitHub Pages (Play la exige). */
private const val URL_PRIVACIDAD = "https://juangarciaoro.github.io/el-palomar/privacy.html"

private val FORMATO_NACIMIENTO = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", DatosCabecera.ES)

private val FORMATO_CADUCA = DateTimeFormatter.ofPattern("EEEE d 'a las' HH:mm", DatosCabecera.ES)

@Composable
fun AjustesScreen(
    estado: EstadoApp.ConHogar,
    onVolver: () -> Unit,
    onOtroHogar: () -> Unit,
    onCatalogo: () -> Unit,
    onActivarHogar: (String) -> Unit,
    onCambiarMiNombre: (String) -> Unit,
    onSalirDelHogar: () -> Unit,
    onCerrarSesion: (Context) -> Unit,
    onBorrarCuenta: (Context) -> Unit,
) {
    val perfil = estado.perfil
    val vm: HogarViewModel = viewModel(
        key = "hogar-${estado.hogarId}",
        factory = HogarViewModel.factory(estado.hogarId, estado.usuario.uid, perfil.hogarDuenoId, perfil.hogarIds),
    )
    val miembros by vm.miembros.collectAsStateWithLifecycle()
    val invitaciones by vm.invitaciones.collectAsStateWithLifecycle()
    val misHogares by vm.misHogares.collectAsStateWithLifecycle()
    val generando by vm.generando.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var editandoMiNombre by remember { mutableStateOf(false) }
    var editandoHogar by remember { mutableStateOf(false) }
    var editandoSemana by remember { mutableStateOf(false) }
    var editandoNombreBebe by remember { mutableStateOf(false) }
    var editandoNacimiento by remember { mutableStateOf(false) }
    var quitando by remember { mutableStateOf<Miembro?>(null) }
    var confirmarSalir by remember { mutableStateOf(false) }
    var confirmarCerrarSesion by remember { mutableStateOf(false) }
    var confirmarBorrarCuenta by remember { mutableStateOf(false) }

    val esDueno = perfil.hogarDuenoId == estado.usuario.uid
    val hogarNombre = perfil.hogarNombre ?: "Hogar"

    Column(Modifier.fillMaxSize().background(PalomarColors.Cal).windowInsetsPadding(WindowInsets.navigationBars)) {
        Cabecera(
            titulo = "Ajustes",
            subtitulo = hogarNombre,
            navegacion = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "Volver" }
                        .clickable(role = Role.Button, onClick = onVolver),
                ) { Iconos.Volver(PalomarColors.SobreMarca) }
            },
        )
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {

            TituloSeccion("Tú")
            Fila("Nombre", perfil.nombre ?: "—", accion = "Cambiar") { editandoMiNombre = true }
            Fila("Correo", estado.usuario.email ?: "—")

            TituloSeccion("Hogar")
            Fila("Nombre", hogarNombre, accion = if (perfil.esAdmin) "Cambiar" else null) { editandoHogar = true }
            Fila(
                "Semana del menú",
                perfil.inicioSemana.describir().replaceFirstChar { it.uppercase() },
                accion = if (perfil.esAdmin) "Cambiar" else null,
            ) { editandoSemana = true }
            Text("MIEMBROS", style = PalomarType.Etiqueta, color = PalomarColors.Cobalto, modifier = Modifier.padding(top = 14.dp))
            miembros.forEach { m ->
                val puedeQuitar = perfil.esAdmin && !m.esDueno && m.uid != estado.usuario.uid
                Fila(
                    etiqueta = when { m.esDueno -> "Dueño"; m.esAdmin -> "Admin"; else -> "Miembro" },
                    // Tu nombre sale del perfil (al día); el de los demás se lee al abrir Ajustes.
                    valor = if (m.uid == estado.usuario.uid) "${perfil.nombre ?: m.nombre} (tú)" else m.nombre,
                    accion = if (puedeQuitar) "Quitar" else null,
                    colorAccion = PalomarColors.Almagra,
                ) { quitando = m }
            }

            if (perfil.esAdmin) {
                TituloSeccion("Invitar")
                Text(
                    "Crea un código y pásaselo a quien quieras añadir. Lo escribe al entrar en la app. Vale 48 horas y sirve para varias personas.",
                    style = PalomarType.Nota, color = PalomarColors.Secundario,
                )
                invitaciones.sortedByDescending { it.caduca }.forEach { inv ->
                    CodigoInvitacion(inv, onCompartir = { compartir(context, hogarNombre, inv) }, onAnular = { vm.revocar(inv.codigo) })
                }
                Spacer(Modifier.height(12.dp))
                BotonPrincipal(
                    if (generando) "Creando…" else "Crear código",
                    onClick = vm::invitar, enabled = !generando, modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, style = PalomarType.Nota, color = PalomarColors.Almagra, modifier = Modifier.padding(top = 8.dp)) }
            }

            // Secciones opcionales del hogar (de momento, solo Bebé). Apagadas por defecto.
            TituloSeccion("Secciones del hogar")
            val bebe = perfil.bebe
            FilaInterruptor(
                "Bebé",
                "Tomas de biberón, sueño y alimentos que va probando. Añade una pestaña y sus widgets.",
                activo = bebe.activo, habilitado = perfil.esAdmin,
            ) { vm.cambiarBebe(bebe.copy(activo = it)) }
            if (bebe.activo) {
                Fila("Nombre", bebe.nombre ?: "Sin poner (se verá «Bebé»)", accion = if (perfil.esAdmin) "Cambiar" else null) { editandoNombreBebe = true }
                Fila(
                    "Fecha de nacimiento",
                    bebe.nacimiento?.let { n ->
                        n.format(FORMATO_NACIMIENTO) + (ConfigBebe.edad(n, java.time.LocalDate.now())?.let { " · $it" } ?: "")
                    } ?: "Sin poner",
                    accion = if (perfil.esAdmin) "Cambiar" else null,
                ) { editandoNacimiento = true }
                FilaInterruptor(
                    "Apuntar cantidad (ml)",
                    "Tras «A comer», botones rápidos para apuntar los ml del biberón.",
                    activo = bebe.ml, habilitado = perfil.esAdmin,
                ) { vm.cambiarBebe(bebe.copy(ml = it)) }
            }
            if (!perfil.esAdmin) {
                Text("Solo los administradores del hogar pueden cambiarlo.", style = PalomarType.Nota, color = PalomarColors.Secundario, modifier = Modifier.padding(top = 8.dp))
            } else {
                Text("Al apagarla no se borra nada: los datos vuelven al encenderla.", style = PalomarType.Nota, color = PalomarColors.Secundario, modifier = Modifier.padding(top = 8.dp))
            }

            // Mantenimiento: el catálogo se toca poco, por eso vive aquí y no en la Compra.
            TituloSeccion("Compra")
            Fila("", "Catálogo de productos y secciones", accion = "Abrir") { onCatalogo() }

            TituloSeccion("Otros hogares")
            misHogares.filter { it.id != estado.hogarId }.forEach { h ->
                Fila("Hogar", h.nombre, accion = "Usar este") { onActivarHogar(h.id) }
            }
            Fila("", "Crear o unirme a otro hogar", accion = "Ir") { onOtroHogar() }

            TituloSeccion("App")
            Fila("Versión", versionApp(context))
            Fila("", "Política de privacidad", accion = "Ver") {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(URL_PRIVACIDAD)))
            }

            Spacer(Modifier.height(28.dp))
            if (!esDueno) {
                BotonSecundario("Salir de este hogar", onClick = { confirmarSalir = true }, color = PalomarColors.Almagra, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
            }
            BotonSecundario("Cerrar sesión", onClick = { confirmarCerrarSesion = true }, color = PalomarColors.Secundario, modifier = Modifier.fillMaxWidth())

            // Borrar la cuenta (lo exige Google Play). Discreto: no es algo que se use a menudo.
            Spacer(Modifier.height(20.dp))
            Text(
                "BORRAR MI CUENTA", style = PalomarType.Etiqueta, color = PalomarColors.Almagra,
                modifier = Modifier.align(Alignment.CenterHorizontally)
                    .clickable(role = Role.Button) { confirmarBorrarCuenta = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }

    if (editandoMiNombre) {
        DialogoTexto("Tu nombre", perfil.nombre.orEmpty(), "Cómo te verán en el hogar", onCambiarMiNombre) { editandoMiNombre = false }
    }
    if (editandoHogar) {
        DialogoTexto("Nombre del hogar", hogarNombre, "Nombre", vm::renombrar) { editandoHogar = false }
    }
    if (editandoSemana) {
        DialogoInicioSemana(perfil.inicioSemana, vm::cambiarInicioSemana) { editandoSemana = false }
    }
    if (editandoNombreBebe) {
        DialogoTexto("Nombre del bebé", perfil.bebe.nombre.orEmpty(), "Nombre", { vm.cambiarBebe(perfil.bebe.copy(nombre = it.trim())) }) { editandoNombreBebe = false }
    }
    if (editandoNacimiento) {
        DialogoFecha(
            perfil.bebe.nacimiento,
            onGuardar = { vm.cambiarBebe(perfil.bebe.copy(nacimiento = it)) },
            onCancelar = { editandoNacimiento = false },
        )
    }
    quitando?.let { m ->
        DialogoConfirmar(
            "Quitar del hogar", "${m.nombre} dejará de ver la compra, el menú y las recetas de «$hogarNombre».", "Quitar",
            onConfirmar = { vm.expulsar(m) }, onCancelar = { quitando = null },
        )
    }
    if (confirmarSalir) {
        DialogoConfirmar(
            "Salir del hogar", "Dejarás de ver los datos de «$hogarNombre». Para volver necesitarás un código nuevo.", "Salir",
            onConfirmar = onSalirDelHogar, onCancelar = { confirmarSalir = false },
        )
    }
    if (confirmarBorrarCuenta) {
        DialogoConfirmar(
            "Borrar mi cuenta",
            "Se borrarán tu cuenta y tu perfil, y saldrás de tus hogares. Si en alguno eres la única persona, " +
                "se borrará con todo lo que tiene (compra, menú y recetas). Si eres el dueño de un hogar con más gente, " +
                "pasará a otra persona. Te pediremos tu cuenta de Google para confirmar. No se puede deshacer.",
            "Borrar",
            // El progreso y los errores los muestra PalomarRoot (encima de cualquier pantalla).
            onConfirmar = { onBorrarCuenta(context) },
            onCancelar = { confirmarBorrarCuenta = false },
        )
    }
    if (confirmarCerrarSesion) {
        DialogoConfirmar(
            "Cerrar sesión", "Para volver a entrar tendrás que elegir tu cuenta de Google. Tus datos y los del hogar no se borran.", "Cerrar sesión",
            onConfirmar = { onCerrarSesion(context) }, onCancelar = { confirmarCerrarSesion = false },
        )
    }
}

/** Fila de dato con acción opcional a la derecha. Toda la fila es pulsable si hay acción. */
@Composable
private fun Fila(
    etiqueta: String,
    valor: String,
    accion: String? = null,
    colorAccion: androidx.compose.ui.graphics.Color = PalomarColors.Cobalto,
    onAccion: () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .then(if (accion != null) Modifier.clickable(role = Role.Button, onClick = onAccion) else Modifier)
            .padding(vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (etiqueta.isNotEmpty()) Text(etiqueta.uppercase(), style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
            Text(valor, style = PalomarType.Cuerpo, color = PalomarColors.Tinta)
        }
        if (accion != null) Text(accion.uppercase(), style = PalomarType.Etiqueta, color = colorAccion)
    }
    Separador()
}

/** Código de invitación grande, como etiqueta de precio, con compartir y anular. */
@Composable
private fun CodigoInvitacion(inv: Invitacion, onCompartir: () -> Unit, onAnular: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.rotate(-2f).background(PalomarColors.Albero).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(inv.codigo, style = PalomarType.Numero.copy(fontSize = 30.sp, lineHeight = 32.sp, letterSpacing = 4.sp), color = PalomarColors.SobreAlbero)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Caduca el ${inv.caduca.atZone(ZoneId.systemDefault()).format(FORMATO_CADUCA)}", style = PalomarType.Nota, color = PalomarColors.Secundario)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("COMPARTIR", style = PalomarType.Etiqueta, color = PalomarColors.Cobalto,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onCompartir).padding(vertical = 12.dp, horizontal = 0.dp))
                Spacer(Modifier.size(16.dp))
                Text("ANULAR", style = PalomarType.Etiqueta, color = PalomarColors.Almagra,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onAnular).padding(vertical = 12.dp))
            }
        }
    }
}

/** «2.0 (8)»: versión que ve la gente y número interno de Play. */
private fun versionApp(context: Context): String = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val codigo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    "${info.versionName} ($codigo)"
}.getOrDefault("—")

private fun compartir(context: Context, hogar: String, inv: Invitacion) {
    val texto = "Te invito a «$hogar» en la app El Palomar. Entra con tu cuenta de Google y escribe este código: ${inv.codigo} (vale 48 horas)."
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
    context.startActivity(Intent.createChooser(intent, "Compartir código"))
}

/**
 * Elegir cuándo empieza la semana del menú: día (L…D) y franja (comida o cena).
 * El final se calcula solo y se muestra debajo para que se vea qué va a pasar.
 */
@Composable
private fun DialogoInicioSemana(actual: InicioSemana, onGuardar: (InicioSemana) -> Unit, onCancelar: () -> Unit) {
    var dia by remember { mutableStateOf(actual.dia) }
    var franja by remember { mutableStateOf(actual.franja) }
    val elegido = InicioSemana(dia, franja)
    AlertDialog(
        onDismissRequest = onCancelar,
        shape = RectangleShape,
        containerColor = PalomarColors.Cal,
        title = { Text("SEMANA DEL MENÚ", style = PalomarType.Seccion, color = PalomarColors.Tinta) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("EMPIEZA EL", style = PalomarType.Etiqueta, color = PalomarColors.Cobalto)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DayOfWeek.entries.forEach { d ->
                        Opcion(
                            // Inicial del día; el miércoles es la X, como en los calendarios.
                            if (d == DayOfWeek.WEDNESDAY) "X" else InicioSemana.nombre(d).take(1),
                            seleccionada = d == dia, onClick = { dia = d },
                            modifier = Modifier.weight(1f).semantics { contentDescription = InicioSemana.nombre(d) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Franja.entries.forEach { f ->
                        Opcion(f.etiqueta, seleccionada = f == franja, onClick = { franja = f }, modifier = Modifier.weight(1f))
                    }
                }
                Text(
                    "Va ${elegido.describir()}. Lo ya planificado no se borra: solo cambia cómo se agrupan los días.",
                    style = PalomarType.Nota, color = PalomarColors.Secundario,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (elegido != actual) onGuardar(elegido); onCancelar() }) {
                Text("GUARDAR", style = PalomarType.Boton, color = PalomarColors.Cobalto)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("CANCELAR", style = PalomarType.Boton, color = PalomarColors.Secundario) }
        },
    )
}

/** Fila con un interruptor a la derecha (cuadrado, como el resto de la app). Toda la fila lo cambia. */
@Composable
private fun FilaInterruptor(titulo: String, nota: String, activo: Boolean, habilitado: Boolean, onCambio: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .then(if (habilitado) Modifier.toggleable(value = activo, role = Role.Switch, onValueChange = onCambio) else Modifier)
            .padding(vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f).padding(end = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(titulo, style = PalomarType.Cuerpo, color = PalomarColors.Tinta)
            Text(nota, style = PalomarType.Nota, color = PalomarColors.Secundario)
        }
        Interruptor(activo, habilitado)
    }
    Separador()
}

/** Interruptor cuadrado: cobalto con la baldosa a la derecha si está encendido. */
@Composable
private fun Interruptor(activo: Boolean, habilitado: Boolean) {
    val fondo = if (activo) PalomarColors.Cobalto else PalomarColors.Linea
    Box(
        contentAlignment = if (activo) Alignment.CenterEnd else Alignment.CenterStart,
        modifier = Modifier.size(width = 52.dp, height = 30.dp)
            .background(if (habilitado) fondo else fondo.copy(alpha = 0.45f))
            .then(if (activo) Modifier else Modifier.border(2.dp, PalomarColors.Apagado))
            .padding(4.dp),
    ) {
        Box(Modifier.size(if (activo) 22.dp else 18.dp).background(if (activo) PalomarColors.Cal else PalomarColors.Apagado))
    }
}

/** Calendario para elegir una fecha pasada (o quitarla). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogoFecha(inicial: LocalDate?, onGuardar: (LocalDate?) -> Unit, onCancelar: () -> Unit) {
    val hoyUtc = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val estado = rememberDatePickerState(
        initialSelectedDateMillis = inicial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= hoyUtc
        },
    )
    val colores = DatePickerDefaults.colors(
        containerColor = PalomarColors.Cal,
        selectedDayContainerColor = PalomarColors.Cobalto,
        todayDateBorderColor = PalomarColors.Cobalto,
        todayContentColor = PalomarColors.Cobalto,
    )
    DatePickerDialog(
        onDismissRequest = onCancelar,
        shape = RectangleShape,
        colors = colores,
        confirmButton = {
            TextButton(onClick = {
                estado.selectedDateMillis?.let { onGuardar(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onCancelar()
            }) { Text("GUARDAR", style = PalomarType.Boton, color = PalomarColors.Cobalto) }
        },
        dismissButton = {
            Row {
                if (inicial != null) {
                    TextButton(onClick = { onGuardar(null); onCancelar() }) { Text("QUITAR", style = PalomarType.Boton, color = PalomarColors.Almagra) }
                }
                TextButton(onClick = onCancelar) { Text("CANCELAR", style = PalomarType.Boton, color = PalomarColors.Secundario) }
            }
        },
    ) {
        DatePicker(state = estado, colors = colores, showModeToggle = false)
    }
}
