package com.timeflow.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Нижняя панель: размер шрифта подбирается так, чтобы все подписи помещались целиком. */
@Composable
fun TfNavBar(items: List<Pair<String, ImageVector>>, selected: Int, onSelect: (Int) -> Unit) {
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold)
    Surface(color = cs.surfaceContainer, contentColor = cs.onSurface) {
        BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp)) {
            val itemPx = with(density) { (maxWidth / items.size - 4.dp).toPx() }
            val widest = items.maxOf { measurer.measure(it.first, style.copy(fontSize = 12.sp)).size.width }
            val size = (12f * minOf(1f, itemPx / widest)).sp
            Row(Modifier.fillMaxWidth()) {
                items.forEachIndexed { i, (title, icon) ->
                    val active = i == selected
                    val bg by animateColorAsState(if (active) cs.primaryContainer else Color.Transparent, label = "nav")
                    Column(
                        Modifier.weight(1f).selectable(selected = active, role = Role.Tab) { onSelect(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(52.dp, 32.dp).clip(st.buttonShape).background(bg), contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = if (active) cs.onPrimaryContainer else cs.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(title, style = style.copy(fontSize = size), maxLines = 1, softWrap = false,
                            color = if (active) cs.onSurface else cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
