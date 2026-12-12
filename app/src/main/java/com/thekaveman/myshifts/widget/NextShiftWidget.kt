package com.thekaveman.myshifts.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import com.thekaveman.myshifts.MainActivity
import com.thekaveman.myshifts.R
import com.thekaveman.myshifts.data.NextShift
import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.ScheduleRepository
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Home-screen widget showing the next saved shift. It only reads the schedule the app last saved,
 * so it works offline and while signed out, and never contacts UKG itself.
 *
 * Resizable from 1×1 up: each widget is laid out for its exact size (see [WidgetLayout]).
 * Redrawn after every refresh in the app, on resize, when the phone's clock or time zone changes, and
 * by a non-waking alarm at the next moment its text would change (shift start or end, midnight).
 */
class NextShiftWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = renderAll(context, manager, ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) =
        renderAll(context, manager, intArrayOf(id))

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> updateAll(context)
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) = WidgetPrefs.forget(context, ids)

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(tickIntent(context))
    }

    companion object {
        private const val ACTION_TICK = "com.thekaveman.myshifts.widget.TICK"

        /** Used before the launcher has reported a size (it normally does right away): the 3×2 default. */
        private val DEFAULT_SIZE = SizeF(250f, 110f)

        private val UPCOMING_ROWS = intArrayOf(R.id.widget_up1, R.id.widget_up2, R.id.widget_up3, R.id.widget_up4)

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
            if (ids.isNotEmpty()) renderAll(context, manager, ids)
        }

        /** Redraws one widget, e.g. after its style changed. */
        fun update(context: Context, id: Int) = renderAll(context, AppWidgetManager.getInstance(context), intArrayOf(id))

        private fun renderAll(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val now = LocalDateTime.now()
            val schedule = ScheduleRepository.cached(context)
            for (id in ids) {
                val dynamic = WidgetPrefs.dynamicColors(context, id)
                val sizes = sizesOf(manager.getAppWidgetOptions(id))
                val views = if (sizes.size > 1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Android 12+: one layout per size the widget can appear at (e.g. portrait and
                    // landscape); the launcher shows the one that matches.
                    RemoteViews(sizes.associateWith { buildViews(context, it.width, it.height, schedule, now, dynamic) })
                } else {
                    val s = sizes.first()
                    buildViews(context, s.width, s.height, schedule, now, dynamic)
                }
                manager.updateAppWidget(id, views)
            }

            // Redraw when the text would next change, within 10 minutes. Non-waking: if the screen is
            // off it happens when it next turns on. A window needs no exact-alarm permission.
            val next = schedule?.let { NextShift.find(it, now) }
            val at = NextShift.nextChange(next, now).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            context.getSystemService(AlarmManager::class.java)
                .setWindow(AlarmManager.RTC, at, 10 * 60_000L, tickIntent(context))
        }

        /** The widget's current size(s) in dp, as the launcher reported them. */
        @Suppress("DEPRECATION") // The typed getParcelableArrayList is Android 13+.
        internal fun sizesOf(options: Bundle): List<SizeF> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                    ?.filter { it.width > 0 && it.height > 0 }
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { return it.distinct() }
            }
            // Older launchers give a range; portrait is narrowest width × tallest height.
            val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            return listOf(if (w > 0 && h > 0) SizeF(w.toFloat(), h.toFloat()) else DEFAULT_SIZE)
        }

        /**
         * The widget drawn for a [widthDp] × [heightDp] size. [dynamic] uses the wallpaper (Material You)
         * colors, Android 12+ only. Public for the style screen preview and the demo build's size gallery.
         */
        fun buildViews(
            context: Context,
            widthDp: Float,
            heightDp: Float,
            schedule: Schedule?,
            now: LocalDateTime = LocalDateTime.now(),
            dynamic: Boolean = false,
        ): RemoteViews {
            val content = WidgetContent.of(schedule, now)
            val plan = WidgetLayout.plan(widthDp, heightDp, context.resources.configuration.fontScale, content)
            val views = RemoteViews(context.packageName, R.layout.widget_next_shift)

            val pad = (plan.paddingDp * context.resources.displayMetrics.density).roundToInt()
            views.setViewPadding(R.id.widget_root, pad, pad, pad, pad)
            views.setViewVisibility(R.id.widget_stripe, if (plan.stripe) View.VISIBLE else View.GONE)
            if (dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) applyDynamicColors(views)

            fun show(viewId: Int, line: Line?) {
                if (line == null) {
                    views.setViewVisibility(viewId, View.GONE)
                } else {
                    views.setViewVisibility(viewId, View.VISIBLE)
                    views.setTextViewText(viewId, line.text)
                    views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, line.sp)
                }
            }
            show(R.id.widget_label, plan.label)
            show(R.id.widget_date, plan.date)
            show(R.id.widget_time, plan.time)
            show(R.id.widget_job, plan.job)
            show(R.id.widget_upcoming_header, plan.upcoming.firstOrNull())
            UPCOMING_ROWS.forEachIndexed { i, viewId -> show(viewId, plan.upcoming.getOrNull(i + 1)) }

            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            return views
        }

        /**
         * Swaps the brand colors for the wallpaper's. These are resource ids, resolved by the launcher
         * when it draws the widget, so it follows wallpaper and dark-mode changes without a redraw.
         */
        @RequiresApi(Build.VERSION_CODES.S)
        private fun applyDynamicColors(views: RemoteViews) {
            views.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_background_dynamic)
            views.setInt(R.id.widget_stripe, "setBackgroundResource", R.drawable.widget_stripe_dynamic)
            for (id in intArrayOf(R.id.widget_label, R.id.widget_upcoming_header)) {
                views.setColorStateList(id, "setTextColor", R.color.widget_dynamic_accent)
            }
            for (id in intArrayOf(R.id.widget_date, R.id.widget_time) + UPCOMING_ROWS) {
                views.setColorStateList(id, "setTextColor", R.color.widget_dynamic_text)
            }
            views.setColorStateList(R.id.widget_job, "setTextColor", R.color.widget_dynamic_text_secondary)
        }

        private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, NextShiftWidget::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
