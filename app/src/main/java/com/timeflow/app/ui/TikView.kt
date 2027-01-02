package com.timeflow.app.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.timeflow.app.data.Tik
import com.timeflow.app.data.TikHat
import com.timeflow.app.data.TikMood
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Часики с глазами, руками и ногами. Один рисунок для приложения и виджета; [t] = 0..1 — фаза анимации. */
fun drawTik(c: Canvas, size: Float, mood: TikMood, hat: TikHat, body: Int, t: Float) {
    val red = mood == TikMood.ANGRY || mood == TikMood.FURIOUS
    val ink = 0xFF231F26.toInt()
    c.save()
    c.scale(size / 100f, size / 100f)
    val wave = sin(t * 2 * PI).toFloat()
    val shake = if (mood == TikMood.FURIOUS) sin(t * 24 * PI).toFloat() * 1.8f else 0f
    c.translate(shake, if (red) 0f else wave * 2f)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = 4.5f; color = body
    }
    // ноги
    c.drawLine(39f, 76f, 35f, 90f, line); c.drawLine(61f, 76f, 65f, 90f, line)
    c.drawLine(35f, 90f, 28f, 91f, line); c.drawLine(65f, 90f, 72f, 91f, line)
    // руки: радуется — вверх, злится — в боки и трясёт
    val armY = when {
        mood == TikMood.HAPPY -> 30f + wave * 7f
        red -> 66f + shake * 2
        mood == TikMood.SLEEP -> 68f
        else -> 58f + wave * 3f
    }
    c.drawLine(23f, 52f, 8f, armY, line); c.drawLine(77f, 52f, 92f, armY, line)
    // корпус и кнопка сверху
    c.drawLine(50f, 20f, 50f, 14f, line)
    fill.color = body; c.drawCircle(50f, 50f, 30f, fill)
    fill.color = when (mood) { TikMood.FURIOUS -> 0xFFFF8A80.toInt(); TikMood.ANGRY -> 0xFFFFC1BA.toInt(); else -> 0xFFFFFBF5.toInt() }
    c.drawCircle(50f, 50f, 25f, fill)
    val tick = Paint(line).apply { strokeWidth = 1.5f }
    for (i in 0 until 12) {
        val a = i * PI / 6
        c.drawLine(50f + 21f * cos(a).toFloat(), 50f + 21f * sin(a).toFloat(), 50f + 23.5f * cos(a).toFloat(), 50f + 23.5f * sin(a).toFloat(), tick)
    }
    // глаза
    val dark = Paint(line).apply { color = ink; strokeWidth = 2.6f }
    val blink = mood == TikMood.SLEEP || (t > 0.93f && !red)
    for (x in floatArrayOf(41f, 59f)) {
        if (blink) c.drawLine(x - 4f, 45f, x + 4f, 45f, dark)
        else {
            fill.color = ink; c.drawCircle(x, 45f, if (mood == TikMood.FURIOUS) 3f else 4f, fill)
            fill.color = -1; c.drawCircle(x + 1.4f, 43.6f, 1.3f, fill)
        }
    }
    // брови
    if (red) { c.drawLine(34f, 35f, 46f, 40f, dark); c.drawLine(66f, 35f, 54f, 40f, dark) }
    if (mood == TikMood.WORRIED) { c.drawLine(35f, 39f, 45f, 36f, dark); c.drawLine(65f, 39f, 55f, 36f, dark) }
    // рот
    val mouth = Path()
    when (mood) {
        TikMood.HAPPY -> { mouth.moveTo(40f, 56f); mouth.quadTo(50f, 69f, 60f, 56f) }
        TikMood.OK -> { mouth.moveTo(43f, 59f); mouth.quadTo(50f, 64f, 57f, 59f) }
        TikMood.WORRIED -> { mouth.moveTo(42f, 61f); mouth.quadTo(46f, 57f, 50f, 61f); mouth.quadTo(54f, 65f, 58f, 61f) }
        TikMood.ANGRY -> { mouth.moveTo(41f, 65f); mouth.quadTo(50f, 54f, 59f, 65f) }
        TikMood.FURIOUS -> mouth.addOval(RectF(42f, 56f, 58f, 68f), Path.Direction.CW)
        TikMood.SLEEP -> { mouth.moveTo(46f, 60f); mouth.lineTo(54f, 60f) }
    }
    if (mood == TikMood.FURIOUS) { fill.color = ink; c.drawPath(mouth, fill) } else c.drawPath(mouth, dark)
    // пар из ушей
    if (mood == TikMood.FURIOUS) {
        fill.color = 0xFFB0A8B4.toInt()
        for (k in 0..2) {
            val p = (t * 6 + k / 3f) % 1f
            fill.alpha = ((1f - p) * 220).toInt()
            c.drawCircle(20f - p * 12f, 28f - p * 18f, 3f + p * 5f, fill)
            c.drawCircle(80f + p * 12f, 28f - p * 18f, 3f + p * 5f, fill)
        }
        fill.alpha = 255
    }
    // шапки
    when (hat) {
        TikHat.NONE -> Unit
        TikHat.BOW -> {
            fill.color = 0xFFE91E63.toInt()
            val p = Path().apply { moveTo(66f, 22f); lineTo(55f, 15f); lineTo(55f, 29f); close(); moveTo(66f, 22f); lineTo(77f, 15f); lineTo(77f, 29f); close() }
            c.drawPath(p, fill); c.drawCircle(66f, 22f, 3.5f, fill)
        }
        TikHat.CAP -> {
            fill.color = 0xFF3F6EDB.toInt()
            c.drawArc(RectF(31f, 12f, 69f, 44f), 180f, 180f, true, fill)
            c.drawRoundRect(RectF(60f, 24f, 84f, 30f), 3f, 3f, fill)
        }
        TikHat.CROWN -> {
            fill.color = 0xFFFFC107.toInt()
            val p = Path().apply { moveTo(33f, 27f); lineTo(31f, 8f); lineTo(42f, 17f); lineTo(50f, 4f); lineTo(58f, 17f); lineTo(69f, 8f); lineTo(67f, 27f); close() }
            c.drawPath(p, fill)
        }
    }
    c.restore()
}

@Composable
fun TikCard(totalMs: Long, goalMs: Long, tick: Int) {
    val ctx = LocalContext.current.applicationContext
    val cs = MaterialTheme.colorScheme
    var version by remember { mutableIntStateOf(0) }
    var shop by remember { mutableStateOf(false) }
    LaunchedEffect(tick) { withContext(Dispatchers.IO) { Tik.settle(ctx) }; version++ }
    // version перечитывает монеты и шапку после покупки
    val state = remember(version, totalMs, goalMs) { Triple(Tik.coins(ctx), Tik.mood(ctx, totalMs, goalMs), Tik.hat(ctx)) }
    val (coins, mood, hat) = state
    val angry = mood == TikMood.ANGRY || mood == TikMood.FURIOUS
    val phase = rememberLoop(3000)
    val body = (if (angry) cs.error else cs.primary).toArgb()
    TfCard(Modifier.fillMaxWidth(), container = if (angry) cs.errorContainer else null, onClick = { shop = !shop }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Canvas(Modifier.size(104.dp)) {
                drawIntoCanvas { drawTik(it.nativeCanvas, size.minDimension, mood, hat, body, phase.value) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Тик · $coins ${plural(coins, "монета", "монеты", "монет")}", style = MaterialTheme.typography.titleMedium)
                Text(mood.phrase, style = MaterialTheme.typography.bodyMedium)
                Text(if (shop) "Нажмите, чтобы свернуть" else "Нажмите: шапки и правила", style = MaterialTheme.typography.labelSmall)
            }
        }
        if (angry) {
            Spacer(Modifier.height(8.dp))
            TfButton("Задобрить на час · ${Tik.CALM_PRICE}", { if (Tik.placate(ctx)) version++ }, enabled = coins >= Tik.CALM_PRICE)
        }
        if (shop) {
            Spacer(Modifier.height(8.dp))
            TikHat.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { h ->
                        val owned = Tik.owns(ctx, h)
                        TfButton(if (owned) (if (h == hat) "✓ ${h.title}" else h.title) else "${h.title} · ${h.price}",
                            { Tik.chooseHat(ctx, h); version++ }, Modifier.weight(1f), tonal = true, enabled = owned || coins >= h.price)
                    }
                }
            }
            Text("Монеты начисляются за прошедший день: 1 за каждые 6 минут меньше вашего среднего за 2 недели, максимум 30. Цель на них не влияет.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}
