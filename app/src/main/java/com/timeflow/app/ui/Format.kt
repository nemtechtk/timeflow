package com.timeflow.app.ui

import com.timeflow.app.data.PeriodKind
import com.timeflow.app.data.PeriodStats
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.time.format.TextStyle as DayTextStyle

val RU: Locale = Locale("ru")

fun fmtDur(ms: Long): String {
    if (ms <= 0L) return "0 мин"
    val m = (ms / 60_000L).toInt()
    if (m < 1) return "<1 мин"
    val h = m / 60
    return when {
        h == 0 -> "$m мин"
        m % 60 == 0 -> "$h ч"
        else -> "$h ч ${m % 60} мин"
    }
}

fun plural(n: Int, one: String, few: String, many: String): String {
    val a = n % 100
    val b = n % 10
    return if (a in 11..14) many else when (b) { 1 -> one; in 2..4 -> few; else -> many }
}

private fun zone(): ZoneId = ZoneId.systemDefault()
fun dayLocal(ds: Long): LocalDate = Instant.ofEpochMilli(ds).atZone(zone()).toLocalDate()
fun cap(s: String) = s.replaceFirstChar { it.uppercase() }
fun weekdayShort(ds: Long) = cap(dayLocal(ds).dayOfWeek.getDisplayName(DayTextStyle.SHORT, RU))
fun dateShort(ds: Long): String = dayLocal(ds).format(DateTimeFormatter.ofPattern("d MMM", RU))
fun dateLong(ds: Long): String = cap(dayLocal(ds).format(DateTimeFormatter.ofPattern("EEEE, d MMMM", RU)))
fun daysAgo(ds: Long): Int = ChronoUnit.DAYS.between(dayLocal(ds), LocalDate.now(zone())).toInt()

fun periodTitle(p: PeriodStats): String = when (p.kind) {
    PeriodKind.DAY -> when (p.offset) { 0 -> "Сегодня"; 1 -> "Вчера"; else -> dateLong(p.firstDay) }
    else -> "${dateShort(p.firstDay)} – ${dateShort(p.lastDay)}"
}
