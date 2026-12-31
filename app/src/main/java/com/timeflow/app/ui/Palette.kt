package com.timeflow.app.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.timeflow.app.data.PaletteKind
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Генератор тональных палитр в пространстве OKLCH (аналог HCT из Material You):
 * тон 0..100 ≈ светлота L*, цветность подгоняется под гамут sRGB.
 */
private fun toLinear(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
private fun toSrgb(c: Double) = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055

private class Lch(val l: Double, val c: Double, val h: Double)

private fun argbToLch(argb: Int): Lch {
    val r = toLinear(((argb shr 16) and 0xFF) / 255.0)
    val g = toLinear(((argb shr 8) and 0xFF) / 255.0)
    val b = toLinear((argb and 0xFF) / 255.0)
    val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    val L = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
    val a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
    val bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
    var h = Math.toDegrees(atan2(bb, a))
    if (h < 0) h += 360.0
    return Lch(L, hypot(a, bb), h)
}

/** Возвращает sRGB [0..1] или null, если цвет вне гамута. */
private fun lchToSrgb(L: Double, C: Double, hDeg: Double): DoubleArray? {
    val hr = Math.toRadians(hDeg)
    val a = C * cos(hr)
    val b = C * sin(hr)
    val l = (L + 0.3963377774 * a + 0.2158037573 * b).pow(3)
    val m = (L - 0.1055613458 * a - 0.0638541728 * b).pow(3)
    val s = (L - 0.0894841775 * a - 1.2914855480 * b).pow(3)
    val r = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
    val g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
    val bl = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
    val eps = 0.0005
    if (r < -eps || r > 1 + eps || g < -eps || g > 1 + eps || bl < -eps || bl > 1 + eps) return null
    return doubleArrayOf(
        toSrgb(r.coerceIn(0.0, 1.0)), toSrgb(g.coerceIn(0.0, 1.0)), toSrgb(bl.coerceIn(0.0, 1.0))
    )
}

class TonalPalette(private val hue: Double, private val chroma: Double) {
    private val cache = HashMap<Int, Color>()
    fun tone(t: Int): Color = cache.getOrPut(t) {
        if (t <= 0) return@getOrPut Color.Black
        if (t >= 100) return@getOrPut Color.White
        // тон → светлота OKLab (для серого L = cbrt(Y))
        val tt = t.toDouble()
        val y = if (tt > 8.0) ((tt + 16.0) / 116.0).pow(3) else tt / 903.3
        val L = cbrt(y)
        var rgb = lchToSrgb(L, chroma, hue)
        if (rgb == null) {
            var lo = 0.0
            var hi = chroma
            repeat(18) {
                val mid = (lo + hi) / 2
                if (lchToSrgb(L, mid, hue) != null) lo = mid else hi = mid
            }
            rgb = lchToSrgb(L, lo, hue) ?: doubleArrayOf(L, L, L)
        }
        Color(rgb[0].toFloat(), rgb[1].toFloat(), rgb[2].toFloat())
    }
}

fun schemeFromSeed(seedArgb: Int, dark: Boolean, kind: PaletteKind): ColorScheme {
    val seed = argbToLch(seedArgb)
    val h = seed.h
    val primary: TonalPalette
    val secondary: TonalPalette
    val tertiary: TonalPalette
    val neutral: TonalPalette
    val neutralVariant: TonalPalette
    when (kind) {
        PaletteKind.TONAL_SPOT -> {
            primary = TonalPalette(h, 0.105); secondary = TonalPalette(h, 0.045)
            tertiary = TonalPalette((h + 60) % 360, 0.065)
            neutral = TonalPalette(h, 0.012); neutralVariant = TonalPalette(h, 0.02)
        }
        PaletteKind.VIBRANT -> {
            primary = TonalPalette(h, maxOf(seed.c, 0.2)); secondary = TonalPalette((h + 18) % 360, 0.075)
            tertiary = TonalPalette((h + 55) % 360, 0.1)
            neutral = TonalPalette(h, 0.014); neutralVariant = TonalPalette(h, 0.025)
        }
        PaletteKind.EXPRESSIVE -> {
            primary = TonalPalette((h + 240) % 360, 0.11); secondary = TonalPalette((h + 15) % 360, 0.065)
            tertiary = TonalPalette((h + 60) % 360, 0.11)
            neutral = TonalPalette((h + 15) % 360, 0.016); neutralVariant = TonalPalette((h + 15) % 360, 0.026)
        }
        PaletteKind.RAINBOW -> {
            primary = TonalPalette(h, 0.13); secondary = TonalPalette(h, 0.045)
            tertiary = TonalPalette((h + 60) % 360, 0.065)
            neutral = TonalPalette(h, 0.0); neutralVariant = TonalPalette(h, 0.0)
        }
        PaletteKind.FRUIT_SALAD -> {
            primary = TonalPalette((h + 310) % 360, 0.13); secondary = TonalPalette((h + 310) % 360, 0.1)
            tertiary = TonalPalette(h, 0.1)
            neutral = TonalPalette(h, 0.01); neutralVariant = TonalPalette(h, 0.015)
        }
        PaletteKind.NEUTRAL -> {
            primary = TonalPalette(h, 0.03); secondary = TonalPalette(h, 0.02)
            tertiary = TonalPalette((h + 60) % 360, 0.04)
            neutral = TonalPalette(h, 0.004); neutralVariant = TonalPalette(h, 0.007)
        }
        PaletteKind.MONOCHROME -> {
            primary = TonalPalette(h, 0.0); secondary = TonalPalette(h, 0.0); tertiary = TonalPalette(h, 0.0)
            neutral = TonalPalette(h, 0.0); neutralVariant = TonalPalette(h, 0.0)
        }
    }
    val error = TonalPalette(25.0, 0.19)

    return if (!dark) lightColorScheme(
        primary = primary.tone(40), onPrimary = primary.tone(100),
        primaryContainer = primary.tone(90), onPrimaryContainer = primary.tone(10),
        inversePrimary = primary.tone(80),
        secondary = secondary.tone(40), onSecondary = secondary.tone(100),
        secondaryContainer = secondary.tone(90), onSecondaryContainer = secondary.tone(10),
        tertiary = tertiary.tone(40), onTertiary = tertiary.tone(100),
        tertiaryContainer = tertiary.tone(90), onTertiaryContainer = tertiary.tone(10),
        error = error.tone(40), onError = error.tone(100),
        errorContainer = error.tone(90), onErrorContainer = error.tone(10),
        background = neutral.tone(98), onBackground = neutral.tone(10),
        surface = neutral.tone(98), onSurface = neutral.tone(10),
        surfaceVariant = neutralVariant.tone(90), onSurfaceVariant = neutralVariant.tone(30),
        surfaceTint = primary.tone(40),
        inverseSurface = neutral.tone(20), inverseOnSurface = neutral.tone(95),
        outline = neutralVariant.tone(50), outlineVariant = neutralVariant.tone(80),
        scrim = Color.Black,
        surfaceBright = neutral.tone(98), surfaceDim = neutral.tone(87),
        surfaceContainerLowest = neutral.tone(100), surfaceContainerLow = neutral.tone(96),
        surfaceContainer = neutral.tone(94), surfaceContainerHigh = neutral.tone(92),
        surfaceContainerHighest = neutral.tone(90),
    ) else darkColorScheme(
        primary = primary.tone(80), onPrimary = primary.tone(20),
        primaryContainer = primary.tone(30), onPrimaryContainer = primary.tone(90),
        inversePrimary = primary.tone(40),
        secondary = secondary.tone(80), onSecondary = secondary.tone(20),
        secondaryContainer = secondary.tone(30), onSecondaryContainer = secondary.tone(90),
        tertiary = tertiary.tone(80), onTertiary = tertiary.tone(20),
        tertiaryContainer = tertiary.tone(30), onTertiaryContainer = tertiary.tone(90),
        error = error.tone(80), onError = error.tone(20),
        errorContainer = error.tone(30), onErrorContainer = error.tone(90),
        background = neutral.tone(6), onBackground = neutral.tone(90),
        surface = neutral.tone(6), onSurface = neutral.tone(90),
        surfaceVariant = neutralVariant.tone(30), onSurfaceVariant = neutralVariant.tone(80),
        surfaceTint = primary.tone(80),
        inverseSurface = neutral.tone(90), inverseOnSurface = neutral.tone(20),
        outline = neutralVariant.tone(60), outlineVariant = neutralVariant.tone(30),
        scrim = Color.Black,
        surfaceBright = neutral.tone(24), surfaceDim = neutral.tone(6),
        surfaceContainerLowest = neutral.tone(4), surfaceContainerLow = neutral.tone(10),
        surfaceContainer = neutral.tone(12), surfaceContainerHigh = neutral.tone(17),
        surfaceContainerHighest = neutral.tone(22),
    )
}
