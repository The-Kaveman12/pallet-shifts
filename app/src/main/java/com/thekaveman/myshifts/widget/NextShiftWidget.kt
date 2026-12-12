package com.thekaveman.myshifts.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.thekaveman.myshifts.MainActivity
import com.thekaveman.myshifts.R
import com.thekaveman.myshifts.data.NextShift
import com.thekaveman.myshifts.data.ScheduleRepository
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Home-screen widget showing the next saved shift. It only reads the schedule the app last saved,
 * so it works offline and while signed out, and never contacts UKG itself.
 *
 * Redrawn after every refresh in the app, when the phone's clock or time zone changes, and by an
 * inexact, non-waking alarm at the next moment its text would change (shift start or end, midnight).
 */
class NextShiftWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context, manager, ids)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> updateAll(context)
        }
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(tickIntent(context))
    }

    companion object {
        private const val ACTION_TICK = "com.thekaveman.myshifts.widget.TICK"
        private val DATE = DateTimeFormatter.ofPattern("EEE, MMM d")
        private val TIME = DateTimeFormatter.ofPattern("h:mm a")

        /** Whether the launcher can add the widget for us (most Android 8+ launchers can). */
        fun canPin(context: Context): Boolean =
            AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

        /** Asks the launcher to add the widget; it shows its own confirmation. */
        fun requestPin(context: Context): Boolean =
            AppWidgetManager.getInstance(context)
                .requestPinAppWidget(ComponentName(context, NextShiftWidget::class.java), null, null)

        /** Redraws every placed widget (no-op if there are none). Safe to call from any thread. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NextShiftWidget::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val now = LocalDateTime.now()
            val shift = ScheduleRepository.cached(context)?.let { NextShift.find(it, now) }
            val views = RemoteViews(context.packageName, R.layout.widget_next_shift)

            if (shift != null) {
                views.setTextViewText(R.id.widget_label, "Next shift · ${NextShift.label(shift, now)}")
                views.setTextViewText(R.id.widget_date, DATE.format(shift.start))
                views.setTextViewText(R.id.widget_time, "${TIME.format(shift.start)} – ${TIME.format(shift.end)}")
                views.setTextViewText(R.id.widget_job, shift.job)
                views.setViewVisibility(R.id.widget_job, View.VISIBLE)
            } else {
                views.setTextViewText(R.id.widget_label, context.getString(R.string.app_name))
                views.setTextViewText(R.id.widget_date, "No upcoming shifts")
                views.setTextViewText(R.id.widget_time, "Open the app to refresh")
                views.setViewVisibility(R.id.widget_job, View.GONE)
            }

            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            manager.updateAppWidget(ids, views)

            // Redraw when the text would next change, within 10 minutes. Non-waking: if the screen is
            // off it happens when it next turns on. A window needs no exact-alarm permission.
            val at = NextShift.nextChange(shift, now).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            context.getSystemService(AlarmManager::class.java)
                .setWindow(AlarmManager.RTC, at, 10 * 60_000L, tickIntent(context))
        }

        private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, NextShiftWidget::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
