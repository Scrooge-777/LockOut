package com.lockout.app.ui.today

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.domain.AppUsageSnapshot
import com.lockout.app.domain.LiveTimerMath
import com.lockout.app.domain.NeverLockAllowlist
import com.lockout.app.domain.PermissionChecklistState
import com.lockout.app.domain.StatsOverview
import com.lockout.app.domain.TodayUsageSummary
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.QuietRingChart
import com.lockout.app.ui.components.RingSegment
import com.lockout.app.ui.components.formatDayCount
import com.lockout.app.ui.components.formatQuietDuration
import com.lockout.app.ui.theme.ElectricAmber
import com.lockout.app.ui.theme.ElectricLime
import com.lockout.app.ui.theme.ElectricLocked
import com.lockout.app.ui.theme.QuietRingPalette
import java.time.ZoneId
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    summary: TodayUsageSummary?,
    statsOverview: StatsOverview?,
    rules: List<AppRuleEntity>,
    permissions: PermissionChecklistState,
    protectionCheckEnabled: Boolean,
    debugUnlocked: Boolean = false,
    debugUnlockRemainingMillis: Long = 0L,
    usageCapturedElapsedMs: Long = 0L,
    nowElapsedMs: Long = 0L,
    nowEpochMs: Long = System.currentTimeMillis(),
    activeForegroundPackage: String? = null,
    onResumeFromDebug: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onInspectApp: (String, String) -> Unit,
    onOpenLimitsTab: () -> Unit,
    onFixPermissions: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val apps = summary?.apps.orEmpty()
    val usageByPkg = apps.associateBy { it.packageName }
    val activeRules = rules.filter { it.isEnabled && it.dailyLimitMinutes != null }

    val topForRing = apps.take(4)
    val otherMs = apps.drop(4).sumOf { it.foregroundMillis }
    val legendEntries = buildList {
        topForRing.forEachIndexed { idx, app ->
            add(Triple(app.appLabel, app.foregroundMillis, QuietRingPalette[idx]))
        }
        if (otherMs > 0L) {
            add(Triple("Other", otherMs, QuietRingPalette.last()))
        }
    }
    val ringSegments = legendEntries.map { (_, ms, color) -> RingSegment(ms.toFloat(), color) }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Today", style = MaterialTheme.typography.headlineMedium)
                        val streak = statsOverview?.currentStreakDays ?: 0
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${formatDayCount(streak)} streak",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                        Icon(imageVector = Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = bottomPadding.calculateBottomPadding() + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (com.lockout.app.BuildConfig.DEBUG && debugUnlocked) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(ElectricAmber.copy(alpha = 0.16f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (debugUnlockRemainingMillis > 0L) {
                                "DEBUG: Locks paused · ${LiveTimerMath.formatMmSs(debugUnlockRemainingMillis)}"
                            } else {
                                "DEBUG: Locks are paused"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = ElectricAmber
                        )
                        TextButton(onClick = onResumeFromDebug) { Text("Stop") }
                    }
                }
            }

            if (protectionCheckEnabled) {
                val missing = buildList {
                    if (!permissions.usageAccessGranted) add("Usage Access")
                    if (!permissions.overlayGranted) add("Overlay")
                    if (!permissions.batteryUnrestricted) add("Battery")
                    if (!permissions.accessibilityEnabled) add("Accessibility")
                    if (!permissions.notificationListenerEnabled) add("Notifications")
                    if (!permissions.deviceAdminEnabled) add("Admin")
                }
                if (missing.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable(onClick = onFixPermissions)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Protection warning",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ElectricAmber
                                )
                                Text(
                                    text = "Off: ${missing.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = onFixPermissions) { Text("Fix") }
                        }
                    }
                }
            }

            // Compact Ring + Legend Card (less empty space)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        QuietRingChart(
                            segments = ringSegments,
                            modifier = Modifier.size(152.dp),
                            strokeWidth = 16.dp
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = formatQuietDuration(summary?.totalForegroundMillis ?: 0L),
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "today",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Ring Legend
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (legendEntries.isEmpty()) {
                                Text(
                                    text = "No usage yet today",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                legendEntries.forEach { (label, ms, color) ->
                                    LegendRow(label = label, duration = formatQuietDuration(ms), dotColor = color)
                                }
                            }
                        }
                    }

                    val yesterdayMs = statsOverview?.yesterdayTotalForegroundMillis ?: 0L
                    val todayMs = summary?.totalForegroundMillis ?: 0L
                    if (yesterdayMs > 0L) {
                        val diffMs = todayMs - yesterdayMs
                        val diffText = when {
                            abs(diffMs) < 60_000L -> "Same as yesterday"
                            diffMs < 0L -> "${formatQuietDuration(-diffMs)} less than yesterday"
                            else -> "${formatQuietDuration(diffMs)} more than yesterday"
                        }
                        Text(
                            text = diffText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (activeRules.isNotEmpty()) {
                item {
                    Text(text = "Limited apps", style = MaterialTheme.typography.titleLarge)
                }
                items(activeRules, key = { "limit_${it.packageName}" }) { rule ->
                    val baseUsedMs = usageByPkg[rule.packageName]?.foregroundMillis ?: 0L
                    val isAppActive = activeForegroundPackage == rule.packageName
                    val usedMs = LiveTimerMath.computeLiveUsedMillis(
                        baseUsedMillis = baseUsedMs,
                        baseCapturedElapsedMs = usageCapturedElapsedMs,
                        nowElapsedMs = nowElapsedMs,
                        isAppActiveNow = isAppActive
                    )
                    val limitMs = (rule.dailyLimitMinutes ?: 0) * 60_000L
                    val leftMs = (limitMs - usedMs).coerceAtLeast(0L)
                    val unlockInMs = if (leftMs <= 0L) {
                        LiveTimerMath.remainingUntilMidnightMillis(nowEpochMs, ZoneId.systemDefault())
                    } else 0L
                    ElectricLimitedAppCard(
                        packageName = rule.packageName,
                        appLabel = rule.appLabel,
                        usedMillis = usedMs,
                        limitMillis = limitMs,
                        leftMillis = leftMs,
                        unlockInMillis = unlockInMs,
                        isActiveNow = isAppActive,
                        onClick = { onInspectApp(rule.packageName, rule.appLabel) }
                    )
                }
            }

            if (activeRules.isEmpty()) {
                item {
                    Text(
                        text = "Tap + New limit to start protecting your focus.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Button(
                    onClick = onOpenLimitsTab,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text("+ New limit", style = MaterialTheme.typography.labelLarge)
                }
            }

            val top5 = apps.take(5)
            if (top5.isNotEmpty()) {
                item {
                    Text(text = "Most used", style = MaterialTheme.typography.titleLarge)
                }
                items(top5, key = { "top_${it.packageName}" }) { app ->
                    val isNeverLock = remember(app.packageName) {
                        NeverLockAllowlist.isNeverLock(context, app.packageName)
                    }
                    MostUsedAppRow(
                        app = app,
                        isNeverLock = isNeverLock,
                        onInspect = { onInspectApp(app.packageName, app.appLabel) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendRow(label: String, duration: String, dotColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = duration,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ElectricLimitedAppCard(
    packageName: String,
    appLabel: String,
    usedMillis: Long,
    limitMillis: Long,
    leftMillis: Long,
    unlockInMillis: Long,
    isActiveNow: Boolean,
    onClick: () -> Unit
) {
    val targetProgress = if (limitMillis > 0L) (usedMillis.toFloat() / limitMillis.toFloat()).coerceIn(0f, 1f) else 0f
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "liveBarProgress"
    )
    val barColor = when {
        leftMillis <= 0L -> ElectricLocked
        leftMillis < 5 * 60_000L -> ElectricAmber
        else -> ElectricLime
    }
    val statusText = when {
        leftMillis <= 0L -> "Unlocks in ${LiveTimerMath.formatHms(unlockInMillis)}"
        isActiveNow -> "${LiveTimerMath.formatHms(leftMillis)} left · live"
        else -> "${LiveTimerMath.formatHms(leftMillis)} left"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconImage(packageName = packageName, contentDescription = appLabel, size = 34.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = appLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (leftMillis <= 0L) ElectricLocked else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
private fun MostUsedAppRow(
    app: AppUsageSnapshot,
    isNeverLock: Boolean,
    onInspect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .then(if (isNeverLock) Modifier else Modifier.clickable(onClick = onInspect))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconImage(packageName = app.packageName, contentDescription = app.appLabel, size = 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appLabel,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatQuietDuration(app.foregroundMillis),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isNeverLock) {
            Text(
                text = "Always allowed",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            TextButton(
                onClick = onInspect,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Set limit", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
