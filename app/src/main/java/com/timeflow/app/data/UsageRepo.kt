package com.timeflow.app.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Process
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

enum class PeriodKind(val title: String, val days: Int) {
    DAY("День", 1), WEEK("Неделя", 7), MONTH("Месяц", 30)
}

/** Агрегат за один календарный день. */
class DayAgg(val start: Long) {
    val time = HashMap<String, Long>()
    val launches = HashMap<String, Int>()
    val hourly = LongArray(24)
    var unlockEvents = 0
    var screenOnEvents = 0
    /** true — данные взяты из суточных агрегатов системы (события уже удалены), без почасовой разбивки и запусков */
    var approx = false

    val total: Long get() = time.values.sum()
    val launchCount: Int get() = launches.values.sum()
    val unlocks: Int get() = if (unlockEvents > 0) unlockEvents else screenOnEvents
}

data class AppUsage(val pkg: String, val label: String, val timeMs: Long, val launches: Int)

class PeriodStats(val kind: PeriodKind, val offset: Int, val days: List<DayAgg>, val apps: List<AppUsage>) {
    val totalMs: Long = days.sumOf { it.total }
    val launches: Int = days.sumOf { it.launchCount }
    val unlocks: Int = days.sumOf { it.unlocks }
    val hourly: LongArray = LongArray(24).also { h -> days.forEach { d -> for (i in 0..23) h[i] += d.hourly[i] } }
    val activeDays: Int = days.count { it.total > 0 }
    val avgPerDayMs: Long get() = if (activeDays == 0) 0L else totalMs / activeDays
    val firstDay: Long get() = days.first().start
    val lastDay: Long get() = days.last().start
}

object UsageRepo {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val cache = ConcurrentHashMap<Long, DayAgg>()
    private val labels = ConcurrentHashMap<String, String>()
    private val visible = ConcurrentHashMap<String, Boolean>()
    @Volatile private var homes: Set<String>? = null
    private var todayCache: DayAgg? = null
    private var todayAt = 0L

    fun dayStart(ms: Long): Long =
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

    fun addDays(ds: Long, n: Int): Long =
        Instant.ofEpochMilli(ds).atZone(zone).toLocalDate().plusDays(n.toLong())
            .atStartOfDay(zone).toInstant().toEpochMilli()

    // ---------- Доступ ----------
    fun hasAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    // ---------- Приложения ----------
    fun label(ctx: Context, pkg: String): String = labels.getOrPut(pkg) {
        runCatching {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
    }

    @Suppress("DEPRECATION")
    private fun isVisible(ctx: Context, pkg: String): Boolean {
        if (pkg.isEmpty()) return false
        return visible.getOrPut(pkg) {
            val pm = ctx.packageManager
            val h = homes ?: pm.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
            ).map { it.activityInfo.packageName }.toSet().also { homes = it }
            pkg !in h && pm.getLaunchIntentForPackage(pkg) != null
        }
    }

    // ---------- Расчёт по дням ----------
    /** Дни [first, first + count) — завершённые дни кэшируются, сегодняшний считается заново. */
    @Synchronized
    fun days(ctx: Context, first: Long, count: Int): List<DayAgg> {
        val now = System.currentTimeMillis()
        val today = dayStart(now)
        val starts = (0 until count).map { addDays(first, it) }
        val fresh = HashMap<Long, DayAgg>()
        if (hasAccess(ctx)) {
            val recent = todayCache?.takeIf { it.start == today && now - todayAt < 15_000L }
            if (recent != null) fresh[today] = recent
            val need = starts.filter { it <= today && (if (it == today) recent == null else !cache.containsKey(it)) }
            if (need.isNotEmpty()) {
                val begin = need.first()
                val end = min(now, addDays(need.last(), 1))
                if (end > begin) {
                    val result = compute(ctx, begin, end)
                    fresh.putAll(result)
                    result[today]?.let { todayCache = it; todayAt = now }
                }
            }
        }
        return starts.map { s -> fresh[s] ?: cache[s] ?: DayAgg(s) }
    }

    private fun addSession(aggs: Map<Long, DayAgg>, pkg: String, s: Long, e: Long) {
        var cur = s
        while (cur < e) {
            val ds = dayStart(cur)
            val de = addDays(ds, 1)
            val segEnd = min(e, de)
            val agg = aggs[ds]
            if (agg != null) {
                agg.time[pkg] = (agg.time[pkg] ?: 0L) + (segEnd - cur)
                var t = cur
                while (t < segEnd) {
                    val h = ((t - ds) / 3_600_000L).toInt().coerceIn(0, 23)
                    val hEnd = if (h == 23) segEnd else min(segEnd, ds + (h + 1) * 3_600_000L)
                    agg.hourly[h] += hEnd - t
                    t = hEnd
                }
            }
            cur = segEnd
        }
    }

    private fun compute(ctx: Context, begin: Long, end: Long): Map<Long, DayAgg> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val aggs = LinkedHashMap<Long, DayAgg>()
        var d = begin
        while (d < end) { aggs[d] = DayAgg(d); d = addDays(d, 1) }

        val active = HashMap<String, Long>()
        val seen = HashSet<String>()
        var lastPkg: String? = null

        fun close(key: String, t: Long) {
            val s = active.remove(key) ?: return
            val pkg = key.substringBefore('/')
            if (t > s && isVisible(ctx, pkg)) addSession(aggs, pkg, s, t)
        }

        val events = usm.queryEvents(begin, end)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val t = e.timeStamp
            val pkg = e.packageName ?: ""
            when (e.eventType) {
                1 -> { // ACTIVITY_RESUMED / MOVE_TO_FOREGROUND
                    val key = pkg + "/" + (e.className ?: "")
                    seen.add(key)
                    if (!active.containsKey(key)) active[key] = t
                    if (lastPkg != pkg) {
                        lastPkg = pkg
                        if (isVisible(ctx, pkg)) {
                            aggs[dayStart(t)]?.let { a -> a.launches[pkg] = (a.launches[pkg] ?: 0) + 1 }
                        }
                    }
                }
                2 -> { // ACTIVITY_PAUSED / MOVE_TO_BACKGROUND
                    val key = pkg + "/" + (e.className ?: "")
                    if (active.containsKey(key)) close(key, t)
                    else if (seen.add(key) && isVisible(ctx, pkg)) addSession(aggs, pkg, begin, t)
                }
                15 -> { // SCREEN_INTERACTIVE
                    val a = aggs[dayStart(t)]
                    if (a != null) a.screenOnEvents += 1
                }
                16, 26 -> {                                                   // SCREEN_NON_INTERACTIVE / DEVICE_SHUTDOWN
                    active.keys.toList().forEach { close(it, t) }
                    lastPkg = null
                }
                18 -> { // KEYGUARD_HIDDEN
                    val a = aggs[dayStart(t)]
                    if (a != null) a.unlockEvents += 1
                }
            }
        }
        active.keys.toList().forEach { close(it, end) }

        // Для дней, события которых система уже удалила, берём суточные агрегаты
        val today = dayStart(System.currentTimeMillis())
        aggs.values.filter { it.start < today && it.time.isEmpty() }.forEach { a ->
            runCatching {
                val de = addDays(a.start, 1)
                usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, a.start, de).forEach { us ->
                    if (us.totalTimeInForeground > 0 &&
                        us.firstTimeStamp >= a.start - 3_600_000L && us.firstTimeStamp < de &&
                        isVisible(ctx, us.packageName)
                    ) {
                        a.time[us.packageName] = (a.time[us.packageName] ?: 0L) + us.totalTimeInForeground
                        a.approx = true
                    }
                }
            }
        }
        aggs.values.filter { it.start < today }.forEach { cache[it.start] = it }
        return aggs
    }

    // ---------- Периоды ----------
    fun period(ctx: Context, kind: PeriodKind, offset: Int): PeriodStats {
        val today = dayStart(System.currentTimeMillis())
        val last = addDays(today, -offset * kind.days)
        val first = addDays(last, -(kind.days - 1))
        val days = days(ctx, first, kind.days)
        val tm = HashMap<String, Long>()
        val lc = HashMap<String, Int>()
        days.forEach { dd ->
            dd.time.forEach { (p, v) -> tm[p] = (tm[p] ?: 0L) + v }
            dd.launches.forEach { (p, v) -> lc[p] = (lc[p] ?: 0) + v }
        }
        val apps = tm.filter { it.value >= 1000L }
            .map { (p, v) -> AppUsage(p, label(ctx, p), v, lc[p] ?: 0) }
            .sortedByDescending { it.timeMs }
        return PeriodStats(kind, offset, days, apps)
    }

    /** Время за вчера к текущему моменту суток (для честного сравнения с «сегодня»). -1 — данных нет. */
    fun yesterdaySoFarMs(ctx: Context): Long {
        val now = System.currentTimeMillis()
        val today = dayStart(now)
        val y = days(ctx, addDays(today, -1), 1)[0]
        if (y.approx || y.total == 0L) return -1L
        val frac = (now - today) / 3_600_000.0
        val h = frac.toInt().coerceIn(0, 23)
        var s = 0L
        for (i in 0 until h) s += y.hourly[i]
        s += (y.hourly[h] * (frac - h)).toLong()
        return s
    }

    /** Время приложения по дням за последние [count] дней (включая сегодня). */
    fun appDaily(ctx: Context, pkg: String, count: Int): List<Pair<Long, Long>> {
        val today = dayStart(System.currentTimeMillis())
        return days(ctx, addDays(today, -(count - 1)), count).map { it.start to (it.time[pkg] ?: 0L) }
    }

    fun appLaunches(ctx: Context, pkg: String, count: Int): Int {
        val today = dayStart(System.currentTimeMillis())
        return days(ctx, addDays(today, -(count - 1)), count).sumOf { it.launches[pkg] ?: 0 }
    }
}

object IconCache {
    private val lru = LruCache<String, Bitmap>(120)
    fun peek(pkg: String): Bitmap? = lru.get(pkg)
    fun load(ctx: Context, pkg: String): Bitmap? {
        lru.get(pkg)?.let { return it }
        return runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(112, 112) }
            .getOrNull()?.also { lru.put(pkg, it) }
    }
}
