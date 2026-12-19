package com.juangarciaoro.elpalomar.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.juangarciaoro.elpalomar.MainActivity
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors

/*
 * Piezas comunes de los widgets (Glance).
 * Glance no admite fuentes propias: los títulos usan la condensada del sistema, que se parece a Barlow Condensed.
 */

internal fun color(c: Color) = ColorProvider(c)

private val CONDENSADA = FontFamily("sans-serif-condensed")

internal fun estiloTitulo(c: Color = PalomarColors.Cal, tam: Int = 17) =
    TextStyle(color = color(c), fontSize = tam.sp, fontWeight = FontWeight.Bold, fontFamily = CONDENSADA)

internal fun estiloEtiqueta(c: Color = PalomarColors.Secundario) =
    TextStyle(color = color(c), fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = CONDENSADA)

internal fun estiloTexto(c: Color = PalomarColors.Tinta, tam: Int = 15) = TextStyle(color = color(c), fontSize = tam.sp)

/** Línea fina de separación. */
@Composable
internal fun Separador() {
    Box(GlanceModifier.fillMaxWidth().height(1.dp).background(PalomarColors.Linea)) {}
}

/** Franja cobalto de arriba, como la Cabecera de la app. */
@Composable
internal fun CabeceraWidget(contenido: @Composable () -> Unit) {
    Column(GlanceModifier.fillMaxWidth()) {
        Box(GlanceModifier.fillMaxWidth().background(PalomarColors.Cobalto).padding(horizontal = 12.dp, vertical = 8.dp)) { contenido() }
        Box(GlanceModifier.fillMaxWidth().height(3.dp).background(PalomarColors.Albero)) {}
    }
}

/** Sin sesión o sin hogar: invitación a abrir la app. */
@Composable
internal fun AbreLaApp(context: Context) {
    Box(
        GlanceModifier.fillMaxSize().background(PalomarColors.Cal).padding(16.dp).clickable(abrirApp(context, Destino.INICIO)),
        contentAlignment = Alignment.Center,
    ) {
        Text("Abre El Palomar para empezar", style = estiloTexto(PalomarColors.Secundario))
    }
}

/**
 * Dónde se abre la app al tocar un widget. Viaja como extra del Intent y lo atiende AppPrincipal.
 * Formato: "compra", "compra-anadir", "menu" o "receta:<id>".
 */
object Destino {
    const val EXTRA = "destino"
    const val INICIO = "inicio"
    const val COMPRA = "compra"
    const val COMPRA_ANADIR = "compra-anadir"
    const val MENU = "menu"
    const val BEBE_TOMAS = "bebe-tomas"
    const val BEBE_SUENO = "bebe-sueno"
    fun receta(id: String) = "receta:$id"
}

/** Abre la app en `destino`. La Uri distingue los Intents entre sí (Android ignora los extras al compararlos). */
internal fun abrirApp(context: Context, destino: String): Action = actionStartActivity(
    Intent(context, MainActivity::class.java)
        .setData(Uri.parse("palomar://widget/$destino"))
        .putExtra(Destino.EXTRA, destino)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
)

/** Vuelve a pintar todos los widgets (la app lo llama al pasar a segundo plano, por si ha cambiado algo). */
suspend fun actualizarWidgets(context: Context) {
    runCatching { WidgetCompra().updateAll(context) }
    runCatching { WidgetMenu().updateAll(context) }
    actualizarWidgetsBebe(context)
}
