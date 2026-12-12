package com.thekaveman.myshifts.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.thekaveman.myshifts.MainActivity
import com.thekaveman.myshifts.R
import com.thekaveman.myshifts.data.Settings
import java.time.ZonedDateTime

/**
 * The weekly "check for your new schedule" notification. It only reminds: nothing is downloaded in
 * the background. Tapping it opens the app, which refreshes and syncs calendars as usual.
 * Also re-arms the alarm after a reboot, an app update or a clock / time zone change.
 */
class PostReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_FIRE) show(context)
        schedule(context)
    }

    companion object {
        private const val ACTION_FIRE = "com.thekaveman.myshifts.action.POST_REMINDER"
        private const val CHANNEL = "schedule_posted"
        private const val NOTIFICATION_ID = 1

        /** Arms the alarm for the next reminder, or cancels it if the reminder is off. */
        fun schedule(context: Context) {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            val fire = fireIntent(context)
            alarms.cancel(fire)
            val reminder = Settings(context).postReminder ?: return
            val at = reminder.nextAt(ZonedDateTime.now()).toInstant().toEpochMilli()
            // Inexact (within 10 minutes) so no exact-alarm permission is needed.
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000L, fire)
        }

        private fun fireIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, PostReminderReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** Permission granted (Android 13+) and notifications not blocked for the app or this channel. */
        fun canNotify(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return false
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            if (!manager.areNotificationsEnabled()) return false
            return manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        }

        fun show(context: Context) {
            if (!canNotify(context)) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "New schedule reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A weekly reminder to check for a newly posted schedule"
                },
            )
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("New schedule posted?")
                .setContentText("Tap to refresh your shifts and sync your calendar.")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        }
    }
}
