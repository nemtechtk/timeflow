package com.timeflow.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableStateOf
import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
    val canDyn = Build.VERSION.SDK_INT >= 27
    val dyn = s.dynamicColor && canDyn
    val ctx = LocalContext.current
    val wall = if (dyn) wallpaperSeed(ctx) else null
    fun upd(f: (AppSettings) -> AppSettings) = store.update(f)
    var page by rememberSaveable { mutableIntStateOf(0) }

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Тема", "Цвет", "Фон", "Формы", "Анимации").forEachIndexed { i, t ->
            FilterChip(page == i, { page = i }, { Text(t) }, shape = st.buttonShape)
        }
    }

    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (!st.animations) EnterTransition.None togetherWith ExitTransition.None
            else {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(spring(0.8f, 380f)) { it / 4 * dir } + fadeIn(tween(280)) + scaleIn(tween(280), initialScale = 0.96f)) togetherWith
                    (slideOutHorizontally(tween(200)) { -it / 4 * dir } + fadeOut(tween(160)))
            }
        },
        label = "section",
    ) { p ->
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (p == 0) Section("Тема") {
            if (s.backgroundColor != 0) Text("Выбран свой цвет фона: светлая или тёмная тема подбирается по нему.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            SegmentedPills(ThemeMode.entries.map { it.title }, s.themeMode.ordinal) { i -> upd { it.copy(themeMode = ThemeMode.entries[i]) } }
            Spacer(Modifier.height(8.dp))
            SwitchRow("Динамические цвета", if (canDyn) "Палитра из обоев (Material You)" else "Доступно на Android 8.1 и новее",
                dyn, canDyn) { v ->
                // свой цвет фона и карточек перекрывал бы обои — сбрасываем его
                upd { if (v) it.copy(dynamicColor = true, backgroundColor = 0, cardColor = 0) else it.copy(dynamicColor = false) }
            }
            SwitchRow("AMOLED-чёрный", "Для тёмной темы", s.amoled) { v -> upd { it.copy(amoled = v) } }
        }

        if (p == 1) Section("Цвет и палитра") {
            if (dyn) Text("Включены динамические цвета — выключите их, чтобы выбрать свой цвет.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            if (dyn) Row(verticalAlignment = Alignment.CenterVertically) {
                if (wall != null) Box(Modifier.size(28.dp).clip(st.iconShape).background(Color(wall)))
                Spacer(Modifier.width(8.dp))
                Text(if (wall != null) "Цвет, взятый с обоев" else "Телефон не отдаёт цвета обоев (часто так с живыми обоями)",
                    style = MaterialTheme.typography.bodySmall)
            }
            ColorSwatchRow(SeedColors, s.seedColor, withAuto = false, enabled = !dyn) { c -> upd { it.copy(seedColor = c) } }
            Text("Кнопка «+» — любой свой цвет или HEX-код.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text("Стиль палитры", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaletteKind.entries.forEach { p ->
                    FilterChip(s.palette == p, { upd { it.copy(palette = p) } }, { Text(p.title) }, shape = st.buttonShape)
                }
            }
        }

        if (p == 2) Section("Фон и карточки") {
            Text("Цвет фона", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            ColorSwatchRow(BgColors, s.backgroundColor, withAuto = true) { c -> upd { it.copy(backgroundColor = c) } }
            Spacer(Modifier.height(6.dp))
            Text("Цвет карточек", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            ColorSwatchRow(CardColors, s.cardColor, withAuto = true) { c -> upd { it.copy(cardColor = c) } }
            Spacer(Modifier.height(6.dp))
            LabeledSlider("Прозрачность карточек", s.cardAlpha, 0.2f..1f, "${(s.cardAlpha * 100).roundToInt()}%") { v -> upd { it.copy(cardAlpha = v) } }
        }

        if (p == 2) Section("Фоновые эффекты") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BgEffect.entries.forEach { e ->
                    FilterChip(s.effect == e, { upd { it.copy(effect = e) } }, { Text(e.title) }, shape = st.buttonShape)
                }
            }
        }

        if (p == 3) Section("Формы") {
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

        if (p == 4) Section("Скругления и анимации") {
            Text("Нижняя панель", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    SegmentedPills(DockStyle.entries.map { it.title }, s.dockStyle.ordinal) { i -> upd { it.copy(dockStyle = DockStyle.entries[i]) } }
                    LabeledSlider("Высота волн", s.waveAmp, 0f..1.8f, "×${"%.1f".format(s.waveAmp)}") { v -> upd { it.copy(waveAmp = v) } }
                    LabeledSlider("Радиус скругления", s.cornerRadius, 0f..48f, "${s.cornerRadius.roundToInt()} dp") { v -> upd { it.copy(cornerRadius = v) } }
            SwitchRow("Анимации", "Переходы, волны и фоновые эффекты", s.animations) { v -> upd { it.copy(animations = v) } }
            LabeledSlider("Скорость анимаций", s.animSpeed, 0.5f..2f, "×${"%.1f".format(s.animSpeed)}", enabled = s.animations) { v -> upd { it.copy(animSpeed = v) } }
        }
        }
    }

    var confirmReset by remember { mutableStateOf(false) }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Сбросить оформление?") },
        text = { Text("Цвета, формы и анимации вернутся к стандартным.") },
        confirmButton = { TfButton("Сбросить", { confirmReset = false; store.resetAppearance() }) },
        dismissButton = { TfButton("Отмена", { confirmReset = false }, tonal = true) },
    )
    TfButton("Сбросить оформление", { confirmReset = true }, icon = Icons.Rounded.Restore, tonal = true, modifier = Modifier.fillMaxWidth())
}
