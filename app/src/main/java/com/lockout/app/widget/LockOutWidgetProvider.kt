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

                val rules = app.database.appRuleDao().getAll()
                val groups = app.database.appGroupDao().getGroups()
                val members = app.database.appGroupDao().getAllMembers()
                val usageByPkg = app.database.dailyUsageDao().getForDay(epochDay)
                    .associate { it.packageName to it.foregroundMillis }
                val memberPkgs = members.map { it.packageName }.toSet()
                val allPkgs = (rules.filter { it.isEnabled }.map { it.packageName } + memberPkgs).toSet()
                val effectiveMap = com.lockout.app.domain.EffectiveLimitResolver.resolveAll(
                    packageNames = allPkgs,
                    rules = rules,
                    groups = groups,
                    members = members,
                    usageByPkg = usageByPkg
                )
                val labelsByPkg = rules.associate { it.packageName to it.appLabel }

                val lines = mutableListOf<String>()
                for ((pkg, eff) in effectiveMap.entries.filter { it.value.hasAnyRestriction }.take(4)) {
                    val eval = app.engine.evaluatePackage(pkg)
                    val status = when (eval) {
                        is LockEvaluation.Locked -> "Locked"
                        is LockEvaluation.Allowed -> {
                            val remMs = eval.minRemainingMillis ?: eff.effectiveRemainingMillis
                            if (remMs != null) "${(remMs / 60_000L).toInt()}m left" else eff.badgeLabel()
                        }
                    }
                    val label = labelsByPkg[pkg] ?: runCatching {
                        val pm = context.packageManager
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    }.getOrDefault(pkg)
                    lines.add("$label: $status")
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
