package com.timeflow.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.timeflow.app.data.CardShapeStyle
import com.timeflow.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val AccentColors = listOf(
    0xFF6750A4, 0xFF0B6BCB, 0xFF006A6A, 0xFF1B7F3A, 0xFFB8860B, 0xFFD9480F, 0xFFBA1A1A, 0xFFC2185B, 0xFFFFFFFF, 0xFF1C1B1F,
).map { it.toInt() }
private val BgColorsW = listOf(
    0xFFFFFBFE, 0xFFEADDFF, 0xFFD7F0DD, 0xFFD3E4FF, 0xFFFFE0B2, 0xFFFFD9E2,
    0xFF000000, 0xFF1E1E24, 0xFF2A2D4A, 0xFF1B3329, 0xFF3A2424, 0xFF33264A,
).map { it.toInt() }

class WidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val mgr = AppWidgetManager.getInstance(this)
        val cls = mgr.getAppWidgetInfo(widgetId)?.provider?.className
        val kind = WidgetKind.entries.firstOrNull { it.provider.name == cls } ?: WidgetKind.TIME

        setContent {
            TimeFlowTheme {
                ConfigScreen(widgetId, kind, mgr) { cfg ->
                    lifecycleScope.launch {
                        withContext(Dispatchers.Default) {
                            WidgetConfigStore.set(this@WidgetConfigActivity, widgetId, cfg)
                            WidgetUpdater.update(this@WidgetConfigActivity, mgr, widgetId, kind)
                        }
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                        finish()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfigScreen(id: Int, kind: WidgetKind, mgr: AppWidgetManager, onSave: (WidgetConfig) -> Unit) {
    val ctx = LocalContext.current
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    val (wDp, hDp) = remember { WidgetUpdater.size(mgr, id, kind) }
    var cfg by remember { mutableStateOf(WidgetConfigStore.get(ctx, id)) }
    val data by produceState<WidgetData?>(null) {
        value = withContext(Dispatchers.Default) { WidgetData.load(ctx, preview = true) }
    }
    val bmp by produceState<Bitmap?>(null, cfg, data) {
        val d = data
        if (d != null) value = withContext(Dispatchers.Default) { WidgetRenderer.render(ctx, kind, cfg, wDp, hDp, d) }
    }

    Box(Modifier.fillMaxSize().background(cs.background), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 700.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.systemBars).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PageTitle("Виджет «${kind.title}»", "Настройка внешнего вида")

            // Предпросмотр на «обоях»
            Box(
                Modifier.fillMaxWidth().clip(st.cardShape)
                    .background(Brush.linearGradient(listOf(cs.primary, cs.tertiary, cs.secondary)))
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                val b = bmp
                if (b != null) Image(b.asImageBitmap(), "Предпросмотр", Modifier.size((wDp * 1.25f).dp, (hDp * 1.25f).dp))
                else Box(Modifier.size((wDp * 1.25f).dp, (hDp * 1.25f).dp))
            }

            TfCard(Modifier.fillMaxWidth()) {
                Text("Стиль", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WStyle.entries.forEach { s ->
                        FilterChip(cfg.style == s, { cfg = cfg.copy(style = s) }, { Text(s.title) }, shape = st.buttonShape)
                    }
                }
                Spacer(Modifier.height(10.dp))
                SegmentedPills(WTheme.entries.map { it.title }, cfg.theme.ordinal) { i -> cfg = cfg.copy(theme = WTheme.entries[i]) }
                if (kind == WidgetKind.CHART) {
                    Spacer(Modifier.height(10.dp))
                    SegmentedPills(ChartMode.entries.map { it.title }, cfg.chart.ordinal) { i -> cfg = cfg.copy(chart = ChartMode.entries[i]) }
                }
            }

            TfCard(Modifier.fillMaxWidth()) {
                Text("Цвета", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text("Акцент", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                ColorSwatchRow(AccentColors, cfg.accent, withAuto = true) { c -> cfg = cfg.copy(accent = c) }
                Spacer(Modifier.height(6.dp))
                Text("Фон", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                ColorSwatchRow(BgColorsW, cfg.bg, withAuto = true) { c -> cfg = cfg.copy(bg = c) }
                Spacer(Modifier.height(6.dp))
                LabeledSlider("Прозрачность фона", cfg.opacity.toFloat(), 0f..100f, "${cfg.opacity}%") { cfg = cfg.copy(opacity = it.roundToInt()) }
            }

            TfCard(Modifier.fillMaxWidth()) {
                Text("Форма", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardShapeStyle.entries.forEach { s ->
                        FilterChip(cfg.shape == s, { cfg = cfg.copy(shape = s) }, { Text(s.title) }, shape = st.buttonShape)
                    }
                }
                LabeledSlider("Радиус скругления", cfg.radius.toFloat(), 0f..48f, "${cfg.radius} dp") { cfg = cfg.copy(radius = it.roundToInt()) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                TfButton("Отмена", { (ctx as ComponentActivity).finish() }, Modifier.weight(1f), tonal = true)
                TfButton("Готово", { onSave(cfg) }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
