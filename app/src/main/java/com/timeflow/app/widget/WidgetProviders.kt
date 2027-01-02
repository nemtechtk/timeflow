package com.timeflow.app.widget

import com.timeflow.app.data.UsageRepo
import com.timeflow.app.Ticker
import com.timeflow.app.Alerts
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.timeflow.app.MainActivity
import com.timeflow.app.R
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

abstract class BaseWidget(private val kind: WidgetKind) : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        runAsync {
            val d = WidgetData.load(context, preview = false)
            ids.forEach { WidgetUpdater.update(context, mgr, it, kind, d) }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        runAsync { WidgetUpdater.update(context, mgr, id, kind) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { WidgetConfigStore.delete(context, it) }
    }

    override fun onEnabled(context: Context) = WidgetUpdater.schedule(context)

    private fun runAsync(block: () -> Unit) {
        val pending = goAsync()
        thread { try { block() } finally { pending.finish() } }
    }
}

class TimeWidget : BaseWidget(WidgetKind.TIME)
class DayWidget : BaseWidget(WidgetKind.DAY)
class TopAppsWidget : BaseWidget(WidgetKind.TOP)
class ChartWidget : BaseWidget(WidgetKind.CHART)
class TikWidget : BaseWidget(WidgetKind.TIK)

class WidgetWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        runCatching { UsageRepo.sync(applicationContext) }
        WidgetUpdater.updateAll(applicationContext)
        runCatching { Alerts.check(applicationContext) }
        Ticker.schedule(applicationContext)
        return Result.success()
    }
}

object WidgetUpdater {
    /** Текущий размер виджета в dp (по данным лаунчера), иначе размер по умолчанию. */
    fun size(mgr: AppWidgetManager, id: Int, kind: WidgetKind): Pair<Float, Float> {
        val o = mgr.getAppWidgetOptions(id)
        var w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).toFloat()
        var h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).toFloat()
        if (w < 40f) w = kind.w
        if (h < 40f) h = kind.h
        return w to h
    }

    fun update(ctx: Context, mgr: AppWidgetManager, id: Int, kind: WidgetKind, data: WidgetData? = null) {
        val d = data ?: WidgetData.load(ctx, preview = false)
        val cfg = WidgetConfigStore.get(ctx, id)
        val (w, h) = size(mgr, id, kind)
        val bmp = WidgetRenderer.render(ctx, kind, cfg, w, h, d)
        val rv = RemoteViews(ctx.packageName, R.layout.widget_image)
        rv.setImageViewBitmap(R.id.widget_img, bmp)
        rv.setContentDescription(
            R.id.widget_img,
            if (d.access) "TimeFlow: ${kind.title}, сегодня ${WidgetRenderer.fmt(d.todayMs)}" else "TimeFlow: нужен доступ к статистике",
        )
        val pi = PendingIntent.getActivity(
            ctx, id,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        rv.setOnClickPendingIntent(R.id.widget_root, pi)
        mgr.updateAppWidget(id, rv)
    }

    fun updateAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val targets = WidgetKind.entries.map { it to mgr.getAppWidgetIds(ComponentName(ctx, it.provider)) }
            .filter { it.second.isNotEmpty() }
        if (targets.isEmpty()) return
        val d = WidgetData.load(ctx, preview = false)
        targets.forEach { (kind, ids) -> ids.forEach { runCatching { update(ctx, mgr, it, kind, d) } } }
    }

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<WidgetWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniquePeriodicWork("timeflow_widgets", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
