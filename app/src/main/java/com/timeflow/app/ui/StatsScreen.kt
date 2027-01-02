package com.timeflow.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timeflow.app.data.AppUsage
import com.timeflow.app.data.PeriodKind
import com.timeflow.app.data.PeriodStats
import com.timeflow.app.data.UsageRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

@Composable
fun StatsScreen(access: Boolean, tick: Int, pad: PaddingValues) {
    val ctx = LocalContext.current.applicationContext
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    var kindIdx by rememberSaveable { mutableIntStateOf(1) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var chartIdx by rememberSaveable { mutableIntStateOf(0) }
    val kind = PeriodKind.entries[kindIdx]
    val cur by rememberPeriod(kind, offset, tick, access)
    val prev by rememberPeriod(kind, offset + 1, tick, access)
    val ySoFar by produceState(if (access) UsageRepo.lastYesterdaySoFar else -1L, tick, access, rememberHidden()) {
        value = if (access) withContext(Dispatchers.Default) { UsageRepo.yesterdaySoFarMs(ctx) } else -1L
    }
    val goalMs = st.settings.dailyGoalMin * 60_000L

    Page(pad) {
        PageTitle("Статистика", "Экранное время")
        SegmentedPills(PeriodKind.entries.map { it.title }, kindIdx) { kindIdx = it; offset = 0 }

        if (!access) { NoAccessCard(); return@Page }
        val c = cur
        if (c == null) { LoadingBox(); return@Page }
        val p = prev

        // Навигация по периодам
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton({ offset += 1 }, shape = st.buttonShape,
                enabled = p != null && (p.totalMs > 0 || p.firstDay > UsageRepo.earliestDay())) { Icon(Icons.Rounded.ChevronLeft, "Назад") }
            Text(periodTitle(c), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            FilledTonalIconButton({ offset -= 1 }, enabled = offset > 0, shape = st.buttonShape) { Icon(Icons.Rounded.ChevronRight, "Вперёд") }
        }

        // Сводка
        val prevTotal = if (kind == PeriodKind.DAY && offset == 0 && ySoFar >= 0) ySoFar else (p?.totalMs ?: 0L)
        TfCard(Modifier.fillMaxWidth().appear(0), container = cs.primaryContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Всего", style = MaterialTheme.typography.labelLarge)
                    BigDuration(c.totalMs, big = 46.sp, small = 20.sp)
                    if (kind != PeriodKind.DAY) {
                        Text("≈ ${fmtDur(c.avgPerDayMs)} в день", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeltaPill(c.totalMs, prevTotal, lowerIsBetter = true)
                    Text(
                        if (kind == PeriodKind.DAY && offset == 0) "к вчера в это время" else "к прошлому периоду",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        TwoPane(
            left = {
                // График
                TfCard(Modifier.fillMaxWidth().appear(1)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle(if (kind == PeriodKind.DAY) "По часам" else "По дням", Modifier.weight(1f))
                        if (kind != PeriodKind.DAY) {
                            listOf("Столбцы", "Линия").forEachIndexed { i, t ->
                                FilterChip(chartIdx == i, { chartIdx = i }, { Text(t) }, Modifier.padding(start = 6.dp), shape = st.buttonShape)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (kind == PeriodKind.DAY) {
                        TimeChart(
                            c.hourly.toList(), (0..23).map { it.toString() },
                            (0..23).map { "%02d:00–%02d:00".format(it, (it + 1) % 24) }, labelEvery = 3,
                        )
                    } else {
                        TimeChart(
                            values = c.days.map { it.total },
                            labels = c.days.map { if (kind == PeriodKind.WEEK) weekdayShort(it.start) else dateLong(it.start).substringAfter(", ").substringBefore(' ') },
                            details = c.days.map { dateLong(it.start) },
                            type = if (chartIdx == 0) ChartType.BARS else ChartType.LINE,
                            goalMs = goalMs, labelEvery = if (kind == PeriodKind.WEEK) 1 else 5,
                            highlight = if (offset == 0) c.days.lastIndex else -1,
                        )
                        Text("Пунктир — дневная цель ${fmtDur(goalMs)}", style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    }
                }

                // Распределение
                TfCard(Modifier.fillMaxWidth().appear(2)) {
                    SectionTitle("Распределение по приложениям")
                    Spacer(Modifier.height(12.dp))
                    DistributionBlock(c)
                }
            },
            right = {
                // Сравнение
                if (p != null) CompareCard(c, p, prevTotal, kind, Modifier.appear(3))
                ChangesCard(c, p, Modifier.appear(4))

                // История
                TfCard(Modifier.fillMaxWidth().appear(5)) {
                    SectionTitle("История активности")
                    Spacer(Modifier.height(10.dp))
                    if (kind == PeriodKind.DAY) PeakHours(c)
                    else {
                        if (kind == PeriodKind.MONTH) { HeatCalendar(c) { ds -> kindIdx = 0; offset = daysAgo(ds) }; Spacer(Modifier.height(14.dp)) }
                        DayList(c) { ds ->
                            kindIdx = 0; offset = daysAgo(ds)
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun DistributionBlock(c: PeriodStats) {
    val cs = MaterialTheme.colorScheme
    if (c.apps.isEmpty()) { Text("Нет данных", color = cs.onSurfaceVariant); return }
    val palette = donutColors(cs)
    val top = c.apps.take(5)
    val others = c.totalMs - top.sumOf { it.timeMs }
    val parts = top.mapIndexed { i, a -> a.timeMs.toFloat() to palette[i] } +
        (if (others > 0) listOf(others.toFloat() to palette[5]) else emptyList())
    Row(verticalAlignment = Alignment.CenterVertically) {
        DonutChart(parts, chartSize = 150.dp, stroke = 22.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${c.apps.size}", style = MaterialTheme.typography.headlineSmall)
                Text(plural(c.apps.size, "приложение", "приложения", "приложений"), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            top.forEachIndexed { i, a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(palette[i]))
                    Spacer(Modifier.width(8.dp))
                    Text(a.label, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodyMedium,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text("${(a.timeMs * 100f / max(c.totalMs, 1L)).toInt()}%", style = MaterialTheme.typography.labelLarge)
                }
            }
            if (others > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(palette[5]))
                Spacer(Modifier.width(8.dp))
                Text("Другие", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${(others * 100f / max(c.totalMs, 1L)).toInt()}%", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun CompareRow(title: String, now: String, before: String, cur: Long, prev: Long, lowerIsBetter: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(now, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(8.dp))
                Text("было $before", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
        }
        DeltaPill(cur, prev, lowerIsBetter = lowerIsBetter)
    }
}

@Composable
private fun CompareCard(c: PeriodStats, p: PeriodStats, prevTotal: Long, kind: PeriodKind, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    TfCard(modifier.fillMaxWidth()) {
        SectionTitle("Сравнение с предыдущим периодом")
        Spacer(Modifier.height(12.dp))
        val mx = max(max(c.totalMs, prevTotal), 1L).toFloat()
        Text("Сейчас · ${fmtDur(c.totalMs)}", style = MaterialTheme.typography.labelLarge)
        WavyProgress(c.totalMs / mx, Modifier.fillMaxWidth().height(16.dp), color = cs.primary)
        Spacer(Modifier.height(6.dp))
        Text("Раньше · ${fmtDur(prevTotal)}", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        WavyProgress(prevTotal / mx, Modifier.fillMaxWidth().height(16.dp), color = cs.outline)
        Spacer(Modifier.height(8.dp))
        CompareRow("Запуски приложений", "${c.launches}", "${p.launches}", c.launches.toLong(), p.launches.toLong())
        CompareRow("Разблокировки", "${c.unlocks}", "${p.unlocks}", c.unlocks.toLong(), p.unlocks.toLong())
        if (kind != PeriodKind.DAY) {
            CompareRow("В среднем за день", fmtDur(c.avgPerDayMs), fmtDur(p.avgPerDayMs), c.avgPerDayMs, p.avgPerDayMs, lowerIsBetter = true)
        }
        if (p.days.any { it.approx }) {
            Text("Часть прошлых дней восстановлена из сводки системы — запуски там недоступны.",
                style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun ChangesCard(c: PeriodStats, p: PeriodStats?, modifier: Modifier) {
    if (p == null) return
    val cs = MaterialTheme.colorScheme
    val before = p.apps.associate { it.pkg to it.timeMs }
    val diffs = c.apps.map { it to (it.timeMs - (before[it.pkg] ?: 0L)) } +
        p.apps.filter { a -> c.apps.none { it.pkg == a.pkg } }.map { AppUsage(it.pkg, it.label, 0L, 0) to -it.timeMs }
    val up = diffs.filter { it.second > 60_000 }.sortedByDescending { it.second }.take(3)
    val down = diffs.filter { it.second < -60_000 }.sortedBy { it.second }.take(3)
    if (up.isEmpty() && down.isEmpty()) return
    TfCard(modifier.fillMaxWidth()) {
        SectionTitle("Что изменилось")
        Spacer(Modifier.height(8.dp))
        @Composable fun line(a: AppUsage, d: Long) {
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a.pkg, 36.dp)
                Spacer(Modifier.width(10.dp))
                Text(a.label, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text((if (d > 0) "+" else "−") + fmtDur(abs(d)), fontWeight = FontWeight.Bold,
                    color = if (d > 0) cs.error else cs.tertiary)
            }
        }
        if (up.isNotEmpty()) { Text("Стали больше", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant); up.forEach { line(it.first, it.second) } }
        if (down.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Стали меньше", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            down.forEach { line(it.first, it.second) }
        }
    }
}

@Composable
private fun PeakHours(c: PeriodStats) {
    val cs = MaterialTheme.colorScheme
    val top = c.hourly.withIndex().filter { it.value > 0 }.sortedByDescending { it.value }.take(3)
    if (top.isEmpty()) { Text("Пока нет активности", color = cs.onSurfaceVariant); return }
    val mx = top.first().value.toFloat()
    Text("Самые активные часы", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
    top.forEach { (h, v) ->
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("%02d:00".format(h), Modifier.width(56.dp), fontWeight = FontWeight.SemiBold)
            WavyProgress(v / mx, Modifier.weight(1f).height(14.dp))
            Text(fmtDur(v), Modifier.width(84.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun HeatCalendar(c: PeriodStats, onOpenDay: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val st = LocalTf.current
    val mx = max(c.days.maxOfOrNull { it.total } ?: 1L, 1L).toFloat()
    val lead = dayLocal(c.firstDay).dayOfWeek.value - 1
    val cells: List<Int?> = List(lead) { null } + c.days.indices.toList()
    val rows = cells.chunked(7)
    Row(Modifier.fillMaxWidth()) {
        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(4.dp))
    rows.forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            for (i in 0 until 7) {
                val idx = row.getOrNull(i)
                Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                    if (idx != null) {
                        val d = c.days[idx]
                        val k = d.total / mx
                        Box(
                            Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenDay(d.start) }
                                .background(if (d.total == 0L) cs.surfaceContainerHighest else cs.primary.copy(alpha = 0.18f + 0.82f * k)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(dayLocal(d.start).dayOfMonth.toString(), fontSize = 11.sp,
                                color = if (k > 0.55f) cs.onPrimary else cs.onSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayList(c: PeriodStats, onOpenDay: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val mx = max(c.days.maxOfOrNull { it.total } ?: 1L, 1L).toFloat()
    c.days.reversed().forEach { d ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onOpenDay(d.start) }.padding(vertical = 7.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width(96.dp)) {
                Text(weekdayShort(d.start), fontWeight = FontWeight.SemiBold)
                Text(dateShort(d.start), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
            WavyProgress(d.total / mx, Modifier.weight(1f).height(14.dp))
            Text(fmtDur(d.total), Modifier.width(86.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge)
        }
    }
}
