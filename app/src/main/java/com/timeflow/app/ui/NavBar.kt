package com.timeflow.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import com.timeflow.app.data.DockStyle
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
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
    val dock = st.settings.dockStyle
    val floating = dock != DockStyle.CLASSIC
    Surface(
        color = cs.surfaceContainer, contentColor = cs.onSurface,
        shape = if (floating) RoundedCornerShape(32.dp) else RectangleShape,
        shadowElevation = if (floating) 10.dp else 0.dp,
        border = if (floating) BorderStroke(1.dp, cs.primary.copy(alpha = 0.25f)) else null,
        modifier = if (floating) Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp) else Modifier,
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().then(if (floating) Modifier else Modifier.navigationBarsPadding())
                .padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            val itemW = maxWidth / items.size
            val itemPx = with(density) { (itemW - 4.dp).toPx() }
            val widest = items.maxOf { measurer.measure(it.first, style.copy(fontSize = 12.sp)).size.width }
            val size = (12f * minOf(1f, itemPx / widest)).sp
            // индикатор «перетекает» между вкладками
            val x by animateDpAsState(itemW * selected + (itemW - 52.dp) / 2, spring(dampingRatio = 0.6f, stiffness = 300f), label = "x")
            Box(Modifier.offset(x = x).size(52.dp, 32.dp).clip(st.buttonShape).background(cs.primaryContainer))
            Row(Modifier.fillMaxWidth()) {
                items.forEachIndexed { i, (title, icon) ->
                    val active = i == selected
                    val zoom = animateFloatAsState(if (active) 1.2f else 1f, spring(dampingRatio = 0.35f, stiffness = 400f), label = "zoom")
                    val turn = animateFloatAsState(if (active) 360f else 0f, spring(dampingRatio = 0.7f, stiffness = 120f), label = "turn")
                    Column(
                        Modifier.weight(1f).selectable(selected = active, role = Role.Tab) { onSelect(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(52.dp, 32.dp), contentAlignment = Alignment.Center) {
                            Icon(icon, title, Modifier.graphicsLayer {
                                scaleX = zoom.value; scaleY = zoom.value
                                rotationZ = if (st.animations && i == 4) turn.value else 0f
                            }, tint = if (active) cs.onPrimaryContainer else cs.onSurfaceVariant)
                        }
                        if (dock != DockStyle.MINIMAL || active) {
                            Spacer(Modifier.height(4.dp))
                            Text(title, style = style.copy(fontSize = size), maxLines = 1, softWrap = false,
                                color = if (active) cs.onSurface else cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
