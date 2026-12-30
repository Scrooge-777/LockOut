package com.lockout.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.lockout.app.LockOutApp
import com.lockout.app.MainActivity
import com.lockout.app.R
import com.lockout.app.domain.BlockingFeaturesMath
import com.lockout.app.domain.EffectiveLimitResolver
import com.lockout.app.domain.LockEvaluation
import com.lockout.app.domain.PermissionChecker
import com.lockout.app.domain.StatsCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LockOutWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = runCatching { goAsync() }.getOrNull()
        updateWidgetsAsync(context, appWidgetManager, appWidgetIds) {
            runCatching { pendingResult?.finish() }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, LockOutWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val pendingResult = runCatching { goAsync() }.getOrNull()
                updateWidgetsAsync(context, mgr, ids) {
                    runCatching { pendingResult?.finish() }
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.lockout.app.ACTION_WIDGET_REFRESH"

        private data class RowIds(
            val containerId: Int,
            val nameId: Int,
            val statusId: Int,
            val barLimeId: Int,
            val barAmberId: Int,
            val barRedId: Int
        )

        private val ROWS = listOf(
            RowIds(R.id.widget_row1, R.id.widget_row1_name, R.id.widget_row1_status, R.id.widget_row1_bar_lime, R.id.widget_row1_bar_amber, R.id.widget_row1_bar_red),
            RowIds(R.id.widget_row2, R.id.widget_row2_name, R.id.widget_row2_status, R.id.widget_row2_bar_lime, R.id.widget_row2_bar_amber, R.id.widget_row2_bar_red),
            RowIds(R.id.widget_row3, R.id.widget_row3_name, R.id.widget_row3_status, R.id.widget_row3_bar_lime, R.id.widget_row3_bar_amber, R.id.widget_row3_bar_red)
        )

        fun requestUpdate(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, LockOutWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                updateWidgetsAsync(context, mgr, ids)
            }
        }

        private fun updateWidgetsAsync(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
            onDone: (() -> Unit)? = null
        ) {
            val app = context.applicationContext as? LockOutApp
            if (app == null) {
                onDone?.invoke()
                return
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val epochDay = app.clockGuard.currentEpochDay()
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val nowWall = app.clockGuard.currentEpochMillis(elapsedNowMs = nowElapsed)

                    // Ensure today's usage snapshot is fresh before rendering
                    val summary = runCatching { app.usageTracker.refreshTodayUsage() }.getOrNull()
                    val overview = StatsCalculator.computeOverview(app.database, epochDay)
                    val totalMs = summary?.totalForegroundMillis
                        ?: app.database.dailyUsageDao().getForDay(epochDay).sumOf { it.foregroundMillis }
                    val totalText = "${WidgetFormatter.formatCompactDuration(totalMs)} today"
                    val streakText = "● ${overview.currentStreakDays}d streak"

                    // Status line: Focus Now active > missing permissions > hidden
                    val focusRemMs = BlockingFeaturesMath.focusRemainingMillis(
                        app.prefs.focusActiveUntilElapsedMs,
                        app.prefs.focusActiveUntilWallMs,
                        nowElapsed,
                        nowWall
                    )
                    val perms = PermissionChecker.inspect(context)
                    val presetPrimaryInt = com.lockout.app.ui.theme.themeSpecFor(app.prefs.themePreset).darkPrimaryArgb.toInt()
                    val statusLine: Pair<String, Int>? = when {
                        focusRemMs > 0L -> "● Focus Now · ${(focusRemMs / 60_000L).toInt().coerceAtLeast(1)}m left" to presetPrimaryInt
                        !perms.usageAccessGranted || !perms.accessibilityEnabled -> "⚠ Protection paused — tap to fix" to Color.parseColor("#FFB84D")
                        else -> null
                    }

                    val rules = app.database.appRuleDao().getAll()
                    val groups = app.database.appGroupDao().getGroups()
                    val members = app.database.appGroupDao().getAllMembers()
                    val usageByPkg = app.database.dailyUsageDao().getForDay(epochDay)
                        .associate { it.packageName to it.foregroundMillis }
                    val memberPkgs = members.map { it.packageName }.toSet()
                    val allPkgs = (rules.filter { it.isEnabled }.map { it.packageName } + memberPkgs).toSet()
                    val effectiveMap = EffectiveLimitResolver.resolveAll(
                        packageNames = allPkgs,
                        rules = rules,
                        groups = groups,
                        members = members,
                        usageByPkg = usageByPkg
                    )
                    val labelsByPkg = rules.associate { it.packageName to it.appLabel }

                    val appRows = mutableListOf<WidgetAppRowData>()
                    for ((pkg, eff) in effectiveMap.entries.filter { it.value.hasAnyRestriction }.take(3)) {
                        val eval = app.engine.evaluatePackage(pkg)
                        val isLocked = eval is LockEvaluation.Locked
                        val remMs = when (eval) {
                            is LockEvaluation.Locked -> 0L
                            is LockEvaluation.Allowed -> eval.minRemainingMillis ?: eff.effectiveRemainingMillis
                        }
                        val label = labelsByPkg[pkg] ?: resolveLabel(context, pkg)
                        appRows.add(
                            WidgetFormatter.buildRow(
                                appLabel = label,
                                isLocked = isLocked,
                                remainingMillis = remMs,
                                limitMinutes = eff.effectiveDailyLimitMinutes,
                                badgeFallback = eff.badgeLabel()
                            )
                        )
                    }

                    val openAppPi = PendingIntent.getActivity(
                        context,
                        101,
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val openBreakdownPi = PendingIntent.getActivity(
                        context,
                        102,
                        Intent(context, MainActivity::class.java).apply {
                            putExtra(MainActivity.EXTRA_OPEN_BREAKDOWN, true)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val refreshPi = PendingIntent.getBroadcast(
                        context,
                        103,
                        Intent(context, LockOutWidgetProvider::class.java).apply { action = ACTION_REFRESH },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    for (id in appWidgetIds) {
                        val views = RemoteViews(context.packageName, R.layout.widget_lockout).apply {
                            setTextColor(R.id.widget_title, presetPrimaryInt)
                            setTextColor(R.id.widget_streak, presetPrimaryInt)
                            setTextViewText(R.id.widget_total_time, totalText)
                            setTextViewText(R.id.widget_streak, streakText)
                            setOnClickPendingIntent(R.id.widget_root, openAppPi)
                            setOnClickPendingIntent(R.id.widget_total_tap, openBreakdownPi)
                            setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

                            if (statusLine != null) {
                                setViewVisibility(R.id.widget_status_line, View.VISIBLE)
                                setTextViewText(R.id.widget_status_line, statusLine.first)
                                setTextColor(R.id.widget_status_line, statusLine.second)
                            } else {
                                setViewVisibility(R.id.widget_status_line, View.GONE)
                            }

                            setViewVisibility(R.id.widget_empty, if (appRows.isEmpty()) View.VISIBLE else View.GONE)

                            ROWS.forEachIndexed { idx, rowIds ->
                                val data = appRows.getOrNull(idx)
                                if (data == null) {
                                    setViewVisibility(rowIds.containerId, View.GONE)
                                } else {
                                    setViewVisibility(rowIds.containerId, View.VISIBLE)
                                    setTextViewText(rowIds.nameId, data.label)
                                    setTextViewText(rowIds.statusId, data.statusText)
                                    val statusColor = when (data.tier) {
                                        WidgetTier.LIME -> presetPrimaryInt
                                        WidgetTier.AMBER -> Color.parseColor("#FFB84D")
                                        WidgetTier.RED -> Color.parseColor("#FF5C72")
                                    }
                                    setTextColor(rowIds.statusId, statusColor)

                                    setViewVisibility(rowIds.barLimeId, if (data.tier == WidgetTier.LIME) View.VISIBLE else View.GONE)
                                    setViewVisibility(rowIds.barAmberId, if (data.tier == WidgetTier.AMBER) View.VISIBLE else View.GONE)
                                    setViewVisibility(rowIds.barRedId, if (data.tier == WidgetTier.RED) View.VISIBLE else View.GONE)

                                    val activeBar = when (data.tier) {
                                        WidgetTier.LIME -> rowIds.barLimeId
                                        WidgetTier.AMBER -> rowIds.barAmberId
                                        WidgetTier.RED -> rowIds.barRedId
                                    }
                                    setProgressBar(activeBar, 100, data.progressPercent, false)
                                }
                            }
                        }
                        appWidgetManager.updateAppWidget(id, views)
                    }
                } finally {
                    onDone?.invoke()
                }
            }
        }

        private fun resolveLabel(context: Context, pkg: String): String {
            return runCatching {
                val pm = context.packageManager
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(pkg, android.content.pm.PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
                pm.getApplicationLabel(info).toString()
            }.getOrDefault(pkg)
        }
    }
}
