package com.lockout.app.ui.today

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.domain.AppUsageSnapshot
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
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    summary: TodayUsageSummary?,
    statsOverview: StatsOverview?,
    rules: List<AppRuleEntity>,
    permissions: PermissionChecklistState,
    protectionCheckEnabled: Boolean,
    onOpenSettings: () -> Unit,
    onInspectApp: (String, String) -> Unit,
    onOpenLimitsTab: () -> Unit,
    onFixPermissions: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val apps = summary?.apps.orEmpty()
    val usageByPkg = apps.associateBy { it.packageName }
    val activeRules = rules.filter { it.isEnabled && it.dailyLimitMinutes != null }

    val topForRing = apps.take(5)
    val otherMs = apps.drop(5).sumOf { it.foregroundMillis }
    val ringSegments = buildList {
        topForRing.forEachIndexed { idx, app ->
            add(RingSegment(app.foregroundMillis.toFloat(), QuietRingPalette[idx]))
        }
        if (otherMs > 0L) {
            add(RingSegment(otherMs.toFloat(), QuietRingPalette.last()))
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text("Today", style = MaterialTheme.typography.headlineMedium) },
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
                start = 24.dp,
                end = 24.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (protectionCheckEnabled) {
                val missing = buildList {
                    if (!permissions.usageAccessGranted) add("Usage Access")
                    if (!permissions.overlayGranted) add("Display Over Apps")
                    if (!permissions.batteryUnrestricted) add("Samsung Unrestricted Battery")
                    if (!permissions.accessibilityEnabled) add("Accessibility")
                    if (!permissions.notificationListenerEnabled) add("Notifications")
                    if (!permissions.deviceAdminEnabled) add("Device Admin")
                }
                if (missing.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable(onClick = onFixPermissions)
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Protection warning",
                                    style = MaterialTheme.typography.titleMedium,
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

            // Streak pill + Thick multi-colour ring + yesterday comparison
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val streak = statsOverview?.currentStreakDays ?: 0
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "${formatDayCount(streak)} streak",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    QuietRingChart(
                        segments = ringSegments,
                        modifier = Modifier.size(184.dp),
                        strokeWidth = 20.dp
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatQuietDuration(summary?.totalForegroundMillis ?: 0L),
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "screen time",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = diffText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Limited apps cards with 10dp bar
            if (activeRules.isNotEmpty()) {
                item {
                    Text(text = "Limited apps", style = MaterialTheme.typography.titleLarge)
                }
                items(activeRules, key = { "limit_${it.packageName}" }) { rule ->
                    val usedMs = usageByPkg[rule.packageName]?.foregroundMillis ?: 0L
                    val limitMs = (rule.dailyLimitMinutes ?: 0) * 60_000L
                    val leftMs = (limitMs - usedMs).coerceAtLeast(0L)
                    ElectricLimitedAppCard(
                        packageName = rule.packageName,
                        appLabel = rule.appLabel,
                        usedMillis = usedMs,
                        limitMillis = limitMs,
                        leftMillis = leftMs,
                        onClick = { onInspectApp(rule.packageName, rule.appLabel) }
                    )
                }
            }

            // "+ New limit" pill button (54dp)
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

            // Most used top 5
            val top5 = apps.take(5)
            if (top5.isNotEmpty()) {
                item {
                    Text(text = "Most used", style = MaterialTheme.typography.titleLarge)
                }
                items(top5, key = { "top_${it.packageName}" }) { app ->
                    MostUsedAppRow(
                        app = app,
                        onInspect = { onInspectApp(app.packageName, app.appLabel) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ElectricLimitedAppCard(
    packageName: String,
    appLabel: String,
    usedMillis: Long,
    limitMillis: Long,
    leftMillis: Long,
    onClick: () -> Unit
) {
    val progress = if (limitMillis > 0L) (usedMillis.toFloat() / limitMillis.toFloat()).coerceIn(0f, 1f) else 0f
    val barColor = when {
        leftMillis <= 0L -> ElectricLocked
        leftMillis < 5 * 60_000L -> ElectricAmber
        else -> ElectricLime
    }
    val statusText = if (leftMillis <= 0L) "Locked" else "${formatQuietDuration(leftMillis)} left"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconImage(packageName = packageName, contentDescription = appLabel, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = appLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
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
    onInspect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onInspect)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconImage(packageName = app.packageName, contentDescription = app.appLabel, size = 36.dp)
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
        TextButton(
            onClick = onInspect,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text("Set limit", style = MaterialTheme.typography.labelMedium)
        }
    }
}
