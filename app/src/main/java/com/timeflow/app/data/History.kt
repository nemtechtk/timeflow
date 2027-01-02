package com.timeflow.app.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * История по дням: Android хранит подробные события недолго, поэтому завершённые дни
 * записываем в файл на устройстве. Ключ — номер дня, чтобы смена часового пояса не ломала даты.
 */
internal object History {
    private const val KEEP_DAYS = 400L
    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "history.json")

    fun load(ctx: Context, dayStartOf: (Long) -> Long): List<DayAgg> = runCatching {
        val days = JSONObject(file(ctx).readText()).getJSONObject("days")
        days.keys().asSequence().map { key ->
            val o = days.getJSONObject(key)
            DayAgg(dayStartOf(key.toLong())).apply {
                unlockEvents = o.optInt("u")
                screenOnEvents = o.optInt("s")
                approx = o.optBoolean("a")
                readHours(o.optJSONObject("h"), hourly)
                val apps = o.optJSONObject("apps") ?: JSONObject()
                apps.keys().forEach { pkg ->
                    val a = apps.getJSONObject(pkg)
                    if (a.optLong("t") > 0) time[pkg] = a.optLong("t")
                    if (a.optInt("n") > 0) launches[pkg] = a.optInt("n")
                    a.optJSONObject("h")?.let { h -> appHourly[pkg] = LongArray(24).also { readHours(h, it) } }
                }
            }
        }.toList()
    }.getOrDefault(emptyList())

    fun save(ctx: Context, all: Collection<DayAgg>, epochDayOf: (Long) -> Long) {
        runCatching {
            val oldest = LocalDate.now().toEpochDay() - KEEP_DAYS
            val days = JSONObject()
            all.forEach { d ->
                val day = epochDayOf(d.start)
                if (day < oldest || (d.time.isEmpty() && d.launches.isEmpty() && d.unlocks == 0)) return@forEach
                val apps = JSONObject()
                (d.time.keys + d.launches.keys).forEach { pkg ->
                    val a = JSONObject().put("t", d.time[pkg] ?: 0L).put("n", d.launches[pkg] ?: 0)
                    d.appHourly[pkg]?.let { a.put("h", writeHours(it)) }
                    apps.put(pkg, a)
                }
                days.put(
                    day.toString(),
                    JSONObject().put("u", d.unlockEvents).put("s", d.screenOnEvents).put("a", d.approx)
                        .put("h", writeHours(d.hourly)).put("apps", apps),
                )
            }
            // сначала во временный файл, чтобы не потерять историю, если процесс убьют во время записи
            val tmp = File(ctx.applicationContext.filesDir, "history.tmp")
            tmp.writeText(JSONObject().put("days", days).toString())
            tmp.renameTo(file(ctx))
        }
    }

    private fun writeHours(h: LongArray) = JSONObject().also { o -> h.forEachIndexed { i, v -> if (v > 0) o.put(i.toString(), v) } }
    private fun readHours(o: JSONObject?, into: LongArray) {
        o?.keys()?.forEach { k -> k.toIntOrNull()?.takeIf { it in 0..23 }?.let { into[it] = o.getLong(k) } }
    }
}
