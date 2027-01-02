package com.timeflow.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.appwidget.AppWidgetManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.timeflow.app.data.PeriodKind
import com.timeflow.app.data.SettingsStore
import com.timeflow.app.data.UsageRepo
import com.timeflow.app.ui.fmtDur
import com.timeflow.app.widget.WidgetKind
import com.timeflow.app.widget.WidgetUpdater
import kotlin.concurrent.thread

/** Уведомления о превышении дневной цели и лимитов приложений (каждое — раз в день). */
object Alerts {
    private const val CHANNEL = "limits"

    fun allowed(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    @Synchronized
    fun check(ctx: Context) {
        val store = SettingsStore.get(ctx)
        if (!store.alerts.value || !allowed(ctx) || !UsageRepo.hasAccess(ctx)) return
        val day = UsageRepo.period(ctx, PeriodKind.DAY, 0)
        val sp = ctx.getSharedPreferences("timeflow_alerts", Context.MODE_PRIVATE)
        val suffix = "@${day.firstDay}"
        val sent = sp.getStringSet("sent", emptySet()).orEmpty().filter { it.endsWith(suffix) }.toMutableSet()

        val goalMs = store.state.value.dailyGoalMin * 60_000L
        if (goalMs > 0 && day.totalMs > goalMs && sent.add("goal$suffix")) {
            show(ctx, 1, "Тик злится: цель превышена", "Сегодня ${fmtDur(day.totalMs)} из ${fmtDur(goalMs)}")
        }
        store.limits.value.forEach { (pkg, min) ->
            val used = day.apps.firstOrNull { it.pkg == pkg } ?: return@forEach
            // в ключе есть сам лимит: если его изменить, напомним по новому значению
            if (used.timeMs >= min * 60_000L && sent.add("$pkg:$min$suffix")) {
                show(ctx, pkg.hashCode(), "Лимит: ${used.label}", "Сегодня ${fmtDur(used.timeMs)} при лимите ${fmtDur(min * 60_000L)}")
            }
        }
        sp.edit().putStringSet("sent", sent).apply()
    }

    private fun show(ctx: Context, id: Int, title: String, text: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Цель и лимиты", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            nm.notify(
                id,
                NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_timer)
                    .setContentTitle(title).setContentText(text).setContentIntent(open).setAutoCancel(true).build(),
            )
        }
    }
}

/**
 * Будильник раз в 5 минут для виджетов и уведомлений. ELAPSED_REALTIME не будит спящий телефон,
 * поэтому батарею почти не тратит.
 */
object Ticker {
    private const val PERIOD = 5 * 60_000L

    fun schedule(ctx: Context) {
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(app, 0, Intent(app, TickReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        val mgr = AppWidgetManager.getInstance(app)
        val hasWidgets = WidgetKind.entries.any { mgr.getAppWidgetIds(ComponentName(app, it.provider)).isNotEmpty() }
        if (hasWidgets || SettingsStore.get(app).alerts.value) {
            am.setRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + PERIOD, PERIOD, pi)
        } else am.cancel(pi)
    }
}

class TickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        thread {
            try {
                runCatching { WidgetUpdater.updateAll(app) }
                runCatching { Alerts.check(app) }
            } finally {
                pending.finish()
            }
        }
    }
}
