package com.timeflow.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp

private fun hsvColor(h: Float, s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
private fun hexOf(c: Int) = "%06X".format(c and 0xFFFFFF)

/** «RRGGBB» или «RGB», с «#» или без; иначе null. */
private fun parseHex(text: String): Int? {
    var t = text.trim().removePrefix("#")
    if (t.length == 3) t = t.map { "$it$it" }.joinToString("")
    if (t.length != 6 || t.any { it.digitToIntOrNull(16) == null }) return null
    return 0xFF000000.toInt() or t.toInt(16)
}

/** Касание и перетаскивание: координаты в долях 0..1. */
private fun Modifier.pick(onPick: (Float, Float) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        fun send(o: Offset) = onPick((o.x / size.width).coerceIn(0f, 1f), (o.y / size.height).coerceIn(0f, 1f))
        val down = awaitFirstDown()
        down.consume()
        send(down.position)
        drag(down.id) { it.consume(); send(it.position) }
    }
}

@Composable
fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onDone: (Int) -> Unit) {
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var h by remember { mutableFloatStateOf(start[0]) }
    var s by remember { mutableFloatStateOf(start[1]) }
    var v by remember { mutableFloatStateOf(start[2]) }
    var color by remember { mutableIntStateOf(initial or 0xFF000000.toInt()) }
    var hex by remember { mutableStateOf(hexOf(initial)) }

    fun fromPicker() { color = hsvColor(h, s, v); hex = hexOf(color) }
    fun fromHex(text: String) {
        hex = text.removePrefix("#").uppercase().take(6)
        parseHex(hex)?.let { c ->
            val a = FloatArray(3).also { android.graphics.Color.colorToHSV(c, it) }
            h = a[0]; s = a[1]; v = a[2]; color = c
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerHigh,
        title = { Text("Свой цвет") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // насыщенность — по горизонтали, яркость — по вертикали
                Canvas(
                    Modifier.fillMaxWidth().height(170.dp).clip(st.buttonShapeSoft())
                        .pick { x, y -> s = x; v = 1f - y; fromPicker() }
                ) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color(hsvColor(h, 1f, 1f)))))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val p = Offset(s * size.width, (1f - v) * size.height)
                    drawCircle(Color.Black, 11.dp.toPx(), p, style = Stroke(1.dp.toPx()))
                    drawCircle(Color.White, 9.dp.toPx(), p, style = Stroke(3.dp.toPx()))
                }
                // оттенок
                Canvas(Modifier.fillMaxWidth().height(30.dp).pick { x, _ -> h = x * 359.9f; fromPicker() }) {
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(Brush.horizontalGradient(List(7) { Color(hsvColor(it * 60f % 360f, 1f, 1f)) }), cornerRadius = r)
                    val rad = size.height / 2
                    val p = Offset((h / 360f * size.width).coerceIn(rad, size.width - rad), rad)
                    drawCircle(Color(hsvColor(h, 1f, 1f)), rad - 3.dp.toPx(), p)
                    drawCircle(Color.White, rad - 2.dp.toPx(), p, style = Stroke(3.dp.toPx()))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(st.iconShape).background(Color(color)))
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = hex, onValueChange = ::fromHex, singleLine = true,
                        label = { Text("HEX") }, prefix = { Text("#") },
                        isError = parseHex(hex) == null,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = { TfButton("Готово", { onDone(color) }, enabled = parseHex(hex) != null) },
        dismissButton = { TfButton("Отмена", onDismiss, tonal = true) },
    )
}

/** Для крупного поля «таблетка» выглядела бы овалом, поэтому берём мягкие углы. */
private fun TfStyle.buttonShapeSoft() = androidx.compose.foundation.shape.RoundedCornerShape(radius.coerceAtMost(20.dp))
