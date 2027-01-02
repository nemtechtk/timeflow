package com.timeflow.app.widget

import android.content.Context
import android.graphics.Bitmap
import com.timeflow.app.data.AppUsage
import com.timeflow.app.data.CardShapeStyle
import com.timeflow.app.data.IconCache
import com.timeflow.app.data.PeriodKind
import com.timeflow.app.data.SettingsStore
import com.timeflow.app.data.UsageRepo

enum class WidgetKind(
    val title: String, val description: String, val w: Float, val h: Float, val provider: Class<*>,
) {
    TIME("Экранное время", "Кольцо прогресса к дневной цели (2×2)", 120f, 120f, TimeWidget::class.java),
    DAY("Статистика дня", "Время, запуски, разблокировки и сравнение (4×2)", 280f, 120f, DayWidget::class.java),
    TOP("Топ приложений", "Самые используемые приложения сегодня (4×3)", 280f, 190f, TopAppsWidget::class.java),
    CHART("График", "По часам за сегодня или за неделю (4×2)", 280f, 140f, ChartWidget::class.java),
    TIK("Тик", "Часики, которые злятся, когда вы много в телефоне (2×2)", 130f, 130f, TikWidget::class.java),
}

enum class WStyle(val title: String) {
    FILLED("Заливка"), TONAL("Тональный"), BOLD("Акцент"), OUTLINE("Контур"), GRADIENT("Градиент")
}
enum class WTheme(val title: String) { AUTO("Авто"), LIGHT("Светлая"), DARK("Тёмная") }
enum class ChartMode(val title: String) { HOURS("По часам"), WEEK("За неделю") }

data class WidgetConfig(
    val style: WStyle = WStyle.TONAL,
    /** 0 = из темы приложения */
    val accent: Int = 0,
    /** 0 = из стиля */
    val bg: Int = 0,
    val opacity: Int = 100,
    val radius: Int = 26,
    val shape: CardShapeStyle = CardShapeStyle.ROUNDED,
    val theme: WTheme = WTheme.AUTO,
    val chart: ChartMode = ChartMode.HOURS,
)

object WidgetConfigStore {
    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("widget_cfg", Context.MODE_PRIVATE)

    fun get(ctx: Context, id: Int): WidgetConfig {
        val p = sp(ctx)
        val d = WidgetConfig()
        fun <T : Enum<T>> en(k: String, def: T, parse: (String) -> T): T =
            p.getString("${id}_$k", null)?.let { runCatching { parse(it) }.getOrNull() } ?: def
        return WidgetConfig(
            style = en("style", d.style) { WStyle.valueOf(it) },
            accent = p.getInt("${id}_accent", d.accent),
            bg = p.getInt("${id}_bg", d.bg),
            opacity = p.getInt("${id}_opacity", d.opacity),
            radius = p.getInt("${id}_radius", d.radius),
            shape = en("shape", d.shape) { CardShapeStyle.valueOf(it) },
            theme = en("theme", d.theme) { WTheme.valueOf(it) },
            chart = en("chart", d.chart) { ChartMode.valueOf(it) },
        )
    }

    fun set(ctx: Context, id: Int, c: WidgetConfig) {
        sp(ctx).edit()
            .putString("${id}_style", c.style.name).putInt("${id}_accent", c.accent).putInt("${id}_bg", c.bg)
            .putInt("${id}_opacity", c.opacity).putInt("${id}_radius", c.radius)
            .putString("${id}_shape", c.shape.name).putString("${id}_theme", c.theme.name)
            .putString("${id}_chart", c.chart.name).apply()
    }

    fun delete(ctx: Context, id: Int) {
        val e = sp(ctx).edit()
        listOf("style", "accent", "bg", "opacity", "radius", "shape", "theme", "chart").forEach { e.remove("${id}_$it") }
        e.apply()
    }
}

/** Снимок данных для отрисовки виджетов. */
class WidgetData(
    val access: Boolean,
    val todayMs: Long,
    val launches: Int,
    val unlocks: Int,
    val goalMs: Long,
    val ySoFar: Long,
    val apps: List<AppUsage>,
    val icons: Map<String, Bitmap>,
    val hourly: LongArray,
    val weekTotals: List<Long>,
    val weekStarts: List<Long>,
) {
    companion object {
        /** [preview] = true — при отсутствии доступа подставляются демо-данные (только для экрана настройки). */
        fun load(ctx: Context, preview: Boolean): WidgetData {
            val goal = SettingsStore.read(ctx).dailyGoalMin * 60_000L
            if (!UsageRepo.hasAccess(ctx)) {
                return if (preview) sample(goal) else WidgetData(false, 0, 0, 0, goal, -1, emptyList(), emptyMap(), LongArray(24), emptyList(), emptyList())
            }
            val day = UsageRepo.period(ctx, PeriodKind.DAY, 0)
            val week = UsageRepo.period(ctx, PeriodKind.WEEK, 0)
            val icons = HashMap<String, Bitmap>()
            day.apps.take(6).forEach { a -> IconCache.load(ctx, a.pkg)?.let { icons[a.pkg] = it } }
            return WidgetData(
                true, day.totalMs, day.launches, day.unlocks, goal, UsageRepo.yesterdaySoFarMs(ctx),
                day.apps, icons, day.hourly, week.days.map { it.total }, week.days.map { it.start },
            )
        }

        private fun sample(goal: Long): WidgetData {
            val h = LongArray(24) { i -> if (i < 7) 0L else ((i * 37 % 11) + 2) * 130_000L }
            val now = UsageRepo.dayStart(System.currentTimeMillis())
            val apps = listOf("Браузер" to 62, "Мессенджер" to 48, "Видео" to 41, "Почта" to 22, "Заметки" to 11)
                .mapIndexed { i, (n, m) -> AppUsage("sample.$i", n, m * 60_000L, 5 + i * 3) }
            return WidgetData(
                true, apps.sumOf { it.timeMs }, 42, 31, goal, 3 * 3_600_000L, apps, emptyMap(), h,
                listOf(210, 185, 240, 160, 300, 270, 184).map { it * 60_000L },
                (6 downTo 0).map { UsageRepo.addDays(now, -it) },
            )
        }
    }
}
