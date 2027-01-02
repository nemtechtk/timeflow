package com.timeflow.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.timeflow.app.R
import com.timeflow.app.data.Tik
import com.timeflow.app.data.TikHat
import com.timeflow.app.data.TikMood
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

private val sprites = HashMap<Int, Bitmap>()

/** Спрайт и точка на кнопке часов (в долях размера), куда надевается шапка. */
private fun spriteOf(mood: TikMood, calm: Boolean): Triple<Int, Float, Float> = when {
    calm && mood == TikMood.OK -> Triple(R.drawable.tik_sad, 0.457f, 0.15f)
    mood == TikMood.SLEEP -> Triple(R.drawable.tik_sleep, 0.46f, 0.10f)
    mood == TikMood.HAPPY -> Triple(R.drawable.tik_stars, 0.373f, 0.135f)
    mood == TikMood.OK -> Triple(R.drawable.tik_cheer, 0.47f, 0.09f)
    mood == TikMood.WORRIED -> Triple(R.drawable.tik_surprised, 0.443f, 0.10f)
    else -> Triple(R.drawable.tik_angry, 0.483f, 0.11f)
}

/** Рисует Тика с шапкой в квадрате size×size — общий код приложения и виджета. */
@Synchronized
fun drawTik(ctx: Context, c: Canvas, size: Float, mood: TikMood, hat: TikHat) {
    val (res, kx, ky) = spriteOf(mood, Tik.isCalm(ctx))
    val bmp = sprites.getOrPut(res) { BitmapFactory.decodeResource(ctx.resources, res, BitmapFactory.Options().apply { inScaled = false }) }
    c.drawBitmap(bmp, null, RectF(0f, 0f, size, size), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    if (hat == TikHat.NONE) return
    c.save()
    c.scale(size / 100f, size / 100f)
    c.translate(kx * 100f, ky * 100f)
    c.scale(0.7f, 0.7f)
    c.translate(-50f, -22f)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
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
    TfCard(Modifier.fillMaxWidth(), container = if (angry) cs.errorContainer else null, onClick = { shop = !shop }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Canvas(
                // анимация только двигает слой: картинка не перерисовывается каждый кадр
                Modifier.size(128.dp).graphicsLayer {
                    val w = phase.value * 2f * PI.toFloat()
                    transformOrigin = TransformOrigin(0.5f, 0.95f)
                    if (mood == TikMood.FURIOUS) { translationX = sin(w * 14) * 3.dp.toPx() }
                    else { scaleY = 1f + 0.025f * sin(w * 2); rotationZ = 2.5f * sin(w) }
                }
            ) {
                drawIntoCanvas { drawTik(ctx, it.nativeCanvas, size.minDimension, mood, hat) }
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
