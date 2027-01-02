package com.timeflow.app.ui

import com.timeflow.app.data.UsageRepo
import com.timeflow.app.Ticker
import com.timeflow.app.Alerts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.timeflow.app.data.SettingsStore
import com.timeflow.app.widget.WidgetKind
import com.timeflow.app.widget.WidgetUpdater
import kotlin.concurrent.thread
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(access: Boolean, pad: PaddingValues) {
    val ctx = LocalContext.current
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    val store = SettingsStore.get(ctx)
    val s = st.settings

    Page(pad) {
        PageTitle("Настройки", "TimeFlow")

        TfCard(Modifier.fillMaxWidth().appear(0)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Lock, container = if (access) cs.tertiaryContainer else cs.errorContainer,
                    tint = if (access) cs.onTertiaryContainer else cs.onErrorContainer)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Доступ к статистике", style = MaterialTheme.typography.titleMedium)
                    Text(if (access) "Выдан — данные читаются из системы" else "Не выдан — данных нет",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (!access) { RestrictedHint(); Spacer(Modifier.height(8.dp)) }
            TfButton(if (access) "Управление доступом" else "Выдать доступ", { openUsageAccess(ctx) }, tonal = access)
        }

        TfCard(Modifier.fillMaxWidth().appear(1)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Timer)
                Spacer(Modifier.width(14.dp))
                Text("Цель на день", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            LabeledSlider("Лимит экранного времени", s.dailyGoalMin / 30f, 1f..24f, fmtDur(s.dailyGoalMin * 60_000L), steps = 22) {
                store.update { cur -> cur.copy(dailyGoalMin = (it * 30).roundToInt()) }
            }
            Text("Цель используется в кольце на главной, на графиках и в виджетах.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }

        TfCard(Modifier.fillMaxWidth().appear(2)) {
            val alerts by store.alerts.collectAsState()
            val enableAlerts = rememberEnableAlerts()
            SwitchRow("Уведомления", "О превышении дневной цели и лимитов приложений", alerts) { on ->
                if (on) enableAlerts() else { store.setAlerts(false); Ticker.schedule(ctx) }
            }
            if (alerts && !Alerts.allowed(ctx)) Text("Уведомления запрещены в настройках телефона.",
                style = MaterialTheme.typography.bodySmall, color = cs.error)
            Text("Проверка раз в несколько минут. Лимит приложения задаётся во вкладке «Приложения».",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }

        val hidden = rememberHidden()
        if (hidden.isNotEmpty()) TfCard(Modifier.fillMaxWidth()) {
            Text("Скрытые приложения", style = MaterialTheme.typography.titleMedium)
            hidden.sorted().forEach { pkg ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(pkg, 36.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(UsageRepo.label(ctx, pkg), Modifier.weight(1f), maxLines = 1)
                    TfButton("Вернуть", {
                        store.setHidden(pkg, false)
                        UsageRepo.invalidate()
                        val appContext = ctx.applicationContext
                        thread { WidgetUpdater.updateAll(appContext) }
                    }, tonal = true)
                }
            }
        }

        TfCard(Modifier.fillMaxWidth().appear(2)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Widgets)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Виджеты на главный экран", style = MaterialTheme.typography.titleMedium)
                    Text("Настоящие виджеты Android: размер меняется, внешний вид настраивается",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(10.dp))
            WidgetKind.entries.forEach { k ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(k.title, style = MaterialTheme.typography.bodyLarge)
                        Text(k.description, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    TfButton("Добавить", {
                        val mgr = AppWidgetManager.getInstance(ctx)
                        val ok = mgr.isRequestPinAppWidgetSupported &&
                            mgr.requestPinAppWidget(ComponentName(ctx, k.provider), null, null)
                        if (!ok) Toast.makeText(ctx, "Лаунчер не поддерживает быстрое добавление: откройте список виджетов на главном экране и найдите TimeFlow", Toast.LENGTH_LONG).show()
                    }, tonal = true)
                }
            }
            Spacer(Modifier.height(4.dp))
            TfButton("Обновить все виджеты", {
                thread { WidgetUpdater.updateAll(ctx.applicationContext) }
                Toast.makeText(ctx, "Виджеты обновляются", Toast.LENGTH_SHORT).show()
            }, icon = Icons.Rounded.Refresh, tonal = true)
        }

        TfCard(Modifier.fillMaxWidth().appear(3)) {
            Text("О приложении", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("TimeFlow 1.5", style = MaterialTheme.typography.bodyMedium)
            Text("@nemtechtk — автор\n@a212bek — соавтор\n@claude.ai — соавтор", style = MaterialTheme.typography.bodyMedium)
            Text(
                "Статистика берётся из системного UsageStats API и обрабатывается только на устройстве. " +
                    "Приложение не требует интернета и ничего не отправляет. История по дням сохраняется на телефоне.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
        }
    }
}
