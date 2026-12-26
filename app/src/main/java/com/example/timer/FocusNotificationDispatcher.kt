package com.example.timer

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.SessionMode

object FocusNotificationChannels {
    const val TIMER_ONGOING = "editalfoco_timer_ongoing"
    const val TIMER_ALERT = "editalfoco_timer_alert"
    const val BLOCKER = "editalfoco_blocker"

    const val NOTIF_ID_TIMER_ONGOING = 1001
    const val NOTIF_ID_TIMER_ALERT = 1002
    const val NOTIF_ID_BLOCKER_SERVICE = 2001
    const val NOTIF_ID_DISTRACTION_ALERT = 2002

    private const val REQUEST_ALARM_END = 4100

    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val channels = listOf(
                NotificationChannel(
                    TIMER_ONGOING,
                    context.getString(R.string.channel_timer_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.channel_timer_desc)
                    setShowBadge(false)
                },
                NotificationChannel(
                    TIMER_ALERT,
                    context.getString(R.string.channel_timer_alert_name),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.channel_timer_alert_desc)
                },
                NotificationChannel(
                    BLOCKER,
                    context.getString(R.string.channel_blocker_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.channel_blocker_desc)
                    setShowBadge(false)
                },
            )
            nm.createNotificationChannels(channels)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun mainActivityIntent(context: Context, openTab: String = "focus"): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", openTab)
        }
        return PendingIntent.getActivity(
            context,
            openTab.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun scheduleTimerEndAlarm(context: Context, triggerAtWallClockMillis: Long, mode: SessionMode) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            putExtra("mode", mode.name)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_ALARM_END,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Uses standard setAndAllowWhileIdle without requiring exact alarm restricted permissions
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallClockMillis, pi)
    }

    fun cancelTimerEndAlarm(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, TimerAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_ALARM_END,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(pi)
    }
}

class FocusNotificationDispatcher(private val context: Context) {
    private val appContext = context.applicationContext

    fun showRunningTimer(mode: SessionMode, targetEndWallClockMillis: Long, contextLabel: String?) {
        FocusNotificationChannels.ensureCreated(appContext)
        if (!FocusNotificationChannels.canPostNotifications(appContext)) return

        val title = if (mode == SessionMode.FOCUS) {
            appContext.getString(R.string.notif_focus_running)
        } else {
            appContext.getString(R.string.notif_break_running)
        }
        val text = contextLabel?.takeIf { it.isNotBlank() } ?: mode.label

        val notification = NotificationCompat.Builder(appContext, FocusNotificationChannels.TIMER_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setWhen(targetEndWallClockMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(FocusNotificationChannels.mainActivityIntent(appContext, "focus"))
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext)
                .notify(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING, notification)
        }
    }

    fun cancelRunningTimer() {
        runCatching {
            NotificationManagerCompat.from(appContext)
                .cancel(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING)
        }
    }

    fun showSessionFinished(mode: SessionMode) {
        FocusNotificationChannels.ensureCreated(appContext)
        if (!FocusNotificationChannels.canPostNotifications(appContext)) return

        val title = if (mode == SessionMode.FOCUS) {
            appContext.getString(R.string.notif_focus_finished_title)
        } else {
            appContext.getString(R.string.notif_break_finished_title)
        }
        val body = if (mode == SessionMode.FOCUS) {
            appContext.getString(R.string.notif_focus_finished_body)
        } else {
            appContext.getString(R.string.notif_break_finished_body)
        }

        val notification = NotificationCompat.Builder(appContext, FocusNotificationChannels.TIMER_ALERT)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(FocusNotificationChannels.mainActivityIntent(appContext, "focus"))
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext)
                .notify(FocusNotificationChannels.NOTIF_ID_TIMER_ALERT, notification)
        }
    }

    fun showDistractionAlert(appLabel: String) {
        FocusNotificationChannels.ensureCreated(appContext)
        if (!FocusNotificationChannels.canPostNotifications(appContext)) return

        val notification = NotificationCompat.Builder(appContext, FocusNotificationChannels.TIMER_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(appContext.getString(R.string.notif_distraction_title))
            .setContentText("$appLabel — ${appContext.getString(R.string.notif_distraction_body)}")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(FocusNotificationChannels.mainActivityIntent(appContext, "focus"))
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext)
                .notify(FocusNotificationChannels.NOTIF_ID_DISTRACTION_ALERT, notification)
        }
    }
}
