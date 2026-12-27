package com.lockout.app.domain

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.lockout.app.MainActivity

object NotificationHelper {
    const val CHANNEL_SERVICE = "lockout_monitor_service"
    const val CHANNEL_WARNINGS = "lockout_warnings"
    const val CHANNEL_REPORTS = "lockout_reports"
    const val CHANNEL_NEW_APP = "lockout_new_app"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SERVICE,
                "LockOut Guard",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Keeps app limits active in the background."
                setShowBadge(false)
            }
        )

        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_WARNINGS,
                "Limit Warnings",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "5-minute and 1-minute warnings before an app locks."
            }
        )

        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REPORTS,
                "Daily & Weekly Reports",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily and weekly screen time summaries."
            }
        )

        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_NEW_APP,
                "New App Installed",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Prompts to set a limit when a new app is installed."
            }
        )
    }

    fun buildMonitorNotification(context: Context): android.app.Notification {
        val intent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("LockOut active")
            .setContentText("App limits are protected")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(intent)
            .build()
    }

    fun showTimeWarning(context: Context, appLabel: String, minutesLeft: Int, packageName: String) {
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = NotificationCompat.Builder(context, CHANNEL_WARNINGS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("$appLabel: ${minutesLeft}m left")
            .setContentText("Your limit will lock $appLabel in $minutesLeft minute${if (minutesLeft == 1) "" else "s"}.")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        nm.notify(("warn_$packageName").hashCode(), n)
    }

    fun showAutoReduceTomorrow(context: Context, name: String, newLimitMinutes: Int, key: String) {
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = NotificationCompat.Builder(context, CHANNEL_REPORTS)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("$name limit reduces tomorrow")
            .setContentText("At midnight, $name drops to ${newLimitMinutes}m/day.")
            .setAutoCancel(true)
            .build()
        nm.notify(("ar_$key").hashCode(), n)
    }

    fun showNewAppPrompt(context: Context, appLabel: String, packageName: String) {
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("new_app_pkg", packageName)
            putExtra("new_app_label", appLabel)
        }
        val pi = PendingIntent.getActivity(
            context,
            packageName.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(context, CHANNEL_NEW_APP)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("New app installed: $appLabel")
            .setContentText("Tap to set a daily limit in LockOut.")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        nm.notify(("new_$packageName").hashCode(), n)
    }

    fun showSummaryReport(context: Context, title: String, body: String, id: Int) {
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val pi = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, CHANNEL_REPORTS)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(id, n)
    }
}
