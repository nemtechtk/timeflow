package com.timeflow.app.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import com.timeflow.app.data.ButtonShapeStyle
import com.timeflow.app.data.CardShapeStyle
import com.timeflow.app.data.IconShapeStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Полигоны в единичном квадрате [0,1]. */
object Polys {
    val cookie: RoundedPolygon by lazy {
        RoundedPolygon.star(9, radius = 0.5f, innerRadius = 0.42f, rounding = CornerRounding(0.15f), centerX = 0.5f, centerY = 0.5f)
    }
    val flower: RoundedPolygon by lazy {
        RoundedPolygon.star(8, radius = 0.5f, innerRadius = 0.38f, rounding = CornerRounding(0.17f), centerX = 0.5f, centerY = 0.5f)
    }
    val clover: RoundedPolygon by lazy {
        RoundedPolygon.star(4, radius = 0.5f, innerRadius = 0.34f, rounding = CornerRounding(0.17f), centerX = 0.5f, centerY = 0.5f)
    }
    val sunny: RoundedPolygon by lazy {
        RoundedPolygon.star(12, radius = 0.5f, innerRadius = 0.44f, rounding = CornerRounding(0.07f), centerX = 0.5f, centerY = 0.5f)
    }

    fun of(style: IconShapeStyle): RoundedPolygon? = when (style) {
        IconShapeStyle.COOKIE -> cookie
        IconShapeStyle.FLOWER -> flower
        IconShapeStyle.CLOVER -> clover
        IconShapeStyle.SUNNY -> sunny
        else -> null
    }
}

data class PolygonShape(private val polygon: RoundedPolygon) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = Path()
        var first = true
        for (c in polygon.cubics) {
            if (first) { p.moveTo(c.anchor0X * size.width, c.anchor0Y * size.height); first = false }
            p.cubicTo(
                c.control0X * size.width, c.control0Y * size.height,
                c.control1X * size.width, c.control1Y * size.height,
                c.anchor1X * size.width, c.anchor1Y * size.height
            )
        }
        p.close()
        return Outline.Generic(p)
    }
}

/** Суперэллипс: n = 2 — эллипс, 4 — «squircle», больше — квадратнее. */
data class SquircleShape(private val n: Float = 4f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = Path()
        val a = size.width / 2f
        val b = size.height / 2f
        val e = 2.0 / n
        val steps = 96
        for (i in 0..steps) {
            val t = i.toDouble() / steps * 2 * PI
            val c = cos(t)
            val s = sin(t)
            val x = (a + a * sign(c) * abs(c).pow(e)).toFloat()
            val y = (b + b * sign(s) * abs(s).pow(e)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return Outline.Generic(p)
    }
}

object ShapeSpec {
    /** Множители радиусов углов: TL, TR, BR, BL (общие для Compose и виджетов). */
    fun corners(style: CardShapeStyle): FloatArray? = when (style) {
        CardShapeStyle.ROUNDED -> floatArrayOf(1f, 1f, 1f, 1f)
        CardShapeStyle.ASYMMETRIC -> floatArrayOf(1.8f, 0.35f, 1f, 0.6f)
        CardShapeStyle.LEAF -> floatArrayOf(2f, 0.2f, 2f, 0.2f)
        else -> null
    }
    fun squircleExp(radius: Float): Float = 6f - radius / 48f * 3.5f
}

fun cardShapeOf(style: CardShapeStyle, r: Dp): Shape = when (style) {
    CardShapeStyle.SQUIRCLE -> SquircleShape(ShapeSpec.squircleExp(r.value))
    CardShapeStyle.CUT -> CutCornerShape(r * 0.8f)
    else -> {
        val c = ShapeSpec.corners(style)!!
        RoundedCornerShape(topStart = r * c[0], topEnd = r * c[1], bottomEnd = r * c[2], bottomStart = r * c[3])
    }
}

fun iconShapeOf(style: IconShapeStyle): Shape = when (style) {
    IconShapeStyle.CIRCLE -> CircleShape
    IconShapeStyle.SQUIRCLE -> SquircleShape(4f)
    else -> PolygonShape(Polys.of(style)!!)
}

fun buttonShapeOf(style: ButtonShapeStyle): Shape = when (style) {
    ButtonShapeStyle.PILL -> RoundedCornerShape(percent = 50)
    ButtonShapeStyle.ROUNDED -> RoundedCornerShape(16.dp)
    ButtonShapeStyle.CUT -> CutCornerShape(12.dp)
    ButtonShapeStyle.SQUARE -> RoundedCornerShape(6.dp)
}

/** Доля размера значка, которую может занимать содержимое, не выходя за края формы. */
fun iconContentScale(style: IconShapeStyle): Float = when (style) {
    IconShapeStyle.CIRCLE -> 0.74f
    IconShapeStyle.SQUIRCLE -> 0.8f
    IconShapeStyle.SUNNY -> 0.68f
    IconShapeStyle.COOKIE -> 0.66f
    IconShapeStyle.FLOWER -> 0.6f
    IconShapeStyle.CLOVER -> 0.58f
}
