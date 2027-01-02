package com.timeflow.app.ui

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timeflow.app.data.AppSettings
import com.timeflow.app.data.PaletteKind
import com.timeflow.app.data.SettingsStore
import com.timeflow.app.data.ThemeMode

data class TfStyle(
    val settings: AppSettings,
    val dark: Boolean,
    val cardShape: Shape,
    val cardColor: Color,
    val onCard: Color,
    val cardAlpha: Float,
    val iconShape: Shape,
    val buttonShape: Shape,
    val radius: Dp,
    val animations: Boolean,
    val speed: Float,
)

val LocalTf = compositionLocalOf<TfStyle> { error("TfStyle не предоставлен") }

fun contrastOn(c: Color): Color = if (c.luminance() > 0.5f) Color(0xFF1C1B1F) else Color(0xFFE6E1E5)

/** Главный цвет обоев (ARGB) или null, если телефон его не отдаёт. */
fun wallpaperSeed(ctx: Context): Int? {
    if (Build.VERSION.SDK_INT < 27) return null
    return runCatching {
        val wc = WallpaperManager.getInstance(ctx.applicationContext)
            .getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return@runCatching null
        val all = listOfNotNull(wc.primaryColor, wc.secondaryColor, wc.tertiaryColor).map { it.toArgb() }
        all.firstOrNull { saturation(it) >= 0.15f } ?: all.firstOrNull()
    }.getOrNull()
}

private fun saturation(c: Int): Float = FloatArray(3).also { android.graphics.Color.colorToHSV(c, it) }[1]

/** Единая сборка цветовой схемы — используется и приложением, и виджетами. */
fun buildScheme(ctx: Context, s: AppSettings, dark: Boolean): ColorScheme {
    // Динамический цвет строим сами из обоев: многие прошивки не обновляют системную палитру
    val wall = if (s.dynamicColor) wallpaperSeed(ctx) else null
    var cs = when {
        wall != null -> schemeFromSeed(wall, dark, if (saturation(wall) < 0.08f) PaletteKind.NEUTRAL else s.palette)
        s.dynamicColor && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        else -> schemeFromSeed(s.seedColor, dark, s.palette)
    }
    if (dark && s.amoled) {
        cs = cs.copy(
            background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0A), surfaceContainer = Color(0xFF121212),
            surfaceContainerHigh = Color(0xFF1A1A1A), surfaceContainerHighest = Color(0xFF232323),
        )
    }
    if (s.backgroundColor != 0) {
        val bg = Color(s.backgroundColor)
        val on = contrastOn(bg)
        cs = cs.copy(background = bg, surface = bg, onBackground = on, onSurface = on)
    }
    return cs
}

@Composable
private fun ColorScheme.animated(): ColorScheme {
    val spec = tween<Color>(450)
    val now = ArrayList<Color>(32)
    @Composable fun a(c: Color) = animateColorAsState(c, spec, label = "scheme").value.also { now.add(it) }
    val next = copy(
        primary = a(primary), onPrimary = a(onPrimary),
        primaryContainer = a(primaryContainer), onPrimaryContainer = a(onPrimaryContainer),
        secondary = a(secondary), onSecondary = a(onSecondary),
        secondaryContainer = a(secondaryContainer), onSecondaryContainer = a(onSecondaryContainer),
        tertiary = a(tertiary), onTertiary = a(onTertiary),
        tertiaryContainer = a(tertiaryContainer), onTertiaryContainer = a(onTertiaryContainer),
        background = a(background), onBackground = a(onBackground),
        surface = a(surface), onSurface = a(onSurface),
        surfaceVariant = a(surfaceVariant), onSurfaceVariant = a(onSurfaceVariant),
        outline = a(outline), outlineVariant = a(outlineVariant),
        surfaceContainerLowest = a(surfaceContainerLowest), surfaceContainerLow = a(surfaceContainerLow),
        surfaceContainer = a(surfaceContainer), surfaceContainerHigh = a(surfaceContainerHigh),
        surfaceContainerHighest = a(surfaceContainerHighest),
        error = a(error), errorContainer = a(errorContainer),
        onErrorContainer = a(onErrorContainer),
    )
    // Новый объект схемы только когда цвета реально изменились, иначе перерисовывается всё приложение
    return remember(this, now) { next }
}

private val TfTypography = Typography().let {
    it.copy(
        displayLarge = it.displayLarge.copy(fontWeight = FontWeight.Bold),
        displayMedium = it.displayMedium.copy(fontWeight = FontWeight.Bold),
        displaySmall = it.displaySmall.copy(fontWeight = FontWeight.Bold),
        headlineLarge = it.headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = it.headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = it.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = it.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = it.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun TimeFlowTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val s by SettingsStore.get(ctx).state.collectAsState()
    TimeFlowTheme(s, content)
}

@Composable
fun TimeFlowTheme(s: AppSettings, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val sysDark = isSystemInDarkTheme()
    val dark = if (s.backgroundColor != 0) Color(s.backgroundColor).luminance() < 0.4f
    else when (s.themeMode) { ThemeMode.SYSTEM -> sysDark; ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    // Обои поменяли, пока приложение открыто или в фоне — пересобираем палитру
    var wallpaper by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val wm = WallpaperManager.getInstance(ctx.applicationContext)
        val listener = if (Build.VERSION.SDK_INT >= 27) {
            WallpaperManager.OnColorsChangedListener { _, _ -> wallpaper++ }
                .also { wm.addOnColorsChangedListener(it, Handler(Looper.getMainLooper())) }
        } else null
        // Не все прошивки присылают событие — перечитываем обои и при возврате в приложение
        val owner = ctx as? LifecycleOwner
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) wallpaper++ }
        owner?.lifecycle?.addObserver(observer)
        onDispose {
            owner?.lifecycle?.removeObserver(observer)
            if (Build.VERSION.SDK_INT >= 27 && listener != null) wm.removeOnColorsChangedListener(listener)
        }
    }
    val target = remember(s.dynamicColor, s.seedColor, s.palette, s.amoled, s.backgroundColor, dark, wallpaper) {
        buildScheme(ctx, s, dark)
    }
    val scheme = target.animated()
    val cardBase = if (s.cardColor != 0) Color(s.cardColor) else scheme.surfaceContainer
    val cardColor by animateColorAsState(cardBase, tween(450), label = "card")
    val onCard = if (s.cardColor != 0) contrastOn(Color(s.cardColor)) else scheme.onSurface
    val r = s.cornerRadius.dp
    val style = TfStyle(
        settings = s, dark = dark,
        cardShape = cardShapeOf(s.cardShape, r),
        cardColor = cardColor, onCard = onCard, cardAlpha = s.cardAlpha,
        iconShape = iconShapeOf(s.iconShape),
        buttonShape = buttonShapeOf(s.buttonShape),
        radius = r, animations = s.animations, speed = s.animSpeed,
    )
    CompositionLocalProvider(LocalTf provides style) {
        MaterialTheme(
            colorScheme = scheme,
            typography = TfTypography,
            shapes = remember(r) {
                Shapes(
                    extraSmall = RoundedCornerShape(r * 0.25f), small = RoundedCornerShape(r * 0.5f),
                    medium = RoundedCornerShape(r * 0.75f), large = RoundedCornerShape(r), extraLarge = RoundedCornerShape(r * 1.4f),
                )
            },
            content = content,
        )
    }
}
