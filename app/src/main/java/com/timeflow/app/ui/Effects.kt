package com.timeflow.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.timeflow.app.data.BgEffect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Зацикленное время 0..1. При выключенных анимациях — константа 0. */
@Composable
fun rememberLoop(durationMs: Int): State<Float> {
    val st = LocalTf.current
    if (!st.animations) return remember { mutableFloatStateOf(0f) }
    val tr = rememberInfiniteTransition(label = "loop")
    return tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween((durationMs / st.speed).toInt().coerceAtLeast(400), easing = LinearEasing), RepeatMode.Restart
        ),
        label = "t",
    )
}

private class Star(val x: Float, val y: Float, val r: Float, val phase: Float, val speed: Int)
private class Fig(val x: Float, val y: Float, val r: Float, val n: Int, val rot: Float, val dir: Int, val filled: Boolean)
private class Bubble(val x: Float, val off: Float, val r: Float, val k: Int, val phase: Float)

private class Mote(val x: Float, val y: Float, val s: Float, val k: Int, val phase: Float)

private fun polyPath(cx: Float, cy: Float, r: Float, n: Int): Path {
    val p = Path()
    for (i in 0 until n) {
        val a = (2 * PI * i / n - PI / 2).toFloat()
        val x = cx + r * cos(a)
        val y = cy + r * sin(a)
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return p
}

@Composable
fun BackgroundEffect(effect: BgEffect, modifier: Modifier = Modifier) {
    if (effect == BgEffect.NONE) return
    val t = rememberLoop(40_000)
    val cs = MaterialTheme.colorScheme
    val c1 = cs.primary
    val c2 = cs.tertiary
    val c3 = cs.secondary
    val cols = listOf(c1, c2, c3)
    val stars = remember {
        val r = Random(7)
        List(90) { Star(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 1.8f, r.nextFloat() * 6.28f, 1 + r.nextInt(3)) }
    }
    val figs = remember {
        val r = Random(11)
        List(9) { Fig(r.nextFloat(), r.nextFloat(), 18f + r.nextFloat() * 46f, 3 + r.nextInt(4), r.nextFloat() * 360f, if (r.nextBoolean()) 1 else -1, r.nextBoolean()) }
    }
    val bubbles = remember {
        val r = Random(5)
        List(16) { Bubble(r.nextFloat(), r.nextFloat(), 8f + r.nextFloat() * 34f, 1 + r.nextInt(2), r.nextFloat() * 6.28f) }
    }
    val motes = remember {
        val r = Random(23)
        List(120) { Mote(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextInt(4), r.nextFloat() * 6.28f) }
    }
    // Свой слой: каждый кадр перерисовывается только фон, а не весь экран
    Canvas(modifier.graphicsLayer()) {
        val time = t.value
        val tau = (2 * PI).toFloat()
        val w = size.width
        val h = size.height
        when (effect) {
            BgEffect.GRADIENT -> {
                val a = time * tau
                drawRect(Brush.radialGradient(listOf(c1.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(w * (0.5f + 0.4f * cos(a)), h * (0.25f + 0.15f * sin(a))), radius = size.maxDimension * 0.7f))
                drawRect(Brush.radialGradient(listOf(c2.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(w * (0.5f - 0.4f * cos(a)), h * (0.75f - 0.15f * sin(a))), radius = size.maxDimension * 0.7f))
                drawRect(Brush.radialGradient(listOf(c3.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(w * (0.5f + 0.3f * sin(a)), h * 0.5f), radius = size.maxDimension * 0.5f))
            }
            BgEffect.WAVES -> {
                for (k in 0..2) {
                    val base = h * (0.74f + 0.07f * k)
                    val amp = 22.dp.toPx() * (1f - 0.2f * k)
                    val dir = if (k % 2 == 0) 1 else -1
                    fun wy(x: Float) = base + amp * sin(x / w * tau * (1.5f + k * 0.5f) + dir * time * tau * (k + 1))
                    val path = Path()
                    path.moveTo(0f, h)
                    path.lineTo(0f, wy(0f))
                    var x = 0f
                    while (x < w) { x = min(x + 10f, w); path.lineTo(x, wy(x)) }
                    path.lineTo(w, h)
                    path.close()
                    drawPath(path, cols[k].copy(alpha = 0.13f + 0.03f * k))
                }
            }
            BgEffect.STARS -> stars.forEach { s ->
                val tw = 0.5f + 0.5f * sin(time * tau * s.speed + s.phase)
                val cx = s.x * w
                val cy = s.y * h
                val r = s.r * density
                drawCircle(c1.copy(alpha = 0.15f + 0.55f * tw), r, Offset(cx, cy))
                if (s.r > 1.9f) {
                    val l = r * 3.2f * tw
                    drawLine(c1.copy(alpha = 0.45f * tw), Offset(cx - l, cy), Offset(cx + l, cy), strokeWidth = 1.2f)
                    drawLine(c1.copy(alpha = 0.45f * tw), Offset(cx, cy - l), Offset(cx, cy + l), strokeWidth = 1.2f)
                }
            }
            BgEffect.DOTS -> {
                val gap = 30.dp.toPx()
                val cx = (w / gap).toInt() + 1
                val cy = (h / gap).toInt() + 1
                for (i in 0..cx) for (j in 0..cy) {
                    val k = 0.5f + 0.5f * sin(time * tau + i * 0.35f + j * 0.25f)
                    drawCircle(c1.copy(alpha = 0.08f + 0.17f * k), 1.5.dp.toPx() + 2.5.dp.toPx() * k,
                        Offset(i * gap + gap / 2, j * gap + gap / 2))
                }
            }
            BgEffect.SHAPES -> figs.forEachIndexed { i, f ->
                val cx = f.x * w + 14.dp.toPx() * sin(time * tau + f.rot)
                val cy = f.y * h + 14.dp.toPx() * cos(time * tau + f.rot)
                val r = f.r * density
                val col = cols[i % 3]
                rotate(f.rot + f.dir * time * 360f, Offset(cx, cy)) {
                    val p = polyPath(cx, cy, r, f.n)
                    if (f.filled) drawPath(p, col.copy(alpha = 0.08f))
                    else drawPath(p, col.copy(alpha = 0.24f), style = Stroke(2.dp.toPx()))
                }
            }
            BgEffect.BUBBLES -> bubbles.forEach { b ->
                val prog = (time * b.k + b.off) % 1f
                val r = b.r * density
                val y = h + r - prog * (h + 2 * r)
                val x = b.x * w + 18.dp.toPx() * sin(prog * tau * 1.5f + b.phase)
                drawCircle(c2.copy(alpha = 0.10f), r, Offset(x, y))
                drawCircle(c2.copy(alpha = 0.28f), r, Offset(x, y), style = Stroke(1.5.dp.toPx()))
            }
            BgEffect.AURORA -> {
                // звёзды позади и три «занавеса» с вертикальными лучами
                motes.take(70).forEach { m ->
                    val tw = 0.5f + 0.5f * sin(time * tau * (3 + m.k) + m.phase)
                    drawCircle(c1.copy(alpha = 0.10f + 0.3f * tw), (0.6f + m.s).dp.toPx(), Offset(m.x * w, m.y * h * 0.7f))
                }
                val glow = listOf(lerp(Color(0xFF3DF5A6), c1, 0.25f), lerp(Color(0xFF35C8FF), c2, 0.3f), lerp(Color(0xFFB266FF), c3, 0.3f))
                for (k in 0..2) {
                    val base = h * (0.34f + 0.17f * k)
                    val tall = h * (0.30f - 0.03f * k)
                    fun low(x: Float) = base + h * 0.055f * sin(x / w * tau * (0.9f + 0.35f * k) + time * tau * (k + 1) + k * 2f) +
                        h * 0.022f * sin(x / w * tau * 2.7f - time * tau * (k + 2))
                    fun rise(x: Float) = tall * (0.75f + 0.25f * sin(x / w * tau * 1.8f + time * tau * (k + 2)))
                    val path = Path()
                    val n = 28
                    path.moveTo(0f, low(0f))
                    for (i in 1..n) { val x = w * i / n; path.lineTo(x, low(x)) }
                    for (i in n downTo 0) { val x = w * i / n; path.lineTo(x, low(x) - rise(x)) }
                    path.close()
                    drawPath(path, Brush.verticalGradient(
                        0f to Color.Transparent, 0.55f to glow[k].copy(alpha = 0.16f), 0.88f to glow[k].copy(alpha = 0.34f), 1f to Color.Transparent,
                        startY = base - tall * 1.15f, endY = base + h * 0.075f))
                    for (i in 0..22) {
                        val x = w * (i + 0.5f) / 23f
                        val a = 0.5f + 0.5f * sin(time * tau * (6 + (i + k) % 4) + i * 1.7f + k)
                        drawLine(glow[k].copy(alpha = 0.04f + 0.13f * a), Offset(x, low(x) - rise(x) * (0.45f + 0.45f * a)), Offset(x, low(x)),
                            strokeWidth = (3f + 5f * a).dp.toPx(), cap = StrokeCap.Round)
                    }
                }
            }
            BgEffect.SNOW -> motes.forEach { m ->
                val prog = (time * (3 + m.k) + m.y) % 1f
                val x = m.x * w + 20.dp.toPx() * sin(prog * tau * 2 + m.phase)
                drawCircle(c1.copy(alpha = 0.18f + 0.35f * m.s), (1.5f + 3f * m.s).dp.toPx(), Offset(x, prog * (h + 20f) - 10f))
            }
            BgEffect.RAIN -> motes.forEach { m ->
                val prog = (time * (28 + m.k * 5) + m.y) % 1f
                val len = (12f + 18f * m.s).dp.toPx()
                val y = prog * (h + len * 2) - len
                val x = m.x * w
                drawLine(c1.copy(alpha = 0.12f + 0.22f * m.s), Offset(x, y), Offset(x - len * 0.18f, y + len), strokeWidth = 1.5.dp.toPx())
            }
            BgEffect.FIREFLIES -> motes.take(34).forEach { m ->
                val a = time * tau * (1 + m.k) + m.phase
                val pos = Offset(m.x * w + 34.dp.toPx() * sin(a), m.y * h + 26.dp.toPx() * cos(a * 2))
                val glow = 0.5f + 0.5f * sin(time * tau * (8 + m.k * 3) + m.phase)
                drawCircle(c2.copy(alpha = 0.12f * glow), (10f + 8f * m.s).dp.toPx(), pos)
                drawCircle(c2.copy(alpha = 0.25f + 0.6f * glow), (1.5f + 2f * m.s).dp.toPx(), pos)
            }
            BgEffect.ORBITS -> {
                val center = Offset(w * 0.5f, h * 0.42f)
                for (i in 0 until 6) {
                    val r = (50f + i * 48f).dp.toPx()
                    drawCircle(c1.copy(alpha = 0.10f), r, center, style = Stroke(1.dp.toPx()))
                    val a = time * tau * (if (i % 2 == 0) 6 - i else i - 7) + i * 1.3f
                    for (t2 in 0..5) {
                        val at = a - t2 * 0.07f * (if (i % 2 == 0) 1f else -1f)
                        drawCircle(cols[i % 3].copy(alpha = 0.55f - t2 * 0.085f), (7f - t2).dp.toPx(),
                            Offset(center.x + r * cos(at), center.y + r * sin(at)))
                    }
                }
            }
            BgEffect.METEORS -> {
                motes.take(60).forEach { m ->
                    val tw = 0.5f + 0.5f * sin(time * tau * (4 + m.k) + m.phase)
                    drawCircle(c3.copy(alpha = 0.12f + 0.3f * tw), (0.8f + 1.2f * m.s).dp.toPx(), Offset(m.x * w, m.y * h))
                }
                motes.takeLast(9).forEach { m ->
                    val prog = (time * (7 + m.k) + m.s) % 1f
                    if (prog < 0.3f) {
                        val q = prog / 0.3f
                        val head = Offset(m.x * w * 1.4f - q * w * 0.5f, m.y * h * 0.6f + q * w * 0.5f)
                        val tail = Offset(head.x + 70.dp.toPx(), head.y - 70.dp.toPx())
                        val fade = sin(q * PI.toFloat())
                        drawLine(Brush.linearGradient(listOf(c1.copy(alpha = 0.7f * fade), Color.Transparent), head, tail),
                            head, tail, strokeWidth = 2.5.dp.toPx())
                        drawCircle(c1.copy(alpha = fade), 2.5.dp.toPx(), head)
                    }
                }
            }
            BgEffect.BOKEH -> motes.take(22).forEach { m ->
                val a = time * tau * (1 + m.k % 2) + m.phase
                val pos = Offset(m.x * w + 40.dp.toPx() * sin(a), m.y * h + 40.dp.toPx() * cos(a))
                val r = (18f + 52f * m.s).dp.toPx()
                drawCircle(cols[m.k % 3].copy(alpha = 0.07f + 0.04f * sin(a * 2)), r, pos)
                drawCircle(cols[m.k % 3].copy(alpha = 0.14f), r, pos, style = Stroke(1.5.dp.toPx()))
            }
            BgEffect.GRID -> {
                val horizon = h * 0.55f
                drawCircle(c2.copy(alpha = 0.22f), w * 0.22f, Offset(w / 2, horizon - w * 0.08f))
                for (i in 0 until 12) {
                    val q = (i + (time * 20) % 1f) / 12f
                    val y = horizon + (h - horizon) * q * q
                    drawLine(c1.copy(alpha = 0.08f + 0.3f * q), Offset(0f, y), Offset(w, y), 1.5.dp.toPx())
                }
                for (i in -8..8) drawLine(c1.copy(alpha = 0.18f), Offset(w / 2 + i * w * 0.04f, horizon), Offset(w / 2 + i * w * 0.28f, h), 1.5.dp.toPx())
            }
            BgEffect.CONFETTI -> motes.take(60).forEachIndexed { i, m ->
                val prog = (time * (4 + m.k) + m.y) % 1f
                val pos = Offset(m.x * w + 24.dp.toPx() * sin(prog * tau * 3 + m.phase), prog * (h + 40f) - 20f)
                val bw = (6f + 5f * m.s).dp.toPx()
                rotate(prog * 720f + i * 37f, pos) {
                    drawRect(cols[i % 3].copy(alpha = 0.4f), Offset(pos.x - bw / 2, pos.y - bw / 4), Size(bw, bw / 2))
                }
            }
            BgEffect.HEARTS -> motes.take(22).forEachIndexed { i, m ->
                val prog = (time * (2 + m.k % 3) + m.y) % 1f
                val r = (7f + 12f * m.s).dp.toPx()
                val x = m.x * w + 20.dp.toPx() * sin(prog * tau * 2 + m.phase)
                val y = h + r - prog * (h + r * 2)
                val p = Path().apply {
                    moveTo(x, y + r * 0.8f)
                    cubicTo(x - r * 1.6f, y - r * 0.2f, x - r * 0.7f, y - r * 1.3f, x, y - r * 0.4f)
                    cubicTo(x + r * 0.7f, y - r * 1.3f, x + r * 1.6f, y - r * 0.2f, x, y + r * 0.8f)
                }
                drawPath(p, cols[i % 3].copy(alpha = 0.22f))
            }
            BgEffect.LEAVES -> motes.take(24).forEachIndexed { i, m ->
                val prog = (time * (2 + m.k) + m.y) % 1f
                val pos = Offset(m.x * w + 60.dp.toPx() * sin(prog * tau * 2 + m.phase), prog * (h + 80f) - 40f)
                val r = (9f + 10f * m.s).dp.toPx()
                rotate(60f * sin(prog * tau * 4 + m.phase), pos) {
                    val p = Path().apply {
                        moveTo(pos.x - r, pos.y)
                        quadraticBezierTo(pos.x, pos.y - r, pos.x + r, pos.y)
                        quadraticBezierTo(pos.x, pos.y + r, pos.x - r, pos.y)
                    }
                    drawPath(p, cols[i % 3].copy(alpha = 0.3f))
                    drawLine(cols[i % 3].copy(alpha = 0.5f), Offset(pos.x - r, pos.y), Offset(pos.x + r, pos.y), 1.dp.toPx())
                }
            }
            BgEffect.RIPPLES -> motes.take(7).forEachIndexed { i, m ->
                val prog = (time * (7 + m.k) + i / 7f) % 1f
                val center = Offset(m.x * w, m.y * h)
                for (ring in 0..2) {
                    val q = prog - ring * 0.13f
                    if (q > 0f) drawCircle(cols[i % 3].copy(alpha = (1f - q) * 0.35f), q * 130.dp.toPx(), center, style = Stroke(2.dp.toPx()))
                }
            }
            BgEffect.NONE -> Unit
        }
    }
}
