package com.timeflow.app.data

import android.content.Context
import java.time.LocalDate

enum class TikMood(val phrase: String) {
    SLEEP("Тик спит: нет данных"),
    HAPPY("Отлично! Так держать"),
    OK("Пока всё нормально"),
    WORRIED("Эй, лимит уже близко…"),
    ANGRY("Лимит превышен! Положи телефон"),
    FURIOUS("ХВАТИТ! Я сейчас взорвусь!")
}

enum class TikHat(val title: String, val price: Int) { NONE("Без шапки", 0), BOW("Бантик", 40), CAP("Кепка", 60), CROWN("Корона", 150) }

/** Монеты и настроение Тика. Монеты зависят от вашего обычного среднего, а не от цели: накрутить целью нельзя. */
object Tik {
    const val CALM_PRICE = 20
    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("tik", Context.MODE_PRIVATE)
    fun coins(ctx: Context) = sp(ctx).getInt("coins", 0)
    fun hat(ctx: Context): TikHat = runCatching { TikHat.valueOf(sp(ctx).getString("hat", "NONE")!!) }.getOrDefault(TikHat.NONE)
    fun owns(ctx: Context, h: TikHat) = h.price == 0 || sp(ctx).getBoolean("own_${h.name}", false)
    fun isCalm(ctx: Context) = System.currentTimeMillis() < sp(ctx).getLong("calmUntil", 0L)

    fun mood(ctx: Context, totalMs: Long, goalMs: Long, access: Boolean = true): TikMood {
        if (!access) return TikMood.SLEEP
        // Даже при цели 12 часов Тик начинает сердиться после 6
        val ratio = totalMs.toFloat() / minOf(goalMs, 6 * 3_600_000L).coerceAtLeast(1L)
        val m = when {
            ratio < 0.5f -> TikMood.HAPPY
            ratio < 0.8f -> TikMood.OK
            ratio <= 1f -> TikMood.WORRIED
            ratio <= 1.5f -> TikMood.ANGRY
            else -> TikMood.FURIOUS
        }
        return if (isCalm(ctx) && m >= TikMood.WORRIED) TikMood.OK else m
    }

    /** Начисляет за завершённые дни (не больше 7, каждый один раз). Вызывать не из главного потока. */
    @Synchronized
    fun settle(ctx: Context) {
        if (!UsageRepo.hasAccess(ctx)) return
        val today = LocalDate.now().toEpochDay()
        val p = sp(ctx)
        val last = p.getLong("lastDay", -1L)
        if (last < 0) { p.edit().putLong("lastDay", today - 1).apply(); return }
        val from = maxOf(last + 1, today - 7)
        if (from >= today) return
        val start = UsageRepo.dayStart(System.currentTimeMillis())
        var earned = 0
        for (day in from until today) {
            val ds = UsageRepo.addDays(start, (day - today).toInt())
            val list = UsageRepo.days(ctx, UsageRepo.addDays(ds, -14), 15, includeHidden = true)
            val total = list.last().total
            val before = list.dropLast(1).map { it.total }.filter { it >= 15 * 60_000L }
            if (total < 15 * 60_000L || before.size < 3) continue
            // 1 монета за каждые 6 минут ниже среднего, максимум 30 в день
            earned += ((before.average() - total) / 360_000.0).toInt().coerceIn(0, 30)
        }
        p.edit().putLong("lastDay", today - 1).putInt("coins", coins(ctx) + earned).apply()
    }

    fun placate(ctx: Context): Boolean {
        if (coins(ctx) < CALM_PRICE || isCalm(ctx)) return false
        sp(ctx).edit().putInt("coins", coins(ctx) - CALM_PRICE).putLong("calmUntil", System.currentTimeMillis() + 3_600_000L).apply()
        return true
    }

    fun chooseHat(ctx: Context, h: TikHat) {
        val e = sp(ctx).edit()
        if (!owns(ctx, h)) {
            if (coins(ctx) < h.price) return
            e.putInt("coins", coins(ctx) - h.price).putBoolean("own_${h.name}", true)
        }
        e.putString("hat", h.name).apply()
    }
}
