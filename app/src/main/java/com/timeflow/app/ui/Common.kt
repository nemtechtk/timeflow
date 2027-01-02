package com.timeflow.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import com.timeflow.app.Ticker
import com.timeflow.app.Alerts
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.widget.Toast
import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timeflow.app.data.AppUsage
import com.timeflow.app.data.IconCache
import com.timeflow.app.data.PeriodKind
import com.timeflow.app.data.PeriodStats
import com.timeflow.app.data.SettingsStore
import com.timeflow.app.data.UsageRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- данные
@Composable
fun rememberPeriod(kind: PeriodKind, offset: Int, tick: Int, access: Boolean): State<PeriodStats?> {
    val ctx = LocalContext.current.applicationContext
    val hidden = rememberHidden()
    val raw by produceState<PeriodStats?>(if (access) UsageRepo.peek(kind, offset) else null, kind, offset, tick, access, hidden) {
        if (access) UsageRepo.peek(kind, offset)?.let { value = it }
        value = if (access) withContext(Dispatchers.Default) { UsageRepo.period(ctx, kind, offset) } else null
    }
    return rememberUpdatedState(raw?.takeIf { it.kind == kind && it.offset == offset })
}

fun openUsageAccess(ctx: Context) {
    val i = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        .setData(Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(i) }.onFailure {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

@Composable
fun rememberHidden(): Set<String> {
    val ctx = LocalContext.current
    val store = remember { SettingsStore.get(ctx) }
    val hidden by store.hidden.collectAsState()
    return hidden
}

/** Включить уведомления: на Android 13+ сначала спрашиваем разрешение. */
@Composable
fun rememberEnableAlerts(): () -> Unit {
    val ctx = LocalContext.current
    val store = remember { SettingsStore.get(ctx) }
    fun enable() { store.setAlerts(true); Ticker.schedule(ctx) }
    fun openNotificationSettings() {
        Toast.makeText(ctx, "Разрешите уведомления для TimeFlow", Toast.LENGTH_LONG).show()
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        enable()
        if (!granted) openNotificationSettings()
    }
    return {
        when {
            Alerts.allowed(ctx) -> enable()
            Build.VERSION.SDK_INT >= 33 -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> { enable(); openNotificationSettings() }
        }
    }
}

fun openAppInfo(ctx: Context) {
    runCatching {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** Android 13+ блокирует доступ приложениям, установленным из APK, пока это не разрешить вручную. */
@Composable
fun RestrictedHint() {
    if (Build.VERSION.SDK_INT < 33) return
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Сначала сделайте это", style = MaterialTheme.typography.titleMedium)
        Text(
            "1. Нажмите «О приложении» и включите «Разрешить запрещённые настройки» (иногда этот пункт спрятан в меню ⋮).\n" +
                "2. Вернитесь сюда, нажмите «Выдать доступ» и включите TimeFlow.\n\n" +
                "Пункта нет? Нажмите «Выдать доступ», один раз коснитесь серого переключателя и повторите шаг 1.",
            style = MaterialTheme.typography.bodyMedium,
        )
        TfButton("О приложении", { openAppInfo(ctx) }, tonal = true, icon = Icons.Rounded.Info)
    }
}

// ---------------------------------------------------------------- анимация появления
@Composable
fun Modifier.appear(index: Int = 0): Modifier {
    val st = LocalTf.current
    val a = remember { Animatable(if (st.animations) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (a.value < 1f) a.animateTo(1f, tween(500, delayMillis = (index * 55).coerceAtMost(450), easing = FastOutSlowInEasing))
    }
    return this.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 36.dp.toPx() }
}

// ---------------------------------------------------------------- страницы
@Composable
fun Page(pad: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 1000.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
fun PageTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(start = 4.dp, top = 4.dp)) {
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.headlineLarge)
    }
}

/** Две колонки на широких экранах, одна — на телефоне. */
@Composable
fun TwoPane(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 680.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp), content = left)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp), content = right)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { left(); right() }
        }
    }
}

// ---------------------------------------------------------------- карточки и кнопки
/** Пружинящее уменьшение при нажатии. */
@Composable
fun Modifier.bounce(source: MutableInteractionSource): Modifier {
    val st = LocalTf.current
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed && st.animations) 0.95f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "bounce")
    return this.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
fun TfCard(
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    onClick: (() -> Unit)? = null,
    container: Color? = null,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val st = LocalTf.current
    val color = (container ?: st.cardColor).copy(alpha = st.cardAlpha)
    val contentColor = if (container == null) st.onCard else contentColorFor(container)
    val sh = shape ?: st.cardShape
    val source = remember { MutableInteractionSource() }
    val inner = (if (st.animations) Modifier.animateContentSize(spring(dampingRatio = 0.85f, stiffness = 400f)) else Modifier).padding(padding)
    val body: @Composable () -> Unit = {
        if (container == null && st.settings.cardColor != 0) {
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(onSurface = st.onCard, onSurfaceVariant = st.onCard.copy(alpha = 0.75f)),
                typography = MaterialTheme.typography, shapes = MaterialTheme.shapes,
            ) { Column(inner, content = content) }
        } else Column(inner, content = content)
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.bounce(source), interactionSource = source, shape = sh, color = color, contentColor = contentColor, content = body)
    } else {
        Surface(modifier = modifier, shape = sh, color = color, contentColor = contentColor, content = body)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier)
}

@Composable
fun TfButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null, tonal: Boolean = false, enabled: Boolean = true,
) {
    val st = LocalTf.current
    val source = remember { MutableInteractionSource() }
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
    if (tonal) FilledTonalButton(onClick = onClick, modifier = modifier.bounce(source), interactionSource = source, enabled = enabled, shape = st.buttonShape, content = content)
    else Button(onClick = onClick, modifier = modifier.bounce(source), interactionSource = source, enabled = enabled, shape = st.buttonShape, content = content)
}

/** Сегментированный переключатель со скользящим индикатором. */
@Composable
fun SegmentedPills(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    val shape = st.buttonShape
    BoxWithConstraints(modifier.fillMaxWidth().height(50.dp).clip(shape).background(cs.surfaceContainerHighest)) {
        val itemW = maxWidth / options.size
        val measurer = rememberTextMeasurer()
        val base = LocalTextStyle.current.copy(fontWeight = FontWeight.SemiBold)
        val room = with(LocalDensity.current) { (itemW - 20.dp).toPx() }
        val widest = options.maxOf { measurer.measure(it, base).size.width }
        val textStyle = if (widest > room) base.copy(fontSize = base.fontSize * (room / widest), letterSpacing = 0.sp) else base
        val offset by animateDpAsState(itemW * selected, spring(dampingRatio = 0.75f, stiffness = 380f), label = "pill")
        Box(Modifier.offset(x = offset).width(itemW).fillMaxHeight().padding(4.dp).clip(shape).background(cs.primary))
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, t ->
                val c by animateColorAsState(if (i == selected) cs.onPrimary else cs.onSurfaceVariant, tween(250), label = "pt")
                Box(Modifier.weight(1f).fillMaxHeight().clip(shape).clickable { onSelect(i) }, contentAlignment = Alignment.Center) {
                    Text(t, color = c, style = textStyle, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- иконки
@Composable
fun AppIcon(pkg: String, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    val st = LocalTf.current
    var bmp by remember(pkg) { mutableStateOf(IconCache.peek(pkg)) }
    LaunchedEffect(pkg) {
        if (bmp == null) bmp = withContext(Dispatchers.IO) { IconCache.load(ctx, pkg) }
    }
    Box(
        modifier.size(size).clip(st.iconShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.size(size * iconContentScale(st.settings.iconShape))) }
    }
}

@Composable
fun IconBadge(
    icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 44.dp,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val st = LocalTf.current
    Box(modifier.size(size).clip(st.iconShape).background(container), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * minOf(0.5f, iconContentScale(st.settings.iconShape) * 0.75f)), tint = tint)
    }
}

// ---------------------------------------------------------------- текст
@Composable
fun BigDuration(ms: Long, big: TextUnit = 40.sp, small: TextUnit = 18.sp, color: Color = Color.Unspecified) {
    val animate = LocalTf.current.animations
    val target = (ms / 60_000L).toInt()
    val count = remember { Animatable(if (animate) 0f else target.toFloat()) }
    LaunchedEffect(target, animate) {
        if (animate) count.animateTo(target.toFloat(), tween(900, easing = FastOutSlowInEasing)) else count.snapTo(target.toFloat())
    }
    val m = count.value.roundToInt()
    val h = m / 60
    val mm = m % 60
    Text(
        buildAnnotatedString {
            if (h > 0) {
                withStyle(SpanStyle(fontSize = big, fontWeight = FontWeight.Bold)) { append("$h") }
                withStyle(SpanStyle(fontSize = small)) { append(" ч ") }
            }
            withStyle(SpanStyle(fontSize = big, fontWeight = FontWeight.Bold)) { append("$mm") }
            withStyle(SpanStyle(fontSize = small)) { append(" мин") }
        },
        color = color, maxLines = 1,
    )
}

@Composable
fun DeltaPill(cur: Long, prev: Long, modifier: Modifier = Modifier, lowerIsBetter: Boolean = true) {
    if (prev <= 0L) return
    val pct = ((cur - prev) * 100.0 / prev).roundToInt()
    val up = pct > 0
    val good = if (lowerIsBetter) !up else up
    val cs = MaterialTheme.colorScheme
    val bg = if (pct == 0) cs.surfaceVariant else if (good) cs.tertiaryContainer else cs.errorContainer
    val fg = if (pct == 0) cs.onSurfaceVariant else if (good) cs.onTertiaryContainer else cs.onErrorContainer
    Row(
        modifier.clip(CircleShape).background(bg).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (pct == 0) Icons.Rounded.Remove else if (up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
            null, Modifier.size(14.dp), tint = fg)
        Spacer(Modifier.width(4.dp))
        Text("${abs(pct)}%", color = fg, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AppUsageRow(app: AppUsage, share: Float, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val clickMod = if (onClick != null) Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick) else Modifier
    Row(modifier.then(clickMod).padding(vertical = 6.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app.pkg, 46.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(app.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(fmtDur(app.timeMs), fontWeight = FontWeight.Bold)
            }
            WavyProgress(share, Modifier.fillMaxWidth().height(12.dp))
            Text("${app.launches} ${plural(app.launches, "запуск", "запуска", "запусков")}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun NoAccessCard(openSettings: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    TfCard(container = MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Lock, container = MaterialTheme.colorScheme.primary, tint = MaterialTheme.colorScheme.onPrimary, size = 52.dp)
            Spacer(Modifier.width(14.dp))
            Text("Нужен доступ к статистике", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "TimeFlow читает системную статистику использования приложений (Usage Access). " +
                "Включите переключатель для TimeFlow на открывшемся экране. Данные не покидают устройство.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(14.dp))
        RestrictedHint()
        if (Build.VERSION.SDK_INT >= 33) Spacer(Modifier.height(8.dp))
        TfButton("Выдать доступ", { openUsageAccess(ctx) })
    }
}

@Composable
fun LoadingBox() {
    Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
        WavyProgress(0.6f, Modifier.width(140.dp).height(16.dp), animated = true)
    }
}

// ---------------------------------------------------------------- элементы настройки
@Composable
fun LabeledSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String,
    steps: Int = 0, enabled: Boolean = true, onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps, enabled = enabled)
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onChange, enabled = enabled)
    }
}

/** Ряд цветовых образцов. Значение 0 в [colors] — «Авто». */
@Composable
fun ColorSwatchRow(colors: List<Int>, selected: Int, withAuto: Boolean, enabled: Boolean = true, onPick: (Int) -> Unit) {
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val store = remember { SettingsStore.get(ctx) }
    val custom by store.customColors.collectAsState()
    var picking by remember { mutableStateOf(false) }
    val base = (if (withAuto) listOf(0) + colors else colors) + custom.filter { it !in colors }
    val all = if (selected != 0 && selected !in base) base + selected else base
    if (picking) {
        ColorPickerDialog(if (selected != 0) selected else cs.primary.toArgb(), onDismiss = { picking = false }) { c ->
            picking = false
            store.addCustomColor(c)
            onPick(c)
        }
    }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        all.forEach { c ->
            val isSel = c == selected
            Box(
                Modifier.size(46.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f }
                    .clip(st.iconShape)
                    .background(if (c == 0) cs.surfaceContainerHighest else Color(c))
                    .then(if (isSel) Modifier.border(3.dp, cs.primary, st.iconShape) else Modifier.border(1.dp, cs.outlineVariant, st.iconShape))
                    .clickable(enabled = enabled) { onPick(c) },
                contentAlignment = Alignment.Center,
            ) {
                if (c == 0) Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(22.dp), tint = cs.onSurfaceVariant)
                else if (isSel) Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = contrastOn(Color(c)))
            }
        }
        Box(
            Modifier.size(46.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f }
                .clip(st.iconShape).background(cs.primaryContainer)
                .clickable(enabled = enabled) { picking = true },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Add, "Свой цвет", Modifier.size(22.dp), tint = cs.onPrimaryContainer) }
    }
}

@Composable
fun ShapeTile(label: String, selected: Boolean, onClick: () -> Unit, sample: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) cs.primaryContainer else cs.surfaceContainerHighest, tween(250), label = "tile")
    val zoom = animateFloatAsState(if (selected) 1.06f else 1f, spring(dampingRatio = 0.4f, stiffness = 450f), label = "zoom")
    Column(
        Modifier.graphicsLayer { scaleX = zoom.value; scaleY = zoom.value }.clip(RoundedCornerShape(18.dp)).background(bg)
            .then(if (selected) Modifier.border(2.dp, cs.primary, RoundedCornerShape(18.dp)) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) { sample() }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
