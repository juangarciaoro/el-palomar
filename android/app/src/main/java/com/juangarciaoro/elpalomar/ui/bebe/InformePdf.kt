package com.juangarciaoro.elpalomar.ui.bebe

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.juangarciaoro.elpalomar.R
import com.juangarciaoro.elpalomar.data.modelo.InformeBebe
import com.juangarciaoro.elpalomar.data.modelo.Normalizacion
import com.juangarciaoro.elpalomar.data.modelo.formatoDuracion
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera
import com.juangarciaoro.elpalomar.ui.theme.ColoresDia
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.max

/*
 * Informe del bebé en PDF (docs/PLAN-v2.2.md §18), dibujado a mano con PdfDocument de Android
 * (sin librerías). A4 en puntos (595 × 842). Siempre con los colores de día: se imprime y se manda.
 *   Página 1: cifras y gráficas (tomas al día, media entre tomas, horas de sueño).
 *   Después: la franja de cada día (sueño y tomas) y los alimentos nuevos y reacciones.
 */
object InformePdf {

    /** Crea el PDF en la caché (carpeta `informes`, que se vacía cada vez) y devuelve el fichero. */
    fun crear(context: Context, informe: InformeBebe, titulo: String, edad: String?): File {
        val doc = PdfDocument()
        try {
            Dibujo(context, doc, informe, titulo, edad).dibujar()
            val carpeta = File(context.cacheDir, "informes").apply { mkdirs() }
            carpeta.listFiles()?.forEach { it.delete() }
            val nombre = Normalizacion.slug(Normalizacion.clave(titulo)).ifBlank { "bebe" }
            val fichero = File(carpeta, "informe-$nombre-${informe.desde}-${informe.hasta}.pdf")
            fichero.outputStream().use { doc.writeTo(it) }
            return fichero
        } finally {
            doc.close()
        }
    }

    /** Abre el «Compartir» de Android con el PDF (WhatsApp, correo, Drive…). */
    fun compartir(context: Context, fichero: File, titulo: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fotos", fichero)
        val intent = Intent(Intent.ACTION_SEND)
            .setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Informe de $titulo")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(fichero.name, uri)
        context.startActivity(Intent.createChooser(intent, "Compartir el informe").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** «Del 9 al 22 de diciembre de 2026», «Del 25 de noviembre al 22 de diciembre de 2026»… */
    fun periodo(desde: LocalDate, hasta: LocalDate): String {
        val completo = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", DatosCabecera.ES)
        val inicio = when {
            desde.year != hasta.year -> desde.format(completo)
            desde.month != hasta.month -> desde.format(DateTimeFormatter.ofPattern("d 'de' MMMM", DatosCabecera.ES))
            else -> desde.dayOfMonth.toString()
        }
        return "Del $inicio al ${hasta.format(completo)}"
    }
}

private const val ANCHO = 595
private const val ALTO = 842
private const val MARGEN = 40f
private const val DERECHA = ANCHO - MARGEN
/** Por debajo de aquí va el pie de página. */
private const val LIMITE = ALTO - MARGEN - 16f

private fun Color.argb() = toArgb()

private class Dibujo(
    private val context: Context,
    private val doc: PdfDocument,
    private val inf: InformeBebe,
    private val titulo: String,
    private val edad: String?,
) {
    private fun fuente(id: Int, defecto: Typeface) = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: defecto
    private val barlow = fuente(R.font.barlow_condensed_bold, Typeface.DEFAULT_BOLD)
    private val barlowExtra = fuente(R.font.barlow_condensed_extrabold, Typeface.DEFAULT_BOLD)
    private val archivo = fuente(R.font.archivo_regular, Typeface.DEFAULT)
    private val archivoMedio = fuente(R.font.archivo_medium, Typeface.DEFAULT)

    private var pagina: PdfDocument.Page? = null
    private var numero = 0
    private var y = 0f
    private val lienzo: Canvas get() = pagina!!.canvas

    private val n = inf.dias.size

    fun dibujar() {
        nuevaPagina(conCabecera = true)
        cifras()
        graficaTomas()
        graficaIntervalos()
        graficaSueno()
        nuevaPagina()
        franjas()
        alimentos()
        cerrarPagina()
    }

    // ─── páginas ───

    private fun nuevaPagina(conCabecera: Boolean = false) {
        cerrarPagina()
        numero++
        pagina = doc.startPage(PdfDocument.PageInfo.Builder(ANCHO, ALTO, numero).create())
        y = MARGEN
        if (conCabecera) cabecera()
    }

    private fun cerrarPagina() {
        val p = pagina ?: return
        val creado = LocalDate.now().format(DateTimeFormatter.ofPattern("d/M/yyyy"))
        texto("El Palomar · Informe de $titulo · creado el $creado", MARGEN, ALTO - MARGEN + 6, archivo, 8f, ColoresDia.Apagado)
        texto("$numero", DERECHA, ALTO - MARGEN + 6, archivo, 8f, ColoresDia.Apagado, Paint.Align.RIGHT)
        doc.finishPage(p)
        pagina = null
    }

    /** Si no caben `alto` puntos más en la página, empieza otra. */
    private fun sitio(alto: Float) {
        if (y + alto > LIMITE) nuevaPagina()
    }

    // ─── piezas ───

    private fun pintura(color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.argb() }

    private fun texto(t: String, x: Float, base: Float, fuente: Typeface, tam: Float, color: Color, alin: Paint.Align = Paint.Align.LEFT) {
        val p = pintura(color).apply { typeface = fuente; textSize = tam; textAlign = alin }
        lienzo.drawText(t, x, base, p)
    }

    private fun ancho(t: String, fuente: Typeface, tam: Float) = Paint().apply { typeface = fuente; textSize = tam }.measureText(t)

    private fun rect(l: Float, t: Float, r: Float, b: Float, color: Color) = lienzo.drawRect(l, t, r, b, pintura(color))

    private fun linea(x0: Float, y0: Float, x1: Float, y1: Float, color: Color, grosor: Float = 0.6f) =
        lienzo.drawLine(x0, y0, x1, y1, pintura(color).apply { strokeWidth = grosor })

    /** Banda cobalto con el título y la franja de azulejo, como la Cabecera de la app. */
    private fun cabecera() {
        rect(0f, 0f, ANCHO.toFloat(), 104f, ColoresDia.Cobalto)
        texto("INFORME DE ${titulo.uppercase()}", MARGEN, 60f, barlowExtra, 32f, ColoresDia.Cal)
        val sub = InformePdf.periodo(inf.desde, inf.hasta) + (edad?.let { " · $it" } ?: "")
        texto(sub, MARGEN, 84f, archivo, 11f, ColoresDia.CobaltoClaro)
        // Franja de azulejo: dos filas de cuadritos alternos.
        val lado = 5f
        var x = 0f
        var i = 0
        while (x < ANCHO) {
            rect(x, 104f + (if (i % 2 == 0) 0f else lado), x + lado, 104f + (if (i % 2 == 0) lado else 2 * lado), ColoresDia.Cobalto)
            x += lado
            i++
        }
        y = 140f
    }

    private fun titulo(t: String, alto: Float) {
        sitio(alto + 30f)
        rect(MARGEN, y - 9f, MARGEN + 9f, y, ColoresDia.Cobalto)
        texto(t.uppercase(), MARGEN + 16f, y, barlow, 13f, ColoresDia.Cobalto)
        y += 14f
    }

    private fun leyenda(elementos: List<Pair<Color, String>>) {
        var x = MARGEN + 16f
        elementos.forEach { (color, t) ->
            rect(x, y - 7f, x + 8f, y + 1f, color)
            texto(t, x + 12f, y, archivo, 8.5f, ColoresDia.Secundario)
            x += 12f + ancho(t, archivo, 8.5f) + 16f
        }
        y += 8f
    }

    private fun decimal(v: Double) = String.format(DatosCabecera.ES, "%.1f", v)

    private fun cifras() {
        val lista = buildList {
            add((inf.tomasAlDia?.let(::decimal) ?: "—") to "Tomas al día")
            add((inf.mediaEntreTomas?.let(::formatoDuracion) ?: "—") to "Entre tomas")
            inf.mlAlDia?.let { add("$it ml" to "Al día") }
            add((inf.suenoAlDia?.let(::formatoDuracion) ?: "—") to "Sueño al día")
            add((inf.nocheMedia?.let(::formatoDuracion) ?: "—") to "La noche")
            add((inf.despertaresPorNoche?.let(::decimal) ?: "—") to "Despertares")
            add((inf.siestasAlDia?.let(::decimal) ?: "—") to "Siestas al día")
        }
        val col = (DERECHA - MARGEN) / lista.size
        lista.forEachIndexed { i, (valor, etiqueta) ->
            val x = MARGEN + i * col
            texto(valor, x, y + 18f, barlow, 21f, ColoresDia.Tinta)
            texto(etiqueta.uppercase(), x, y + 32f, barlow, 8.5f, ColoresDia.Secundario)
        }
        y += 44f
        linea(MARGEN, y, DERECHA, y, ColoresDia.Linea)
        y += 30f
    }

    // ─── gráficas ───

    private val ejeIzq = MARGEN + 30f
    private val hueco get() = (DERECHA - ejeIzq) / n
    private fun centro(i: Int) = ejeIzq + hueco * (i + 0.5f)
    /** Media anchura de una barra: dos tercios del hueco del día, sin pasar de 28 puntos de ancho. */
    private val media get() = minOf(hueco * 0.32f, 14f)

    private fun letra(d: LocalDate) = when (d.dayOfWeek) {
        DayOfWeek.MONDAY -> "L"; DayOfWeek.TUESDAY -> "M"; DayOfWeek.WEDNESDAY -> "X"; DayOfWeek.THURSDAY -> "J"
        DayOfWeek.FRIDAY -> "V"; DayOfWeek.SATURDAY -> "S"; DayOfWeek.SUNDAY -> "D"
    }

    /** Rejilla horizontal con sus valores a la izquierda y los días debajo. `abajo` es la base de la gráfica. */
    private fun ejes(abajo: Float, alto: Float, maximo: Float, marcas: List<Pair<Float, String>>) {
        marcas.forEach { (v, t) ->
            val yy = abajo - alto * v / maximo
            linea(ejeIzq, yy, DERECHA, yy, ColoresDia.Linea)
            texto(t, ejeIzq - 6f, yy + 3f, archivo, 7.5f, ColoresDia.Secundario, Paint.Align.RIGHT)
        }
        linea(ejeIzq, abajo, DERECHA, abajo, ColoresDia.Apagado, 0.8f)
        // Hasta 16 días se rotulan todos; hasta un mes, uno sí y otro no; con más, solo los lunes.
        inf.dias.forEachIndexed { i, d ->
            val rotular = when {
                n <= 16 -> true
                n <= 31 -> i % 2 == 0
                else -> d.fecha.dayOfWeek == DayOfWeek.MONDAY
            }
            if (!rotular) return@forEachIndexed
            texto(letra(d.fecha), centro(i), abajo + 11f, barlow, 7.5f, ColoresDia.Secundario, Paint.Align.CENTER)
            texto(d.fecha.dayOfMonth.toString(), centro(i), abajo + 21f, archivo, 8f, ColoresDia.Tinta, Paint.Align.CENTER)
        }
    }

    /** Escalón «redondo» para el eje: 1, 2, 4, 5, 10… según el máximo. */
    private fun paso(maximo: Float, marcas: Int = 4): Float {
        val bruto = maximo / marcas
        return listOf(1f, 2f, 4f, 5f, 10f, 20f, 50f).firstOrNull { it >= bruto } ?: bruto
    }

    private val ETIQUETAS_VALOR get() = n <= 31

    private fun graficaTomas() {
        val alto = 100f
        titulo("Tomas al día", alto)
        val max = inf.dias.maxOfOrNull { it.tomas } ?: 0
        val p = paso(max(max, 4).toFloat())
        val tope = ceil(max(max, 4) / p) * p
        y += 10f
        val abajo = y + alto
        ejes(abajo, alto, tope, generateSequence(0f) { it + p }.takeWhile { it <= tope }.map { it to it.toInt().toString() }.toList())
        inf.dias.forEachIndexed { i, d ->
            if (d.tomas == 0) return@forEachIndexed
            val h = alto * d.tomas / tope
            rect(centro(i) - media, abajo - h, centro(i) + media, abajo, ColoresDia.Albero)
            if (ETIQUETAS_VALOR) texto(d.tomas.toString(), centro(i), abajo - h - 3f, barlow, if (n > 21) 7f else 8.5f, ColoresDia.Tinta, Paint.Align.CENTER)
        }
        y = abajo + 44f
    }

    private fun graficaIntervalos() {
        val alto = 80f
        titulo("Media entre tomas", alto)
        val max = (inf.dias.mapNotNull { it.mediaEntreTomas }.maxOrNull() ?: 0L) / 60f
        val p = paso(max(max, 3f), 3)
        val tope = ceil(max(max, 3f) / p) * p
        y += 10f
        val abajo = y + alto
        ejes(abajo, alto, tope, generateSequence(0f) { it + p }.takeWhile { it <= tope }.map { it to "${it.toInt()} h" }.toList())
        val trazo = pintura(ColoresDia.Cobalto).apply { strokeWidth = 1.4f; style = Paint.Style.STROKE }
        var anterior: Pair<Float, Float>? = null
        inf.dias.forEachIndexed { i, d ->
            val m = d.mediaEntreTomas
            if (m == null) {
                anterior = null
                return@forEachIndexed
            }
            val punto = centro(i) to abajo - alto * (m / 60f) / tope
            anterior?.let { (ax, ay) -> lienzo.drawLine(ax, ay, punto.first, punto.second, trazo) }
            lienzo.drawCircle(punto.first, punto.second, 2.6f, pintura(ColoresDia.Cobalto))
            if (n <= 16) texto(formatoCorto(m), punto.first, punto.second - 5f, barlow, 7.5f, ColoresDia.Tinta, Paint.Align.CENTER)
            anterior = punto
        }
        y = abajo + 44f
    }

    /** «2h50», para que quepa encima de un punto. */
    private fun formatoCorto(min: Long) = "${min / 60}h${(min % 60).toString().padStart(2, '0')}"

    private fun graficaSueno() {
        val alto = 120f
        titulo("Horas de sueño", alto + 14f)
        leyenda(listOf(ColoresDia.Cobalto to "Noche (22:00 a 9:00)", ColoresDia.CobaltoClaro to "Siestas"))
        val maxH = (inf.dias.maxOfOrNull { it.sueno } ?: 0L) / 60f
        val p = paso(max(maxH, 12f))
        val tope = ceil(max(maxH, 12f) / p) * p
        y += 10f
        val abajo = y + alto
        ejes(abajo, alto, tope, generateSequence(0f) { it + p }.takeWhile { it <= tope }.map { it to "${it.toInt()} h" }.toList())
        inf.dias.forEachIndexed { i, d ->
            if (d.sueno == 0L) return@forEachIndexed
            val l = centro(i) - media
            val r = centro(i) + media
            val hNoche = alto * (d.noche / 60f) / tope
            val hSiesta = alto * (d.siestas / 60f) / tope
            rect(l, abajo - hNoche, r, abajo, ColoresDia.Cobalto)
            rect(l, abajo - hNoche - hSiesta, r, abajo - hNoche, ColoresDia.CobaltoClaro)
            if (ETIQUETAS_VALOR) texto(formatoCorto(d.sueno), centro(i), abajo - hNoche - hSiesta - 3f, barlow, if (n > 21) 6.5f else 7.5f, ColoresDia.Tinta, Paint.Align.CENTER)
        }
        y = abajo + 44f
    }

    // ─── franja de cada día ───

    // Hueco a la izquierda para la fecha y los despertares de esa noche.
    private val franjaIzq = MARGEN + 86f

    private fun escalaHoras() {
        listOf(0, 6, 12, 18, 24).forEach { h ->
            val x = franjaIzq + (DERECHA - franjaIzq) * h / 24f
            val alin = when (h) { 0 -> Paint.Align.LEFT; 24 -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
            texto(if (h == 0) "0 H" else h.toString(), x, y, barlow, 8f, ColoresDia.Secundario, alin)
        }
        y += 8f
    }

    private fun franjas() {
        titulo("Cada día", 60f)
        // Explica «desp.» a la derecha de la leyenda (misma línea).
        texto("«Desp.»: veces que se despertó la noche que acaba ese día", DERECHA, y, archivo, 8.5f, ColoresDia.Secundario, Paint.Align.RIGHT)
        leyenda(listOf(ColoresDia.Cobalto to "Dormido", ColoresDia.Albero to "Toma"))
        y += 8f
        escalaHoras()
        val dia = DateTimeFormatter.ofPattern("EEE d MMM", DatosCabecera.ES)
        val ancho = DERECHA - franjaIzq
        fun x(min: Int) = franjaIzq + ancho * min / (24f * 60)
        // Del día más reciente al más antiguo, como en la app.
        inf.dias.reversed().forEach { d ->
            if (y + 18f > LIMITE) {
                nuevaPagina()
                escalaHoras()
            }
            val arriba = y
            val abajo = y + 12f
            texto(d.fecha.format(dia).replace(".", ""), MARGEN, abajo - 2f, archivo, 8.5f, ColoresDia.Tinta)
            d.despertares?.let { texto("$it desp.", franjaIzq - 6f, abajo - 2f, barlow, 8.5f, ColoresDia.Secundario, Paint.Align.RIGHT) }
            rect(franjaIzq, arriba, DERECHA, abajo, ColoresDia.Linea)
            d.dormido.forEach { r -> rect(x(r.first), arriba, x(r.last), abajo, ColoresDia.Cobalto) }
            listOf(6, 12, 18).forEach { h -> linea(x(h * 60), arriba, x(h * 60), abajo, ColoresDia.Cal, 0.5f) }
            d.horasTomas.forEach { m -> rect(x(m) - 0.9f, arriba - 2f, x(m) + 0.9f, abajo + 2f, ColoresDia.Albero) }
            y = abajo + 7f
        }
        y += 24f
    }

    // ─── alimentos ───

    private fun alimentos() {
        val fecha = DateTimeFormatter.ofPattern("d MMM", DatosCabecera.ES)
        titulo("Alimentos nuevos", 40f)
        y += 6f
        if (inf.nuevos.isEmpty()) {
            texto("No probó ningún alimento nuevo en estas fechas.", MARGEN, y + 8f, archivo, 9.5f, ColoresDia.Secundario)
            y += 20f
        }
        inf.nuevos.forEach { (a, p) ->
            fila(p.fecha.format(fecha).replace(".", ""), a.nombre, if (a.alergeno) "ALÉRGENO" else null, p.cara.texto + if (p.reaccion) " · le sentó mal" else "")
        }
        y += 22f
        titulo("Reacciones", 40f)
        y += 6f
        if (inf.reacciones.isEmpty()) {
            texto("No se apuntó ninguna reacción.", MARGEN, y + 8f, archivo, 9.5f, ColoresDia.Secundario)
            y += 20f
        }
        inf.reacciones.forEach { (a, p) ->
            fila(p.fecha.format(fecha).replace(".", ""), a.nombre, if (a.alergeno) "ALÉRGENO" else null, p.nota ?: "Le sentó mal")
        }
    }

    private fun fila(fecha: String, nombre: String, marca: String?, derecha: String) {
        sitio(22f)
        val base = y + 12f
        texto(fecha, MARGEN, base, archivo, 9f, ColoresDia.Secundario)
        texto(nombre, MARGEN + 52f, base, archivoMedio, 10.5f, ColoresDia.Tinta)
        marca?.let { texto(it, MARGEN + 52f + ancho(nombre, archivoMedio, 10.5f) + 8f, base, barlow, 8f, ColoresDia.Almagra) }
        val maxDerecha = 34
        texto(if (derecha.length > maxDerecha) derecha.take(maxDerecha - 1) + "…" else derecha, DERECHA, base, archivo, 9f, ColoresDia.Secundario, Paint.Align.RIGHT)
        y += 20f
        linea(MARGEN, y, DERECHA, y, ColoresDia.Linea)
    }
}
