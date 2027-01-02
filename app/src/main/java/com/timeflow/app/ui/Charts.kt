package com.timeflow.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.sp

enum class ChartType { BARS, LINE }

/**
 * Интерактивный график: столбцы или сглаженная линия с градиентной заливкой.
 * Тап по столбцу показывает детали, анимация появления, пунктир цели.
 */
@Composable
fun TimeChart(
    values: List<Long>,
    labels: List<String>,
    details: List<String>,
    modifier: Modifier = Modifier,
    type: ChartType = ChartType.BARS,
    height: Dp = 190.dp,
    goalMs: Long? = null,
    highlight: Int = -1,
    labelEvery: Int = 1,
) {
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    val tm = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = cs.onSurfaceVariant, fontSize = 10.sp)
    val layouts = remember(labels, labelStyle) { labels.map { tm.measure(it, labelStyle) } }
    val n = values.size
    var sel by remember(values) { mutableIntStateOf(-1) }
    val prog = remember { Animatable(0f) }
    LaunchedEffect(values, st.animations) {
        if (st.animations) { prog.snapTo(0f); prog.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        else prog.snapTo(1f)
    }
    val primary = cs.primary
    val track = cs.onSurface.copy(alpha = 0.07f)
    val soft = cs.primary.copy(alpha = 0.42f)
    val goalColor = cs.tertiary
    val maxV = maxOf(values.maxOrNull() ?: 0L, goalMs ?: 0L, 60_000L) * 1.12f

    Column(modifier) {
        val info = if (sel in 0 until n) "${details.getOrElse(sel) { "" }} · ${fmtDur(values[sel])}"
        else "Нажмите на столбец, чтобы увидеть детали"
        Text(info, style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant,
            modifier = Modifier.animateContentSize())
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier.fillMaxWidth().height(height).pointerInput(n) {
                detectTapGestures { o ->
                    if (n > 0) {
                        val i = (o.x / (size.width.toFloat() / n)).toInt().coerceIn(0, n - 1)
                        sel = if (sel == i) -1 else i
                    }
                }
            }
        ) {
            if (n == 0) return@Canvas
            val labelH = 22.dp.toPx()
            val ch = size.height - labelH
            val slot = size.width / n

            goalMs?.let { g ->
                val y = ch - (g / maxV) * ch
                drawLine(goalColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)))
            }

            if (type == ChartType.BARS) {
                val bw = slot * 0.62f
                for (i in 0 until n) {
                    val p = (prog.value * 1.6f - i * 0.6f / n).coerceIn(0f, 1f)
                    val x = i * slot + (slot - bw) / 2
                    val isSel = i == sel || (sel < 0 && i == highlight)
                    drawRoundRect(if (i == sel) primary.copy(alpha = 0.16f) else track, Offset(x, 0f), Size(bw, ch), CornerRadius(bw / 2))
                    val v = values[i]
                    if (v > 0) {
                        val bh = max((v / maxV) * ch * p, bw * 0.6f * p)
                        drawRoundRect(if (isSel) primary else soft, Offset(x, ch - bh), Size(bw, bh), CornerRadius(bw / 2))
                    }
                }
            } else {
                val pts = values.mapIndexed { i, v -> Offset((i + 0.5f) * slot, ch - (v / maxV) * ch * prog.value) }
                val line = Path()
                pts.forEachIndexed { i, o ->
                    if (i == 0) line.moveTo(o.x, o.y) else {
                        val pr = pts[i - 1]
                        val cx = (pr.x + o.x) / 2
                        line.cubicTo(cx, pr.y, cx, o.y, o.x, o.y)
                    }
                }
                val fill = Path().apply {
                    addPath(line)
                    lineTo(pts.last().x, ch); lineTo(pts.first().x, ch); close()
                }
                drawPath(fill, Brush.verticalGradient(listOf(primary.copy(alpha = 0.35f), Color.Transparent), startY = 0f, endY = ch))
                drawPath(line, primary, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val di = if (sel >= 0) sel else highlight
                if (di in 0 until n) {
                    drawLine(primary.copy(alpha = 0.3f), Offset(pts[di].x, 0f), Offset(pts[di].x, ch), 1.5.dp.toPx())
                    drawCircle(cs.surface, 7.dp.toPx(), pts[di])
                    drawCircle(primary, 5.dp.toPx(), pts[di])
                }
            }

            for (i in 0 until n) if (i % labelEvery == 0 && i < layouts.size) {
                val l = layouts[i]
                val x = ((i + 0.5f) * slot - l.size.width / 2f).coerceIn(0f, size.width - l.size.width)
                drawText(l, topLeft = Offset(x, ch + 6.dp.toPx()))
            }
        }
    }
}

/** Углы сегментов: даже самые маленькие получают место, чтобы их было видно. */
private fun donutSweeps(values: List<Float>, minDeg: Float): FloatArray {
    val out = FloatArray(values.size)
    val small = BooleanArray(values.size)
    while (true) {
        val free = 360f - small.count { it } * minDeg
        val rest = values.indices.filter { !small[it] }.sumOf { values[it].toDouble() }.toFloat().coerceAtLeast(0.0001f)
        var changed = false
        for (i in values.indices) {
            out[i] = if (small[i]) minDeg else values[i] / rest * free
            if (!small[i] && out[i] < minDeg) { small[i] = true; changed = true }
        }
        if (!changed) return out
    }
}

/**
 * Цвета долей: соседние всегда отличаются по яркости, даже в сером стиле,
 * где primary, secondary и tertiary одинаковые. Последний цвет — «Другие».
 */
fun donutColors(cs: ColorScheme): List<Color> {
    val bg = cs.surfaceContainer
    return listOf(
        cs.primary,
        lerp(cs.tertiary, bg, 0.46f),
        lerp(cs.secondary, bg, 0.16f),
        lerp(cs.tertiary, bg, 0.64f),
        lerp(cs.primary, bg, 0.32f),
        lerp(cs.onSurfaceVariant, bg, 0.76f),
    )
}

/** Кольцевая диаграмма распределения. */
@Composable
fun DonutChart(
    parts: List<Pair<Float, Color>>,
    modifier: Modifier = Modifier,
    chartSize: Dp = 170.dp,
    stroke: Dp = 26.dp,
    center: @Composable BoxScope.() -> Unit = {},
) {
    val st = LocalTf.current
    val prog = remember { Animatable(0f) }
    LaunchedEffect(parts, st.animations) {
        if (st.animations) { prog.snapTo(0f); prog.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) } else prog.snapTo(1f)
    }
    Box(modifier.size(chartSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(chartSize)) {
            val sw = stroke.toPx()
            val r = (size.minDimension - sw) / 2
            val mid = Offset(size.width / 2, size.height / 2)
            val corner = Offset(mid.x - r, mid.y - r)
            val box = Size(r * 2, r * 2)
            if (parts.size == 1) {
                drawArc(parts[0].second, -90f, 360f * prog.value, false, corner, box, style = Stroke(sw))
                return@Canvas
            }
            // Цельное кольцо: цвет сразу сменяется следующим, без зазоров и переходов
            val sweeps = donutSweeps(parts.map { it.first }, 8f)
            val half = sweeps[0] / 2 // шов градиента прячем в середину первой доли
            val stops = ArrayList<Pair<Float, Color>>()
            stops.add(0f to parts[0].second)
            var edge = half
            for (i in parts.indices) {
                val next = (i + 1) % parts.size
                val blend = 0.15f // чёткая граница (≈1 пиксель, без лесенки)
                stops.add((edge - blend) / 360f to parts[i].second)
                stops.add((edge + blend) / 360f to parts[next].second)
                if (next != 0) edge += sweeps[next]
            }
            stops.add(1f to parts[0].second)
            val brush = Brush.sweepGradient(*stops.toTypedArray(), center = mid)
            rotate(-90f + half, mid) {
                drawArc(
                    brush, -half, 360f * prog.value, false, corner, box,
                    style = Stroke(sw, cap = if (prog.value < 1f) StrokeCap.Round else StrokeCap.Butt),
                )
            }
        }
        center()
    }
}

/** Волнистое кольцо прогресса (цель дня). */
@Composable
fun WavyRing(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    track: Color = color.copy(alpha = 0.18f),
    strokeWidth: Dp = 11.dp,
    amp: Dp = 3.dp,
    waves: Int = 14,
) {
    val waveAmp = LocalTf.current.settings.waveAmp
    val phase = rememberLoop(5000)
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(1300, easing = FastOutSlowInEasing), label = "ring")
    Canvas(modifier.graphicsLayer()) {
        val sw = strokeWidth.toPx()
        val a = amp.toPx() * waveAmp
        val r0 = size.minDimension / 2 - sw / 2 - a
        val c = Offset(size.width / 2, size.height / 2)
        val ph = phase.value * 2f * PI.toFloat()
        fun arc(sweepDeg: Float): Path {
            val path = Path()
            var d = 0f
            var first = true
            while (d <= sweepDeg + 0.01f) {
                val ang = Math.toRadians((-90f + d).toDouble()).toFloat()
                val r = r0 + a * sin(waves * (d * PI.toFloat() / 180f) + ph)
                val x = c.x + r * kotlin.math.cos(ang)
                val y = c.y + r * sin(ang)
                if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
                d += 2f
            }
            return path
        }
        drawPath(arc(360f), track, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (p > 0.004f) drawPath(arc(360f * p), color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Волнистая линия прогресса. */
@Composable
fun WavyProgress(
    progress: Float,
    modifier: Modifier = Modifier.fillMaxWidth().height(14.dp),
    color: Color = MaterialTheme.colorScheme.primary,
    track: Color = color.copy(alpha = 0.18f),
    amp: Dp = 2.5.dp,
    wavelength: Dp = 20.dp,
    stroke: Dp = 4.dp,
    animated: Boolean = false,
) {
    val waveAmp = LocalTf.current.settings.waveAmp
    val phase: State<Float> = if (animated) rememberLoop(2400) else remember { mutableFloatStateOf(0f) }
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(900, easing = FastOutSlowInEasing), label = "wp")
    Canvas(if (animated) modifier.graphicsLayer() else modifier) {
        val sw = stroke.toPx()
        val a = amp.toPx() * waveAmp
        val wl = wavelength.toPx()
        val my = size.height / 2
        val ph = phase.value * 2f * PI.toFloat()
        val tau = 2f * PI.toFloat()
        fun wave(x0: Float, x1: Float): Path {
            val path = Path()
            var x = x0
            path.moveTo(x, my + a * sin(x / wl * tau + ph))
            while (x < x1) { x = min(x + 4f, x1); path.lineTo(x, my + a * sin(x / wl * tau + ph)) }
            return path
        }
        val x0 = sw / 2
        val x1 = size.width - sw / 2
        drawPath(wave(x0, x1), track, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (p > 0.001f) drawPath(wave(x0, x0 + (x1 - x0) * p), color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
