package com.timeflow.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timeflow.app.data.PeriodKind
import com.timeflow.app.data.UsageRepo
import com.timeflow.app.data.ButtonShapeStyle
import com.timeflow.app.data.CardShapeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(access: Boolean, tick: Int, pad: PaddingValues, openApps: () -> Unit, openStats: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    val today by rememberPeriod(PeriodKind.DAY, 0, tick, access)
    val week by rememberPeriod(PeriodKind.WEEK, 0, tick, access)
    val prevWeek by rememberPeriod(PeriodKind.WEEK, 1, tick, access)
    val ySoFar by produceState(-1L, tick, access) {
        value = if (access) withContext(Dispatchers.Default) { UsageRepo.yesterdaySoFarMs(ctx) } else -1L
    }
    val goalMs = st.settings.dailyGoalMin * 60_000L
    val r = st.radius

    Page(pad) {
        val hour = LocalTime.now().hour
        val greet = when (hour) { in 5..11 -> "Доброе утро"; in 12..17 -> "Добрый день"; in 18..22 -> "Добрый вечер"; else -> "Доброй ночи" }
        Row(Modifier.fillMaxWidth().appear(0), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("$greet · ${LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM", RU))}",
                    style = MaterialTheme.typography.titleSmall, color = cs.onSurfaceVariant)
                Text("TimeFlow", style = MaterialTheme.typography.headlineLarge)
            }
            val spin = rememberInfiniteTransition(label = "spin")
            val deg = spin.animateFloat(0f, 360f, infiniteRepeatable(tween((24000 / st.speed).toInt(), easing = LinearEasing), RepeatMode.Restart), label = "d")
            Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer { rotationZ = if (st.animations) deg.value else 0f }
                        .clip(st.iconShape).background(cs.primaryContainer)
                )
                Icon(Icons.Rounded.Timer, null, Modifier.size(24.dp), tint = cs.onPrimaryContainer)
            }
        }

        if (!access) { NoAccessCard(); return@Page }
        val t = today
        if (t == null) { LoadingBox(); return@Page }

        // --- Hero
        TfCard(Modifier.fillMaxWidth().appear(1), onClick = openStats) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(158.dp), contentAlignment = Alignment.Center) {
                    val over = t.totalMs > goalMs
                    WavyRing(
                        progress = if (goalMs == 0L) 0f else t.totalMs.toFloat() / goalMs,
                        modifier = Modifier.fillMaxSize(),
                        color = if (over) cs.error else cs.primary,
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BigDuration(t.totalMs, big = 28.sp, small = 13.sp)
                        Text("сегодня", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Цель на день", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    Text(fmtDur(goalMs), style = MaterialTheme.typography.titleLarge)
                    val left = goalMs - t.totalMs
                    Text(
                        if (left >= 0) "Осталось ${fmtDur(left)}" else "Превышено на ${fmtDur(-left)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (left >= 0) cs.onSurface else cs.error,
                    )
                    if (ySoFar >= 0) {
                        DeltaPill(t.totalMs, ySoFar)
                        Text("к вчерашнему дню в это же время", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
        }

        // --- Три плитки разной формы
        Row(Modifier.fillMaxWidth().appear(2), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val shapes = listOf(
                cardShapeOf(CardShapeStyle.ASYMMETRIC, r), cardShapeOf(CardShapeStyle.LEAF, r), cardShapeOf(CardShapeStyle.ASYMMETRIC, r),
            )
            val tiles = listOf(
                Triple(Icons.Rounded.RocketLaunch, "${t.launches}", "запусков"),
                Triple(Icons.Rounded.LockOpen, "${t.unlocks}", "разблокировок"),
                Triple(Icons.Rounded.Apps, "${t.apps.size}", "приложений"),
            )
            tiles.forEachIndexed { i, (icon, v, label) ->
                TfCard(Modifier.weight(1f), shape = shapes[i], padding = 14.dp) {
                    IconBadge(icon, size = 36.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(v, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
                    Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
                }
            }
        }

        TwoPane(
            left = {
                TfCard(Modifier.fillMaxWidth().appear(3)) {
                    SectionTitle("Сегодня по часам")
                    Spacer(Modifier.height(10.dp))
                    val nowH = LocalTime.now().hour
                    TimeChart(
                        values = t.hourly.toList(),
                        labels = (0..23).map { it.toString() },
                        details = (0..23).map { "%02d:00–%02d:00".format(it, (it + 1) % 24) },
                        highlight = nowH, labelEvery = 3, goalMs = null,
                    )
                }
                TfCard(Modifier.fillMaxWidth().appear(4)) {
                    SectionTitle("Последние 7 дней")
                    Spacer(Modifier.height(10.dp))
                    week?.let { w ->
                        TimeChart(
                            values = w.days.map { it.total },
                            labels = w.days.map { weekdayShort(it.start) },
                            details = w.days.map { dateLong(it.start) },
                            highlight = w.days.lastIndex,
                            goalMs = goalMs,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("В среднем ${fmtDur(w.avgPerDayMs)} в день", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            prevWeek?.let { DeltaPill(w.totalMs, it.totalMs) }
                        }
                    } ?: LoadingBox()
                }
            },
            right = {
                TfCard(Modifier.fillMaxWidth().appear(5)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("Чаще всего сегодня", Modifier.weight(1f))
                        TfButton("Все", openApps, tonal = true)
                    }
                    Spacer(Modifier.height(6.dp))
                    if (t.apps.isEmpty()) {
                        Text("Пока нет данных за сегодня", color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                    }
                    val top = t.apps.take(5)
                    val maxT = (top.firstOrNull()?.timeMs ?: 1L).toFloat()
                    top.forEach { AppUsageRow(it, it.timeMs / maxT) }
                }
            },
        )
    }
}
