package com.lockout.app.ui.today

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.domain.AppUsageSnapshot
import com.lockout.app.domain.EffectiveLimitResolver
import com.lockout.app.domain.LiveTimerMath
import com.lockout.app.domain.NeverLockAllowlist
import com.lockout.app.domain.PermissionChecklistState
import com.lockout.app.domain.StatsOverview
import com.lockout.app.domain.TodayUsageSummary
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.QuietRingChart
import com.lockout.app.ui.components.RingSegment
import com.lockout.app.ui.components.formatQuietDuration
import com.lockout.app.ui.components.v2Card
import com.lockout.app.ui.theme.ElectricAmber
import com.lockout.app.ui.theme.ElectricLocked
import com.lockout.app.ui.theme.QuietRingPalette
import java.time.ZoneId
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    summary: TodayUsageSummary?,
    statsOverview: StatsOverview?,
    yesterdaySameTimeMillis: Long? = null,
    rules: List<AppRuleEntity>,
    groups: List<AppGroupEntity> = emptyList(),
    groupMembers: List<AppGroupMemberCrossRef> = emptyList(),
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
    val usageMillisByPkg = apps.associate { it.packageName to it.foregroundMillis }
    val candidateLimitedPkgs = (rules.filter { it.isEnabled }.map { it.packageName } +
        groupMembers.map { it.packageName }).toSet()
    val effectiveMap = EffectiveLimitResolver.resolveAll(
        packageNames = candidateLimitedPkgs,
        rules = rules,
        groups = groups,
        members = groupMembers,
        usageByPkg = usageMillisByPkg
    )
    val activeEffective = effectiveMap.values.filter { it.effectiveDailyLimitMinutes != null }
    val rulesByPkg = rules.associateBy { it.packageName }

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
    val streak = statsOverview?.currentStreakDays ?: 0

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
                    Text(
                        text = "Today",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    // Streak badge pill matching v2.0 mockup
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = "${streak}d streak",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                top = innerPadding.calculateTopPadding() + 6.dp,
                bottom = bottomPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (com.lockout.app.BuildConfig.DEBUG && debugUnlocked) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(ElectricAmber.copy(alpha = 0.14f))
                            .border(1.dp, ElectricAmber.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (debugUnlockRemainingMillis > 0L) {
                                "DEBUG: Locks paused · ${LiveTimerMath.formatMmSs(debugUnlockRemainingMillis)}"
                            } else {
                                "DEBUG: Locks are paused"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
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
                                .v2Card(18.dp)
                                .clickable(onClick = onFixPermissions)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Protection warning",
                                    style = MaterialTheme.typography.labelLarge,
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

            // Hero Bento Ring Card (exact v2.0 layout)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .v2Card(24.dp)
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    QuietRingChart(
                        segments = ringSegments,
                        modifier = Modifier.size(168.dp),
                        strokeWidth = 15.dp
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatQuietDuration(summary?.totalForegroundMillis ?: 0L),
                                fontSize = 26.sp,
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

                    // P2: App names + durations + Other inside ring legend
                    if (legendEntries.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            legendEntries.forEach { (label, ms, color) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = formatQuietDuration(ms),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // P2: Delta pill comparing today vs yesterday up to the same time of day
                    val yesterdayMs = yesterdaySameTimeMillis ?: statsOverview?.yesterdayTotalForegroundMillis ?: 0L
                    val todayMs = summary?.totalForegroundMillis ?: 0L
                    if (yesterdayMs > 0L) {
                        val diffMs = todayMs - yesterdayMs
                        val isLess = diffMs <= 0L
                        val suffix = if (yesterdaySameTimeMillis != null) "by now yesterday" else "vs yesterday"
                        val diffLabel = when {
                            abs(diffMs) < 60_000L -> "Same as $suffix"
                            isLess -> "↓ ${formatQuietDuration(-diffMs)} vs $suffix"
                            else -> "↑ ${formatQuietDuration(diffMs)} vs $suffix"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = diffLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isLess) MaterialTheme.colorScheme.primary else ElectricLocked
                            )
                        }
                    }
                }
            }

            if (activeEffective.isNotEmpty()) {
                item {
                    SectionLabel("LIMITED APPS")
                }
                items(activeEffective, key = { "limit_${it.packageName}" }) { eff ->
                    val pkg = eff.packageName
                    val appLabel = rulesByPkg[pkg]?.appLabel ?: usageByPkg[pkg]?.appLabel ?: pkg
                    val baseUsedMs = usageByPkg[pkg]?.foregroundMillis ?: 0L
                    val isAppActive = activeForegroundPackage == pkg
                    val usedMs = LiveTimerMath.computeLiveUsedMillis(
                        baseUsedMillis = baseUsedMs,
                        baseCapturedElapsedMs = usageCapturedElapsedMs,
                        nowElapsedMs = nowElapsedMs,
                        isAppActiveNow = isAppActive
                    )
                    val limitMs = (eff.effectiveDailyLimitMinutes ?: 0) * 60_000L
                    val deltaSinceCapture = (usedMs - baseUsedMs).coerceAtLeast(0L)
                    val leftMs = ((eff.effectiveRemainingMillis ?: (limitMs - usedMs)) - deltaSinceCapture).coerceAtLeast(0L)
                    val unlockInMs = if (leftMs <= 0L) {
                        LiveTimerMath.remainingUntilMidnightMillis(nowEpochMs, ZoneId.systemDefault())
                    } else 0L
                    val displayLabel = if (eff.controllingGroupName != null) "$appLabel · ${eff.controllingGroupName}" else appLabel
                    V2LimitedAppCard(
                        packageName = pkg,
                        appLabel = displayLabel,
                        usedMillis = (limitMs - leftMs).coerceAtLeast(0L),
                        limitMillis = limitMs,
                        leftMillis = leftMs,
                        unlockInMillis = unlockInMs,
                        isActiveNow = isAppActive,
                        onClick = { onInspectApp(pkg, appLabel) }
                    )
                }
            } else {
                item {
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = onOpenLimitsTab,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text("+ New limit", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            val top5 = apps.take(5)
            if (top5.isNotEmpty()) {
                item {
                    SectionLabel("MOST USED")
                }
                items(top5, key = { "top_${it.packageName}" }) { app ->
                    val isNeverLock = remember(app.packageName) {
                        NeverLockAllowlist.isNeverLock(context, app.packageName)
                    }
                    val eff = effectiveMap[app.packageName]
                    MostUsedAppRow(
                        app = app,
                        isNeverLock = isNeverLock,
                        effectiveLimit = eff,
                        onInspect = { onInspectApp(app.packageName, app.appLabel) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, start = 2.dp)
    )
}

@Composable
private fun V2LimitedAppCard(
    packageName: String,
    appLabel: String,
    usedMillis: Long,
    limitMillis: Long,
    leftMillis: Long,
    unlockInMillis: Long,
    isActiveNow: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val noAnim = remember(context) { com.lockout.app.ui.components.areAnimationsRemoved(context) }
    val targetProgress = if (limitMillis > 0L) (usedMillis.toFloat() / limitMillis.toFloat()).coerceIn(0f, 1f) else 0f
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = if (noAnim) tween(0) else tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "liveBarProgress"
    )
    val barColor = when {
        leftMillis <= 0L -> ElectricLocked
        leftMillis < 5 * 60_000L -> ElectricAmber
        else -> MaterialTheme.colorScheme.primary
    }
    val statusText = when {
        leftMillis <= 0L -> "Unlocks ${LiveTimerMath.formatHms(unlockInMillis)}"
        isActiveNow -> "${LiveTimerMath.formatHms(leftMillis)} left · live"
        else -> "${LiveTimerMath.formatHms(leftMillis)} left"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .v2Card(20.dp)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconImage(packageName = packageName, contentDescription = appLabel, size = 36.dp, cornerRadius = 10.dp)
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
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = if (leftMillis <= 0L) ElectricLocked else MaterialTheme.colorScheme.onSurface
            )
        }
        // Slim glowing rounded bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = progress.coerceAtLeast(0.02f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun MostUsedAppRow(
    app: AppUsageSnapshot,
    isNeverLock: Boolean,
    effectiveLimit: com.lockout.app.domain.EffectiveAppLimit?,
    onInspect: () -> Unit
) {
    val hasLimit = effectiveLimit?.effectiveDailyLimitMinutes != null
    val limitMs = (effectiveLimit?.effectiveDailyLimitMinutes ?: 0) * 60_000L
    val leftMs = effectiveLimit?.effectiveRemainingMillis ?: 0L
    val progress = if (limitMs > 0L) ((limitMs - leftMs).toFloat() / limitMs.toFloat()).coerceIn(0.02f, 1f) else 0f
    val barColor = when {
        hasLimit && leftMs <= 0L -> ElectricLocked
        hasLimit && leftMs < 5 * 60_000L -> ElectricAmber
        else -> MaterialTheme.colorScheme.primary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .v2Card(20.dp)
            .then(if (isNeverLock) Modifier else Modifier.clickable(onClick = onInspect))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconImage(packageName = app.packageName, contentDescription = app.appLabel, size = 36.dp, cornerRadius = 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatQuietDuration(app.foregroundMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when {
                isNeverLock -> Text(
                    text = "Always allowed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                hasLimit -> Text(
                    text = if (leftMs <= 0L) "Locked" else "${formatQuietDuration(leftMs)} left",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (leftMs <= 0L) ElectricLocked else MaterialTheme.colorScheme.primary
                )
                else -> TextButton(
                    onClick = onInspect,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Set limit", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (hasLimit && !isNeverLock) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(barColor)
                )
            }
        }
    }
}
