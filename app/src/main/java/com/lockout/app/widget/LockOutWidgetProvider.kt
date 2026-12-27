package com.lockout.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.lockout.app.LockOutApp
import com.lockout.app.MainActivity
import com.lockout.app.R
import com.lockout.app.domain.LockEvaluation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LockOutWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    companion object {
        fun requestUpdate(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, LockOutWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                updateWidgets(context, mgr, ids)
            }
        }

        private fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val app = context.applicationContext as? LockOutApp ?: return
            CoroutineScope(Dispatchers.IO).launch {
                val epochDay = app.clockGuard.currentEpochDay()
                val overview = com.lockout.app.domain.StatsCalculator.computeOverview(app.database, epochDay)
                val streakText = if (overview.currentStreakDays == 1) "1 day streak" else "${overview.currentStreakDays} days streak"

                val rules = app.database.appRuleDao().getAll().filter { it.isEnabled && it.dailyLimitMinutes != null }
                val lines = mutableListOf<String>()
                for (rule in rules.take(4)) {
                    val eval = app.engine.evaluatePackage(rule.packageName)
                    val status = when (eval) {
                        is LockEvaluation.Locked -> "Locked"
                        is LockEvaluation.Allowed -> {
                            val remMin = ((eval.minRemainingMillis ?: 0L) / 60_000L).toInt()
                            "${remMin}m left"
                        }
                    }
                    lines.add("${rule.appLabel}: $status")
                }
                val body = if (lines.isEmpty()) "No active limits yet" else lines.joinToString("\n")

                val pi = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE
                )

                for (id in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_lockout).apply {
                        setTextViewText(R.id.widget_streak, streakText)
                        setTextViewText(R.id.widget_body, body)
                        setOnClickPendingIntent(R.id.widget_root, pi)
                    }
                    appWidgetManager.updateAppWidget(id, views)
                }
            }
        }
    }
}
