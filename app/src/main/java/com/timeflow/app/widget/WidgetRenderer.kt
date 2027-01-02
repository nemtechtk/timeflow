package com.timeflow.app.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.timeflow.app.data.CardShapeStyle
import com.timeflow.app.data.IconShapeStyle
import com.timeflow.app.data.SettingsStore
import com.timeflow.app.ui.Polys
import com.timeflow.app.ui.ShapeSpec
import com.timeflow.app.ui.drawTik
import com.timeflow.app.data.Tik
import com.timeflow.app.data.TikMood
import com.timeflow.app.ui.buildScheme
import com.timeflow.app.ui.plural
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

class WPalette(
    val bg: Int, val bgTo: Int?, val text: Int, val text2: Int, val accent: Int,
    val chip: Int, val outline: Boolean, val good: Int, val bad: Int, val decor: Boolean,
) {
    companion object {
        fun of(ctx: Context, cfg: WidgetConfig): WPalette {
            val s = SettingsStore.read(ctx)
            val sysDark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val dark = when (cfg.theme) { WTheme.AUTO -> sysDark; WTheme.LIGHT -> false; WTheme.DARK -> true }
            val cs = buildScheme(ctx, s, dark)
            var bg: Int; var to: Int? = null; var text: Int; var accent: Int; var outline = false
            when (cfg.style) {
                WStyle.FILLED -> { bg = cs.surfaceContainerHigh.toArgb(); text = cs.onSurface.toArgb(); accent = cs.primary.toArgb() }
                WStyle.TONAL -> { bg = cs.primaryContainer.toArgb(); text = cs.onPrimaryContainer.toArgb(); accent = cs.primary.toArgb() }
                WStyle.BOLD -> { bg = cs.primary.toArgb(); text = cs.onPrimary.toArgb(); accent = cs.onPrimary.toArgb() }
                WStyle.OUTLINE -> { bg = cs.surface.toArgb(); text = cs.onSurface.toArgb(); accent = cs.primary.toArgb(); outline = true }
                WStyle.GRADIENT -> { bg = cs.primaryContainer.toArgb(); to = cs.tertiaryContainer.toArgb(); text = cs.onPrimaryContainer.toArgb(); accent = cs.primary.toArgb() }
            }
            if (cfg.bg != 0) {
                bg = cfg.bg; to = null
                text = if (ColorUtils.calculateLuminance(cfg.bg) > 0.5) 0xFF1C1B1F.toInt() else 0xFFE6E1E5.toInt()
                if (cfg.style == WStyle.BOLD) accent = text
            }
            if (cfg.accent != 0) accent = cfg.accent
            return WPalette(
                bg, to, text, ColorUtils.setAlphaComponent(text, 175), accent,
                ColorUtils.setAlphaComponent(text, 30), outline,
                if (dark) 0xFF7FD99A.toInt() else 0xFF1B7F3A.toInt(),
                if (dark) 0xFFFFB4AB.toInt() else 0xFFBA1A1A.toInt(),
                cfg.style == WStyle.BOLD || cfg.style == WStyle.TONAL || cfg.style == WStyle.GRADIENT,
            )
        }
    }
}

object WidgetRenderer {
    private val RU = Locale("ru")

    fun render(ctx: Context, kind: WidgetKind, cfg: WidgetConfig, wDp: Float, hDp: Float, d: WidgetData): Bitmap {
        val density = ctx.resources.displayMetrics.density
        val scale = min(density, sqrt(650_000f / (wDp * hDp)))
        val bw = (wDp * scale).roundToInt().coerceAtLeast(2)
        val bh = (hDp * scale).roundToInt().coerceAtLeast(2)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(bw / wDp, bh / hDp)
        val p = WPalette.of(ctx, cfg)
        val iconShape = SettingsStore.read(ctx).iconShape
        drawBackground(c, wDp, hDp, cfg, p, iconShape)
        if (!d.access) {
            val tp = paint(p.text, 12f, false, Paint.Align.CENTER)
            c.drawText("Откройте TimeFlow и", wDp / 2, hDp / 2 - 4, tp)
            c.drawText("выдайте доступ к статистике", wDp / 2, hDp / 2 + 12, tp)
            return bmp
        }
        when (kind) {
            WidgetKind.TIME -> drawTime(c, wDp, hDp, p, d)
            WidgetKind.DAY -> drawDay(c, wDp, hDp, p, d)
            WidgetKind.TOP -> drawTop(c, wDp, hDp, p, d, iconShape)
            WidgetKind.TIK -> drawTikWidget(ctx, c, wDp, hDp, p, d)
            WidgetKind.CHART -> drawChart(c, wDp, hDp, cfg, p, d)
        }
        return bmp
    }

    // ------------------------------------------------------------ вспомогательное
    private fun paint(color: Int, size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = size; textAlign = align
            typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

    private fun fit(text: String, maxW: Float, start: Float, bold: Boolean): Float {
        var s = start
        val p = paint(0, s, bold)
        while (s > 8f) { p.textSize = s; if (p.measureText(text) <= maxW) break; s -= 0.5f }
        return s
    }

    private fun ellipsize(text: String, p: Paint, maxW: Float): String =
        TextUtils.ellipsize(text, TextPaint(p), maxW, TextUtils.TruncateAt.END).toString()

    fun fmt(ms: Long): String {
        val m = (ms / 60_000L).toInt()
        val h = m / 60
        return if (h > 0) "$h ч ${m % 60} м" else "$m мин"
    }

    private fun squircle(p: Path, x: Float, y: Float, w: Float, h: Float, n: Float) {
        val e = 2.0 / n
        for (i in 0..96) {
            val t = i / 96.0 * 2 * PI
            val c = cos(t); val s = sin(t)
            val px = (x + w / 2 + w / 2 * sign(c) * abs(c).pow(e)).toFloat()
            val py = (y + h / 2 + h / 2 * sign(s) * abs(s).pow(e)).toFloat()
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        p.close()
    }

    private fun shapePath(style: CardShapeStyle, w: Float, h: Float, r: Float): Path {
        val p = Path()
        when (style) {
            CardShapeStyle.SQUIRCLE -> {
                val k = minOf(minOf(r, ShapeSpec.MAX_CORNER) * 1.35f, w / 2f, h / 2f)
                val c = k * 0.08f
                p.moveTo(k, 0f); p.lineTo(w - k, 0f)
                p.cubicTo(w - c, 0f, w, c, w, k); p.lineTo(w, h - k)
                p.cubicTo(w, h - c, w - c, h, w - k, h); p.lineTo(k, h)
                p.cubicTo(c, h, 0f, h - c, 0f, h - k); p.lineTo(0f, k)
                p.cubicTo(0f, c, c, 0f, k, 0f)
                p.close()
            }
            else -> {
                val m = ShapeSpec.corners(style)!!
                p.addRoundRect(RectF(0f, 0f, w, h), floatArrayOf(
                    minOf(r * m[0], ShapeSpec.MAX_CORNER), minOf(r * m[0], ShapeSpec.MAX_CORNER), minOf(r * m[1], ShapeSpec.MAX_CORNER), minOf(r * m[1], ShapeSpec.MAX_CORNER), minOf(r * m[2], ShapeSpec.MAX_CORNER), minOf(r * m[2], ShapeSpec.MAX_CORNER), minOf(r * m[3], ShapeSpec.MAX_CORNER), minOf(r * m[3], ShapeSpec.MAX_CORNER)
                ), Path.Direction.CW)
            }
        }
        return p
    }

    private fun iconPath(style: IconShapeStyle, x: Float, y: Float, size: Float): Path {
        val p = Path()
        when (style) {
            IconShapeStyle.CIRCLE -> p.addCircle(x + size / 2, y + size / 2, size / 2, Path.Direction.CW)
            IconShapeStyle.SQUIRCLE -> squircle(p, x, y, size, size, 4f)
            else -> {
                var first = true
                for (cb in Polys.of(style)!!.cubics) {
                    if (first) { p.moveTo(x + cb.anchor0X * size, y + cb.anchor0Y * size); first = false }
                    p.cubicTo(
                        x + cb.control0X * size, y + cb.control0Y * size,
                        x + cb.control1X * size, y + cb.control1Y * size,
                        x + cb.anchor1X * size, y + cb.anchor1Y * size,
                    )
                }
                p.close()
            }
        }
        return p
    }

    private fun drawBackground(c: Canvas, w: Float, h: Float, cfg: WidgetConfig, p: WPalette, iconShape: IconShapeStyle) {
        val path = shapePath(cfg.shape, w, h, cfg.radius.toFloat())
        val a = (cfg.opacity * 2.55f).roundToInt().coerceIn(0, 255)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = p.bg
            if (p.bgTo != null) shader = LinearGradient(0f, 0f, w, h, p.bg, p.bgTo, Shader.TileMode.CLAMP)
            alpha = if (p.outline) (a * 0.35f).roundToInt() else a
        }
        c.drawPath(path, fill)
        c.save()
        c.clipPath(path)
        if (p.decor) {
            val s = min(w, h) * 0.95f
            val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.accent; alpha = (26 * cfg.opacity / 100f).roundToInt() }
            c.drawPath(iconPath(if (iconShape == IconShapeStyle.CIRCLE) IconShapeStyle.COOKIE else iconShape, w - s * 0.62f, -s * 0.38f, s), dp)
        }
        if (p.outline) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f; color = p.accent }
            c.drawPath(path, sp)
        }
        c.restore()
    }

    private fun wavy(cx: Float, cy: Float, r0: Float, amp: Float, waves: Int, sweep: Float): Path {
        val path = Path()
        var d = 0f
        var first = true
        while (d <= sweep + 0.01f) {
            val ang = Math.toRadians((-90f + d).toDouble())
            val r = r0 + amp * sin(waves * Math.toRadians(d.toDouble()))
            val x = (cx + r * cos(ang)).toFloat(); val y = (cy + r * sin(ang)).toFloat()
            if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
            d += 2f
        }
        return path
    }

    private fun wavyBar(c: Canvas, x0: Float, x1: Float, y: Float, progress: Float, color: Int, track: Int, sw: Float) {
        fun line(end: Float): Path {
            val path = Path()
            var x = x0
            path.moveTo(x, y + 2f * sin(x / 18f * 2 * PI).toFloat())
            while (x < end) { x = min(x + 3f, end); path.lineTo(x, y + 2f * sin(x / 18f * 2 * PI).toFloat()) }
            return path
        }
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; this.color = track }
        c.drawPath(line(x1), tp)
        val pr = progress.coerceIn(0f, 1f)
        if (pr > 0.01f) { tp.color = color; c.drawPath(line(x0 + (x1 - x0) * pr), tp) }
    }

    private fun chip(c: Canvas, text: String, x: Float, y: Float, p: WPalette, size: Float = 11f, fg: Int = p.text, bgc: Int = p.chip): Float {
        val tp = paint(fg, size, true)
        val tw = tp.measureText(text)
        val rect = RectF(x, y, x + tw + 16f, y + size + 11f)
        c.drawRoundRect(rect, rect.height() / 2, rect.height() / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgc })
        c.drawText(text, x + 8f, y + size + 3f, tp)
        return rect.width()
    }

    private fun deltaPct(d: WidgetData): Int? =
        if (d.ySoFar >= 600_000L) ((d.todayMs - d.ySoFar) * 100.0 / d.ySoFar).roundToInt() else null

    private fun deltaChip(c: Canvas, d: WidgetData, rightX: Float, y: Float, p: WPalette) {
        val pct = deltaPct(d) ?: return
        val txt = (if (pct > 0) "+" else if (pct < 0) "−" else "") + abs(pct) + "%"
        val tp = paint(0, 11f, true)
        val wd = tp.measureText(txt) + 16f
        val good = pct <= 0
        chip(c, txt, rightX - wd, y, p, 11f, if (good) p.good else p.bad, ColorUtils.setAlphaComponent(if (good) p.good else p.bad, 40))
    }

    // ------------------------------------------------------------ виджеты
    private fun drawTikWidget(ctx: Context, c: Canvas, w: Float, h: Float, p: WPalette, d: WidgetData) {
        val mood = Tik.mood(ctx, d.todayMs, d.goalMs)
        val red = when (mood) { TikMood.FURIOUS -> 150; TikMood.ANGRY -> 80; else -> 0 }
        if (red > 0) c.drawRoundRect(RectF(4f, 4f, w - 4, h - 4), 22f, 22f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(0xFFE53935.toInt(), red) })
        val size = min(w - 12, h - 34).coerceAtLeast(30f)
        c.save()
        c.translate((w - size) / 2, 6f)
        drawTik(c, size, mood, Tik.hat(ctx), if (red > 0) p.bad else p.accent, if (mood == TikMood.FURIOUS) 0.02f else 0.25f)
        c.restore()
        val text = when (mood) {
            TikMood.ANGRY -> "Хватит!"
            TikMood.FURIOUS -> "Я В ЯРОСТИ!"
            else -> fmt(d.todayMs)
        }
        val s = fit(text, w - 16, 15f, true)
        c.drawText(text, w / 2, h - 11, paint(p.text, s, true, Paint.Align.CENTER))
    }

    private fun drawTime(c: Canvas, w: Float, h: Float, p: WPalette, d: WidgetData) {
        val wide = w >= h * 1.45f
        val pad = 12f
        val ring = if (wide) h - 2 * pad else min(w, h) - 2 * pad
        val cx = if (wide) pad + ring / 2 else w / 2
        val cy = h / 2
        val sw = (ring * 0.1f).coerceIn(6f, 11f)
        val r0 = ring / 2 - sw / 2 - 2.5f
        val over = d.todayMs > d.goalMs
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = ColorUtils.setAlphaComponent(p.text, 38) }
        c.drawPath(wavy(cx, cy, r0, 2.2f, 12, 360f), sp)
        val prog = if (d.goalMs > 0) (d.todayMs.toFloat() / d.goalMs).coerceIn(0f, 1f) else 0f
        sp.color = if (over) p.bad else p.accent
        if (prog > 0.01f) c.drawPath(wavy(cx, cy, r0, 2.2f, 12, 360f * prog), sp)

        val txt = fmt(d.todayMs)
        val inner = ring - sw * 2 - 12
        val size = fit(txt, inner, 24f, true)
        c.drawText(txt, cx, cy + size * 0.2f, paint(p.text, size, true, Paint.Align.CENTER))
        c.drawText("сегодня", cx, cy + size * 0.2f + 13f, paint(p.text2, 10.5f, false, Paint.Align.CENTER))

        if (wide) {
            val x = pad + ring + 16
            c.drawText("Экранное время", x, h / 2 - 14, paint(p.text2, 12f))
            c.drawText("Цель ${fmt(d.goalMs)}", x, h / 2 + 4, paint(p.text, 14f, true))
            deltaChip(c, d, x + 78f, h / 2 + 14, p)
        }
    }

    private fun drawDay(c: Canvas, w: Float, h: Float, p: WPalette, d: WidgetData) {
        val pad = 14f
        c.drawText("Сегодня", pad, pad + 11, paint(p.text2, 12f))
        deltaChip(c, d, w - pad, pad - 2, p)
        val compact = h < 100f
        val big = min(34f, h * 0.29f)
        val bigY = pad + 14 + big
        c.drawText(fmt(d.todayMs), pad, bigY, paint(p.text, fit(fmt(d.todayMs), w * 0.6f, big, true), true))
        val goalTxt = "из ${fmt(d.goalMs)}"
        c.drawText(goalTxt, w - pad, bigY, paint(p.text2, 12f, false, Paint.Align.RIGHT))
        val barY = bigY + 14
        val over = d.todayMs > d.goalMs
        wavyBar(c, pad + 3, w - pad - 3, barY, if (d.goalMs > 0) d.todayMs.toFloat() / d.goalMs else 0f,
            if (over) p.bad else p.accent, ColorUtils.setAlphaComponent(p.text, 38), 5f)
        if (!compact) {
            var x = pad
            val y = h - pad - 22
            x += chip(c, "${d.launches} ${plural(d.launches, "запуск", "запуска", "запусков")}", x, y, p) + 6
            chip(c, "${d.unlocks} разблок.", x, y, p)
        } else {
            c.drawText("${d.launches} ${plural(d.launches, "запуск", "запуска", "запусков")} · ${d.unlocks} разблок.", pad, h - pad + 1, paint(p.text2, 11f))
        }
    }

    private fun drawTop(c: Canvas, w: Float, h: Float, p: WPalette, d: WidgetData, iconShape: IconShapeStyle) {
        val pad = 14f
        c.drawText("Топ приложений", pad, pad + 12, paint(p.text, 13f, true))
        c.drawText(fmt(d.todayMs), w - pad, pad + 12, paint(p.text2, 12f, false, Paint.Align.RIGHT))
        val y0 = pad + 24
        val rowH = 31f
        val n = min(min(d.apps.size, 6), ((h - y0 - pad + 4) / rowH).toInt()).coerceAtLeast(0)
        if (d.apps.isEmpty()) {
            c.drawText("Пока нет данных за сегодня", pad, y0 + 22, paint(p.text2, 12f))
            return
        }
        val maxT = d.apps.first().timeMs.toFloat()
        for (i in 0 until n) {
            val a = d.apps[i]
            val y = y0 + i * rowH
            val isz = 24f
            val ip = iconPath(iconShape, pad, y + 2, isz)
            val bmp = d.icons[a.pkg]
            c.save(); c.clipPath(ip)
            if (bmp != null) c.drawBitmap(bmp, null, RectF(pad, y + 2, pad + isz, y + 2 + isz), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            else c.drawPath(ip, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.chip })
            c.restore()
            val tx = pad + isz + 8
            val timeTxt = fmt(a.timeMs)
            val tpt = paint(p.text, 12f, true, Paint.Align.RIGHT)
            val tw = tpt.measureText(timeTxt)
            c.drawText(timeTxt, w - pad, y + 13, tpt)
            val np = paint(p.text, 12f)
            c.drawText(ellipsize(a.label, np, w - tx - pad - tw - 8), tx, y + 13, np)
            val bw = w - tx - pad
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.chip }
            c.drawRoundRect(RectF(tx, y + 19, tx + bw, y + 22.5f), 2f, 2f, bp)
            bp.color = p.accent
            c.drawRoundRect(RectF(tx, y + 19, tx + bw * (a.timeMs / maxT), y + 22.5f), 2f, 2f, bp)
        }
    }

    private fun drawChart(c: Canvas, w: Float, h: Float, cfg: WidgetConfig, p: WPalette, d: WidgetData) {
        val pad = 14f
        val hours = cfg.chart == ChartMode.HOURS
        val values: List<Long> = if (hours) d.hourly.toList() else d.weekTotals
        val title = if (hours) "Сегодня по часам" else "Последние 7 дней"
        c.drawText(title, pad, pad + 11, paint(p.text2, 12f))
        val headline = if (hours) fmt(d.todayMs) else "≈ " + fmt(if (values.isEmpty()) 0L else values.sum() / max(values.count { it > 0 }, 1))
        c.drawText(headline, pad, pad + 11 + 24, paint(p.text, 22f, true))
        if (!hours) c.drawText("в день", pad + paint(p.text, 22f, true).measureText(headline) + 6, pad + 11 + 24, paint(p.text2, 12f))
        val top = pad + 11 + 24 + 12
        val bottom = h - pad - 12
        val n = values.size
        if (n == 0 || bottom - top < 10) return
        val goal = if (!hours) d.goalMs else 0L
        val mx = max(max(values.maxOrNull() ?: 0L, goal), 60_000L).toFloat() * 1.05f
        val slot = (w - 2 * pad) / n
        val bwid = slot * (if (hours) 0.6f else 0.55f)
        val ch = bottom - top
        val nowH = java.time.LocalTime.now().hour
        val bp = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until n) {
            val x = pad + i * slot + (slot - bwid) / 2
            bp.color = ColorUtils.setAlphaComponent(p.text, 22)
            c.drawRoundRect(RectF(x, top, x + bwid, bottom), bwid / 2, bwid / 2, bp)
            val v = values[i]
            if (v > 0) {
                val bh = max(v / mx * ch, bwid)
                val cur = if (hours) i == nowH else i == n - 1
                bp.color = if (cur) p.accent else ColorUtils.setAlphaComponent(p.accent, 120)
                c.drawRoundRect(RectF(x, bottom - bh, x + bwid, bottom), bwid / 2, bwid / 2, bp)
            }
        }
        if (goal > 0 && goal < mx) {
            val gy = bottom - goal / mx * ch
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = p.text2; pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f) }
            c.drawLine(pad, gy, w - pad, gy, gp)
        }
        val lp = paint(p.text2, 9.5f, false, Paint.Align.CENTER)
        for (i in 0 until n) {
            val label = if (hours) { if (i % 6 == 0) i.toString() else null } else {
                val dow: DayOfWeek = Instant.ofEpochMilli(d.weekStarts[i]).atZone(ZoneId.systemDefault()).dayOfWeek
                dow.getDisplayName(TextStyle.SHORT, RU).replaceFirstChar { it.uppercase() }
            }
            if (label != null) c.drawText(label, pad + (i + 0.5f) * slot, h - pad + 1, lp)
        }
    }
}
