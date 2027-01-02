package com.timeflow.app

import androidx.activity.compose.BackHandler
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.timeflow.app.data.UsageRepo
import com.timeflow.app.ui.*
import com.timeflow.app.widget.WidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private var tick by mutableIntStateOf(0)
    private var access by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferHighRefreshRate()
        enableEdgeToEdge()
        WidgetUpdater.schedule(this)
        setContent { TimeFlowTheme { TimeFlowApp(access, tick) } }
        // Обновляем данные раз в минуту, пока экран открыт
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) { delay(60_000); tick++ }
            }
        }
    }

    /** Некоторые прошивки держат приложения на 60 Гц — просим максимальную частоту экрана. */
    @Suppress("DEPRECATION")
    private fun preferHighRefreshRate() {
        val d = windowManager.defaultDisplay ?: return
        val now = d.mode
        val best = d.supportedModes
            .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }

    override fun onResume() {
        super.onResume()
        access = UsageRepo.hasAccess(this)
        tick++
        // с задержкой, чтобы сначала посчиталось то, что видно на экране
        if (access) thread { Thread.sleep(1_500); WidgetUpdater.updateAll(applicationContext) }
        Ticker.schedule(this)
    }

    override fun onStop() {
        super.onStop()
        // уходим на главный экран — виджеты должны сразу показать свежее время
        if (access) thread { WidgetUpdater.updateAll(applicationContext); Alerts.check(applicationContext) }
    }
}

private class Tab(val title: String, val icon: ImageVector)

@Composable
fun TimeFlowApp(access: Boolean, tick: Int) {
    val st = LocalTf.current
    val cs = MaterialTheme.colorScheme
    val act = LocalContext.current as ComponentActivity
    LaunchedEffect(st.dark) {
        val bar = if (st.dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        act.enableEdgeToEdge(bar, bar)
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var appsSort by remember { mutableIntStateOf(-1) } // сортировка, которую просит плитка на главной
    BackHandler(enabled = tab != 0) { tab = 0 }
    val tabs = remember {
        listOf(
            Tab("Главная", Icons.Rounded.Home), Tab("Статистика", Icons.Rounded.BarChart),
            Tab("Приложения", Icons.Rounded.Apps), Tab("Оформление", Icons.Rounded.Palette),
            Tab("Настройки", Icons.Rounded.Settings),
        )
    }

    val holder = rememberSaveableStateHolder()
    CompositionLocalProvider(LocalContentColor provides cs.onBackground) {
    Box(Modifier.fillMaxSize().background(cs.background)) {
        BackgroundEffect(st.settings.effect, Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 720.dp
            Row(Modifier.fillMaxSize()) {
                if (wide) {
                    NavigationRail(containerColor = Color.Transparent, contentColor = cs.onBackground) {
                        Spacer(Modifier.weight(1f))
                        tabs.forEachIndexed { i, t ->
                            NavigationRailItem(
                                selected = tab == i, onClick = { tab = i },
                                icon = { Icon(t.icon, t.title) }, label = { Text(t.title) },
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = Color.Transparent,
                    contentColor = cs.onBackground,
                    bottomBar = {
                        if (!wide) {
                            TfNavBar(tabs.map { it.title to it.icon }, tab) { tab = it }
                        }
                    },
                ) { pad ->
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            if (!st.animations) EnterTransition.None togetherWith ExitTransition.None
                            else {
                                val dir = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { it / 6 * dir } + fadeIn(tween(320))) togetherWith
                                    (slideOutHorizontally(tween(260)) { -it / 6 * dir } + fadeOut(tween(200)))
                            }
                        },
                        label = "tabs",
                    ) { t ->
                        holder.SaveableStateProvider(t) {
                        when (t) {
                            0 -> HomeScreen(access, tick, pad, openApps = { tab = 2 }, openStats = { tab = 1 },
                                openToday = { appsSort = it; tab = 2 })
                            1 -> StatsScreen(access, tick, pad)
                            2 -> AppsScreen(access, tick, pad, appsSort) { appsSort = -1 }
                            3 -> AppearanceScreen(pad)
                            else -> SettingsScreen(access, pad)
                        }
                        }
                    }
                }
            }
        }
    }
    }
}
