package com.timeflow.app.ui

import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import com.timeflow.app.data.*
import kotlin.math.roundToInt

private val SeedColors = listOf(
    0xFF6750A4, 0xFF0B6BCB, 0xFF006A6A, 0xFF1B7F3A, 0xFF7D8B00, 0xFFB8860B,
    0xFFD9480F, 0xFFBA1A1A, 0xFFC2185B, 0xFF795548, 0xFF455A64,
).map { it.toInt() }
private val BgColors = listOf(
    0xFFFFFBFE, 0xFFF3EDF7, 0xFFE8F5E9, 0xFFE3F2FD, 0xFFFFF3E0, 0xFFFCE4EC,
    0xFF000000, 0xFF111418, 0xFF1A1B2E, 0xFF10201A, 0xFF2B1A1A, 0xFF21182E,
).map { it.toInt() }
private val CardColors = listOf(
    0xFFFFFFFF, 0xFFEADDFF, 0xFFD7F0DD, 0xFFD3E4FF, 0xFFFFE0B2, 0xFFFFD9E2,
    0xFF1E1E24, 0xFF22262E, 0xFF2A2D4A, 0xFF1B3329, 0xFF3A2424, 0xFF33264A,
).map { it.toInt() }

@Composable
fun AppearanceScreen(pad: PaddingValues) {
    val ctx = LocalContext.current
    val store = remember { SettingsStore.get(ctx) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(pad)) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Row(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(0.4f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PageTitle("Оформление", "Изменения видны сразу")
                    PreviewCard()
                }
                Column(Modifier.weight(0.6f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Controls(store)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
                    PageTitle("Оформление", "Изменения видны сразу")
                    Spacer(Modifier.height(8.dp))
                    PreviewCard()
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) { Controls(store); Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

/** Живой предпросмотр: использует текущий стиль целиком. */
@Composable
private fun PreviewCard() {
    val cs = MaterialTheme.colorScheme
    TfCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Timer, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Пример карточки", style = MaterialTheme.typography.titleMedium)
                Text("3 ч 24 мин сегодня", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            DeltaPill(80, 100)
        }
        Spacer(Modifier.height(10.dp))
        WavyProgress(0.7f, Modifier.fillMaxWidth().height(14.dp), animated = true)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TfButton("Кнопка", {})
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    TfCard(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Controls(store: SettingsStore) {
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    val s = st.settings
    val api31 = Build.VERSION.SDK_INT >= 31
    val dyn = s.dynamicColor && api31
    fun upd(f: (AppSettings) -> AppSettings) = store.update(f)

    Section("Тема") {
        if (s.backgroundColor != 0) Text("Выбран свой цвет фона: светлая или тёмная тема подбирается по нему.",
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        SegmentedPills(ThemeMode.entries.map { it.title }, s.themeMode.ordinal) { i -> upd { it.copy(themeMode = ThemeMode.entries[i]) } }
        Spacer(Modifier.height(8.dp))
        SwitchRow("Динамические цвета", if (api31) "Палитра из обоев (Material You)" else "Доступно на Android 12 и новее",
            s.dynamicColor && api31, api31) { v -> upd { it.copy(dynamicColor = v) } }
        SwitchRow("AMOLED-чёрный", "Для тёмной темы", s.amoled) { v -> upd { it.copy(amoled = v) } }
    }

    Section("Цвет и палитра") {
        if (dyn) Text("Включены динамические цвета — выключите их, чтобы выбрать свой цвет.",
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        ColorSwatchRow(SeedColors, s.seedColor, withAuto = false, enabled = !dyn) { c -> upd { it.copy(seedColor = c) } }
        val hsv = remember(s.seedColor) { FloatArray(3).also { android.graphics.Color.colorToHSV(s.seedColor, it) } }
        fun setHsv(h: Float = hsv[0], sa: Float = hsv[1], v: Float = hsv[2]) =
            upd { it.copy(seedColor = android.graphics.Color.HSVToColor(floatArrayOf(h, sa, v))) }
        LabeledSlider("Оттенок", hsv[0], 0f..360f, "${hsv[0].roundToInt()}°", enabled = !dyn) { setHsv(h = it) }
        LabeledSlider("Насыщенность", hsv[1], 0f..1f, "${(hsv[1] * 100).roundToInt()}%", enabled = !dyn) { setHsv(sa = it) }
        LabeledSlider("Яркость", hsv[2], 0.2f..1f, "${(hsv[2] * 100).roundToInt()}%", enabled = !dyn) { setHsv(v = it) }
        Text("Стиль палитры", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaletteKind.entries.forEach { p ->
                FilterChip(s.palette == p, { upd { it.copy(palette = p) } }, { Text(p.title) }, enabled = !dyn, shape = st.buttonShape)
            }
        }
    }

    Section("Фон и карточки") {
        Text("Цвет фона", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        ColorSwatchRow(BgColors, s.backgroundColor, withAuto = true) { c -> upd { it.copy(backgroundColor = c) } }
        Spacer(Modifier.height(6.dp))
        Text("Цвет карточек", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        ColorSwatchRow(CardColors, s.cardColor, withAuto = true) { c -> upd { it.copy(cardColor = c) } }
        Spacer(Modifier.height(6.dp))
        LabeledSlider("Прозрачность карточек", s.cardAlpha, 0.2f..1f, "${(s.cardAlpha * 100).roundToInt()}%") { v -> upd { it.copy(cardAlpha = v) } }
    }

    Section("Фоновые эффекты") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BgEffect.entries.forEach { e ->
                FilterChip(s.effect == e, { upd { it.copy(effect = e) } }, { Text(e.title) }, shape = st.buttonShape)
            }
        }
    }

    Section("Формы") {
        Text("Карточки", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardShapeStyle.entries.forEach { c ->
                ShapeTile(c.title, s.cardShape == c, { upd { it.copy(cardShape = c) } }) {
                    Box(Modifier.size(64.dp, 44.dp).clip(cardShapeOf(c, st.radius.coerceAtMost(26.dp))).background(cs.primary))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Иконки и аватары", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            IconShapeStyle.entries.forEach { c ->
                ShapeTile(c.title, s.iconShape == c, { upd { it.copy(iconShape = c) } }) {
                    Box(Modifier.size(46.dp).clip(iconShapeOf(c)).background(cs.tertiary))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Кнопки", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ButtonShapeStyle.entries.forEach { c ->
                ShapeTile(c.title, s.buttonShape == c, { upd { it.copy(buttonShape = c) } }) {
                    Box(Modifier.size(64.dp, 32.dp).clip(buttonShapeOf(c)).background(cs.secondary))
                }
            }
        }
    }

    Section("Скругления и анимации") {
        LabeledSlider("Радиус скругления", s.cornerRadius, 0f..48f, "${s.cornerRadius.roundToInt()} dp") { v -> upd { it.copy(cornerRadius = v) } }
        SwitchRow("Анимации", "Переходы, волны и фоновые эффекты", s.animations) { v -> upd { it.copy(animations = v) } }
        LabeledSlider("Скорость анимаций", s.animSpeed, 0.5f..2f, "×${"%.1f".format(s.animSpeed)}", enabled = s.animations) { v -> upd { it.copy(animSpeed = v) } }
    }

    TfButton("Сбросить оформление", { store.resetAppearance() }, icon = Icons.Rounded.Restore, tonal = true, modifier = Modifier.fillMaxWidth())
}
