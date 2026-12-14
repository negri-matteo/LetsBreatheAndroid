package io.github.negrimatteo.letsbreathe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/** Icone usate fuori dalle schermate (avvisi temporanei, barra delle schede). */
object AppIcons {
    val check = Icons.Filled.CheckCircle
    val soundOn = Icons.AutoMirrored.Filled.VolumeUp
    val soundOff = Icons.AutoMirrored.Filled.VolumeOff
    val duplicate = Icons.Filled.ContentCopy
    val add = Icons.Filled.Add
    val breathe = Icons.Filled.Air
    val apnea = Icons.Filled.Timer
    val history = Icons.AutoMirrored.Filled.ShowChart
    val info = Icons.Outlined.Info
}

// Grafici semplici disegnati a mano: niente librerie esterne.

private val axisStyle = TextStyle(color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp)

private fun niceRange(values: List<Double>, includeZero: Boolean): Pair<Double, Double> {
    var lo = values.minOrNull() ?: 0.0
    var hi = values.maxOrNull() ?: 1.0
    if (includeZero) lo = minOf(lo, 0.0)
    if (hi - lo < 1e-6) { hi += 1; if (!includeZero) lo -= 1 }
    val pad = (hi - lo) * 0.08
    if (!includeZero) lo -= pad
    hi += pad
    return floor(lo) to ceil(hi)
}

private fun DrawScope.grid(tm: TextMeasurer, lo: Double, hi: Double, left: Float, bottom: Float, yLabel: (Double) -> String) {
    for (i in 0..3) {
        val v = lo + (hi - lo) * i / 3
        val y = bottom - (bottom * i / 3f)
        drawLine(Color.White.copy(alpha = 0.08f), Offset(left, y), Offset(size.width, y), 1f)
        val layout = tm.measure(yLabel(v), axisStyle)
        drawText(layout, topLeft = Offset(0f, (y - layout.size.height / 2f).coerceIn(0f, size.height - layout.size.height)))
    }
}

/**
 * Linea con punti. x e y sono valori numerici; le etichette dell'asse X sono il primo e l'ultimo valore.
 * `bands`: fasce verticali evidenziate (inizio, fine) sull'asse X.
 */
@Composable
fun LineChart(
    points: List<Pair<Double, Double>>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    includeZero: Boolean = true,
    showPoints: Boolean = true,
    xLabel: (Double) -> String = { "" },
    yLabel: (Double) -> String = { Math.round(it).toString() },
) {
    val tm = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (points.isEmpty()) return@Canvas
        val (lo, hi) = niceRange(points.map { it.second }, includeZero)
        val left = 36.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        grid(tm, lo, hi, left, bottom, yLabel)
        val xs = points.map { it.first }
        val xMin = xs.min()
        val xMax = xs.max()
        val span = if (xMax - xMin < 1e-9) 1.0 else xMax - xMin
        val inset = 6.dp.toPx()
        fun px(x: Double) = (left + inset + (x - xMin) / span * (size.width - left - 2 * inset)).toFloat()
        fun py(y: Double) = (bottom - (y - lo) / (hi - lo) * bottom).toFloat()
        val path = Path()
        points.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(px(x), py(y)) else path.lineTo(px(x), py(y)) }
        drawPath(path, color, style = Stroke(2.5.dp.toPx()))
        if (showPoints) points.forEach { (x, y) -> drawCircle(color, 3.5.dp.toPx(), Offset(px(x), py(y))) }
        // etichette dell'asse X: inizio e fine
        val first = tm.measure(xLabel(xMin), axisStyle)
        drawText(first, topLeft = Offset(left, size.height - first.size.height))
        if (xMax > xMin) {
            val last = tm.measure(xLabel(xMax), axisStyle)
            drawText(last, topLeft = Offset(size.width - last.size.width, size.height - last.size.height))
        }
    }
}

/** Barre verticali con un'etichetta sotto ciascuna (se c'è spazio). */
@Composable
fun BarChart(
    values: List<Double>,
    labels: List<String>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    gradient: Brush? = null,
    yLabel: (Double) -> String = { Math.round(it).toString() },
) {
    val tm = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (values.isEmpty()) return@Canvas
        val (lo, hi) = niceRange(values, includeZero = true)
        val left = 36.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        grid(tm, lo, hi, left, bottom, yLabel)
        val slot = (size.width - left) / values.size
        val barWidth = max(2f, minOf(slot * 0.6f, 36.dp.toPx()))
        val labelEvery = max(1, ceil(values.size / max(1f, (size.width - left) / 44.dp.toPx())).toInt())
        values.forEachIndexed { i, v ->
            val x = left + slot * i + (slot - barWidth) / 2
            val top = (bottom - (v - lo) / (hi - lo) * bottom).toFloat()
            val radius = CornerRadius(5.dp.toPx())
            if (gradient != null) drawRoundRect(gradient, Offset(x, top), Size(barWidth, bottom - top), radius)
            else drawRoundRect(colors.getOrElse(i) { colors.firstOrNull() ?: Color.White }, Offset(x, top), Size(barWidth, bottom - top), radius)
            if (i % labelEvery == 0) {
                val layout = tm.measure(labels.getOrElse(i) { "" }, axisStyle)
                drawText(layout, topLeft = Offset(x + barWidth / 2 - layout.size.width / 2f, size.height - layout.size.height))
            }
        }
    }
}
