package com.timeflow.app.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import kotlin.concurrent.thread
import com.timeflow.app.widget.WidgetUpdater
import com.timeflow.app.data.SettingsStore
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import android.widget.Toast
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.timeflow.app.data.AppUsage
import com.timeflow.app.data.PeriodKind
import com.timeflow.app.data.UsageRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(access: Boolean, tick: Int, pad: PaddingValues, requestSort: Int = -1, onSortUsed: () -> Unit = {}) {
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    var kindIdx by rememberSaveable { mutableIntStateOf(0) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<AppUsage?>(null) }
    LaunchedEffect(requestSort) {
        if (requestSort >= 0) { kindIdx = 0; sort = requestSort; query = ""; onSortUsed() }
    }
    val kind = PeriodKind.entries[kindIdx]
    val period by rememberPeriod(kind, 0, tick, access)

    val list = remember(period, sort, query) {
        val base = period?.apps.orEmpty().filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
        when (sort) {
            0 -> base.sortedByDescending { it.timeMs }
            1 -> base.sortedByDescending { it.launches }
            else -> base.sortedBy { it.label.lowercase() }
        }
    }
    val maxTime = (period?.apps?.maxOfOrNull { it.timeMs } ?: 1L).toFloat()

    Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 1000.dp).fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, bottom = 24.dp,
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { PageTitle("Приложения", "Время и запуски") }
            item { SegmentedPills(PeriodKind.entries.map { it.title }, kindIdx) { kindIdx = it } }
            if (!access) { item { NoAccessCard() }; return@LazyColumn }
            item {
                TextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Поиск приложения") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Очистить") } },
                    shape = st.buttonShape,
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = cs.surfaceContainerHighest, unfocusedContainerColor = cs.surfaceContainerHighest,
                    ),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("По времени", "По запускам", "По имени").forEachIndexed { i, t ->
                        FilterChip(sort == i, { sort = i }, { Text(t) }, shape = st.buttonShape)
                    }
                }
            }
            if (period == null) item { LoadingBox() }
            else if (list.isEmpty()) item {
                Text("Ничего не найдено", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
            }
            items(list, key = { it.pkg }) { app ->
                TfCard(Modifier.fillMaxWidth().animateItem(), onClick = { selected = app }, padding = 12.dp) {
                    AppUsageRow(app, app.timeMs / maxTime)
                }
            }
        }
    }

    selected?.let { app ->
        ModalBottomSheet(onDismissRequest = { selected = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            AppDetail(app) { selected = null }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppDetail(app: AppUsage, onHidden: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val data by produceState<Triple<List<Pair<Long, Long>>, Int, Int>?>(null, app.pkg) {
        value = withContext(Dispatchers.Default) {
            Triple(UsageRepo.appDaily(ctx, app.pkg, 14), UsageRepo.appLaunches(ctx, app.pkg, 14), UsageRepo.appLaunches(ctx, app.pkg, 1))
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app.pkg, 64.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(app.label, style = MaterialTheme.typography.titleLarge)
                Text(app.pkg, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
        val d = data
        if (d == null) LoadingBox() else {
            val total14 = d.first.sumOf { it.second }
            val active = d.first.count { it.second > 0 }.coerceAtLeast(1)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "Сегодня" to fmtDur(d.first.last().second),
                    "За 14 дней" to fmtDur(total14),
                    "В день" to fmtDur(total14 / active),
                ).forEach { (t, v) ->
                    TfCard(Modifier.weight(1f), container = cs.secondaryContainer, padding = 12.dp) {
                        Text(t, style = MaterialTheme.typography.labelMedium)
                        Text(v, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Text("Запусков: сегодня ${d.third}, за 14 дней ${d.second}", style = MaterialTheme.typography.bodyMedium)
            TimeChart(
                values = d.first.map { it.second },
                labels = d.first.map { dayLocal(it.first).dayOfMonth.toString() },
                details = d.first.map { dateLong(it.first) },
                height = 150.dp, highlight = d.first.lastIndex, labelEvery = 2,
            )
        }
        val store = remember { SettingsStore.get(ctx) }
        val limits by store.limits.collectAsState()
        val alerts by store.alerts.collectAsState()
        val enableAlerts = rememberEnableAlerts()
        val limit = limits[app.pkg] ?: 0
        Text("Лимит в день", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Нет", 15 to "15 мин", 30 to "30 мин", 60 to "1 ч", 120 to "2 ч", 180 to "3 ч").forEach { (m, t) ->
                FilterChip(limit == m, {
                    store.setLimit(app.pkg, m)
                    if (m > 0) enableAlerts()
                }, { Text(t) }, shape = LocalTf.current.buttonShape)
            }
        }
        if (limit > 0) Text(
            if (alerts) "Придёт уведомление. Приложение не блокируется." else "Уведомления выключены — включите их в настройках.",
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
        TfButton("Скрыть из статистики", {
            store.setHidden(app.pkg, true)
            store.setLimit(app.pkg, 0)
            UsageRepo.invalidate()
            val appContext = ctx.applicationContext
            thread { WidgetUpdater.updateAll(appContext) }
            Toast.makeText(ctx, "Вернуть можно в настройках", Toast.LENGTH_SHORT).show()
            onHidden()
        }, Modifier.fillMaxWidth(), tonal = true)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val launch = ctx.packageManager.getLaunchIntentForPackage(app.pkg)
            if (launch != null) TfButton("Открыть", { ctx.startActivity(launch) }, Modifier.weight(1f), Icons.Rounded.PlayArrow)
            TfButton("О приложении", {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")))
            }, Modifier.weight(1f), Icons.Rounded.Info, tonal = true)
        }
    }
}
