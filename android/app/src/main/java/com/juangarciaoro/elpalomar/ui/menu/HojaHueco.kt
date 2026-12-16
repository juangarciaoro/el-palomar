package com.juangarciaoro.elpalomar.ui.menu

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juangarciaoro.elpalomar.data.modelo.Franja
import com.juangarciaoro.elpalomar.data.modelo.Hueco
import com.juangarciaoro.elpalomar.data.modelo.Momento
import com.juangarciaoro.elpalomar.data.modelo.Receta
import com.juangarciaoro.elpalomar.data.modelo.TipoHueco
import com.juangarciaoro.elpalomar.ui.components.BotonPrincipal
import com.juangarciaoro.elpalomar.ui.components.BotonSecundario
import com.juangarciaoro.elpalomar.ui.components.CampoTexto
import com.juangarciaoro.elpalomar.ui.components.Iconos
import com.juangarciaoro.elpalomar.ui.components.Miniatura
import com.juangarciaoro.elpalomar.ui.components.Opcion
import com.juangarciaoro.elpalomar.ui.components.Separador
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import java.time.format.TextStyle
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera

/**
 * Hoja para decidir qué se come en un hueco del menú: receta, plato libre, fuera de casa o sobras.
 * Si es una receta, permite mandar sus ingredientes a la compra.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HojaHueco(
    edicion: Edicion,
    hueco: Hueco?,
    anterior: Hueco?,
    recetas: Map<String, Receta>,
    vm: MenuViewModel,
    compraVersion: Int, // fuerza a recomponer cuando cambia la compra ("ya en la compra")
    onCerrar: () -> Unit,
    onMover: () -> Unit,
) {
    var texto by remember(edicion) { mutableStateOf("") }
    val historial by vm.historial.collectAsStateWithLifecycle()
    val temporada by vm.temporada.collectAsStateWithLifecycle()
    val estadoHoja = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Solo una receta "de verdad" ofrece ingredientes (las sobras guardan la receta de origen solo por la foto).
    val receta = hueco?.takeIf { it.tipo == TipoHueco.RECETA }?.recetaId?.let { recetas[it] }

    /** Guarda el hueco. Con una receta la hoja sigue abierta (para añadir sus ingredientes a la compra). */
    fun guardar(nuevo: Hueco?) {
        vm.guardar(edicion.fecha, edicion.franja, nuevo)
        texto = ""
        if (nuevo?.tipo != TipoHueco.RECETA) onCerrar()
    }

    val diaSemana = edicion.fecha.dayOfWeek.getDisplayName(TextStyle.FULL, DatosCabecera.ES)
    ModalBottomSheet(
        onDismissRequest = onCerrar, sheetState = estadoHoja,
        shape = RoundedCornerShape(0.dp), containerColor = PalomarColors.Cal, dragHandle = null,
    ) {
        // Franja cobalto superior; si la hoja llega arriba, también cubre la barra de estado.
        Box(Modifier.fillMaxWidth().background(PalomarColors.Cobalto).windowInsetsPadding(WindowInsets.statusBars).height(6.dp))
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(16.dp).padding(bottom = 16.dp)) {
            Text(
                "${diaSemana.uppercase()} ${edicion.fecha.dayOfMonth} · ${edicion.franja.etiqueta.uppercase()}",
                style = PalomarType.Etiqueta, color = PalomarColors.Cobalto,
            )
            Text(
                textoHueco(hueco, receta),
                style = PalomarType.Seccion.copy(fontSize = 26.sp, lineHeight = 28.sp),
                color = if (hueco == null) PalomarColors.Apagado else PalomarColors.Tinta,
                modifier = Modifier.padding(top = 4.dp),
            )

            // Ingredientes de la receta elegida → compra
            if (receta != null && receta.ingredientes.isNotEmpty()) {
                SeccionHoja("Ingredientes")
                receta.ingredientes.forEach { ing ->
                    val ya = remember(compraVersion, ing) { vm.enLaCompra(ing) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                            .clickable(enabled = !ya, role = Role.Button) { vm.anadirALaCompra(listOf(ing)) },
                    ) {
                        Text(
                            listOf(ing.cantidad, ing.nombre).filter { it.isNotBlank() }.joinToString(" "),
                            style = PalomarType.Cuerpo, color = PalomarColors.Tinta, modifier = Modifier.weight(1f),
                        )
                        if (ya) Text("EN LA COMPRA", style = PalomarType.Etiqueta, color = PalomarColors.Secundario)
                        else Iconos.Mas(PalomarColors.Cobalto, tam = 20.dp)
                    }
                    Separador()
                }
                val faltan = receta.ingredientes.count { !vm.enLaCompra(it) }
                if (faltan > 0) {
                    Spacer(Modifier.height(12.dp))
                    BotonPrincipal("Añadir $faltan a la compra", onClick = { vm.anadirALaCompra(receta.ingredientes) }, modifier = Modifier.fillMaxWidth())
                }
            }

            SeccionHoja(if (hueco == null) "¿Qué hay?" else "Cambiar por")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Opcion("Fuera de casa", hueco?.tipo == TipoHueco.FUERA, onClick = { guardar(Hueco(TipoHueco.FUERA, texto = texto.trim())) })
                if (anterior != null) {
                    val de = textoHueco(anterior, anterior.recetaId?.let { recetas[it] })
                    // Se guarda también la receta de origen, para mostrar su foto.
                    Opcion("Sobras: $de", hueco?.tipo == TipoHueco.SOBRAS, onClick = { guardar(Hueco(TipoHueco.SOBRAS, recetaId = anterior.recetaId, texto = de)) })
                }
                if (hueco != null) Opcion("Mover a otro hueco", false, onClick = onMover)
                if (hueco != null) Opcion("Vaciar", false, onClick = { guardar(null) })
            }
            Spacer(Modifier.height(12.dp))
            CampoTexto(texto, { texto = it.take(80) }, "Busca una receta o escribe un plato")
            if (texto.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                BotonSecundario(
                    "Poner «${texto.trim()}»",
                    onClick = { guardar(Hueco(TipoHueco.TEXTO, texto = texto.trim())) }, modifier = Modifier.fillMaxWidth(),
                )
            }

            val elegir = { r: Receta -> guardar(Hueco(TipoHueco.RECETA, recetaId = r.id, texto = r.nombre)) }
            if (texto.isBlank()) {
                // Sin buscar: primero las sugerencias (temporada, no repetir, costumbre) y luego todas las demás.
                val opciones = remember(edicion, recetas, historial, temporada) {
                    vm.opcionesPara(edicion.fecha, edicion.franja, historial, temporada)
                }
                if (opciones.sugerencias.isNotEmpty()) {
                    SeccionHoja("Sugerencias")
                    opciones.sugerencias.forEach { s -> FilaReceta(s.receta, s.motivo, s.esAviso, s.receta.id == hueco?.recetaId) { elegir(s.receta) } }
                }
                SeccionHoja(if (opciones.sugerencias.isEmpty()) "Recetas" else "Todas")
                opciones.resto.forEach { s -> FilaReceta(s.receta, s.motivo, s.esAviso, s.receta.id == hueco?.recetaId) { elegir(s.receta) } }
            } else {
                val opciones = vm.recetasPara(edicion.franja, texto).take(20)
                SeccionHoja("Recetas")
                opciones.forEach { r -> FilaReceta(r, null, false, r.id == hueco?.recetaId) { elegir(r) } }
                if (opciones.isEmpty()) Text("Ninguna receta con ese nombre.", style = PalomarType.Nota, color = PalomarColors.Secundario)
            }
        }
    }
}

@Composable
private fun SeccionHoja(texto: String) {
    Text(texto.uppercase(), style = PalomarType.Etiqueta, color = PalomarColors.Cobalto, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
}

/** Una receta en la lista de la hoja: miniatura, nombre, franja (si no vale para las dos) y el porqué. */
@Composable
private fun FilaReceta(r: Receta, motivo: String?, esAviso: Boolean, elegida: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
    ) {
        Miniatura(r.miniatura, tam = 48.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(r.nombre, style = PalomarType.Cuerpo, color = PalomarColors.Tinta, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (r.momento != Momento.AMBOS) Text(r.momento.etiqueta.uppercase(), style = PalomarType.Etiqueta.copy(fontSize = 11.sp), color = PalomarColors.Secundario)
            if (!motivo.isNullOrBlank()) {
                Text(
                    motivo,
                    style = PalomarType.Nota,
                    // Repetida hace poco o con algo fuera de temporada, en almagra; lo demás, en gris.
                    color = if (esAviso) PalomarColors.Almagra else PalomarColors.Secundario,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (elegida) Iconos.Check(PalomarColors.Almagra, tam = 20.dp)
    }
}

