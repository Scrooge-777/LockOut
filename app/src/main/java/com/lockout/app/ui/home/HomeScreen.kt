package com.lockout.app.ui.home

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.BuildConfig
import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.domain.AppUsageSnapshot
import com.lockout.app.domain.PermissionChecklistState
import com.lockout.app.domain.StatsOverview
import com.lockout.app.domain.TodayUsageSummary
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.DonutSegment
import com.lockout.app.ui.components.GlassCard
import com.lockout.app.ui.components.UsageDonutChart
import com.lockout.app.ui.theme.OneUiBlue
import com.lockout.app.ui.theme.OneUiGreen
import com.lockout.app.ui.theme.OneUiGrey
import com.lockout.app.ui.theme.OneUiTeal
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    summary: TodayUsageSummary?,
    statsOverview: StatsOverview?,
    rules: List<AppRuleEntity>,
    groups: List<AppGroupEntity>,
    groupMembers: List<AppGroupMemberCrossRef>,
    permissions: PermissionChecklistState,
    settingsDay: DayOfWeek,
    debugUnlocked: Boolean,
    onToggleDebugUnlock: () -> Unit,
    onRefresh: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenLimits: (String?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    val segmentColors = listOf(OneUiBlue, OneUiTeal, OneUiGreen)

    val apps = summary?.apps.orEmpty()
    val top3 = apps.take(3)
    val otherMs = (apps.drop(3).sumOf { it.foregroundMillis }).coerceAtLeast(0L)
    val donutSegments = buildList {
        top3.forEachIndexed { idx, app ->
            add(DonutSegment(app.foregroundMillis.toFloat(), segmentColors[idx], app.appLabel))
        }
        if (otherMs > 0L) {
            add(DonutSegment(otherMs.toFloat(), OneUiGrey, "Other"))
        }
    }
    var selectedSegment by remember { mutableStateOf<Int?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        text = "LockOut",
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    )
                },
                actions = {
                    IconButton(onClick = onOpenStats) {
                        Icon(Icons.Default.BarChart, contentDescription = "Stats")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hero Glass Card
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Take control of your\ndigital health",
                            color = OneUiBlue,
                            fontSize = 23.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        val streak = statsOverview?.currentStreakDays ?: 0
                        val dayName = settingsDay.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                        Text(
                            text = "Streak: ${streak}d within limits · Unlocks: ${summary?.phoneUnlocks ?: 0} · Settings Day: $dayName",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = { onOpenLimits(null) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFB5B9C0),
                                contentColor = Color(0xFF111111)
                            ),
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .height(46.dp)
                        ) {
                            Text(
                                text = "Dashboard",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }

            // Missing permissions pill if needed
            item {
                val missing = buildList {
                    if (!permissions.usageAccessGranted) add("Usage")
                    if (!permissions.overlayGranted) add("Overlay")
                    if (!permissions.accessibilityEnabled) add("Accessibility")
                    if (!permissions.notificationListenerEnabled) add("Notifications")
                    if (!permissions.deviceAdminEnabled) add("Admin")
                    if (!permissions.batteryUnrestricted) add("Battery")
                }
                if (missing.isNotEmpty()) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp,
                        onClick = onOpenPermissions
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Tap to grant: ${missing.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Fix",
                                fontWeight = FontWeight.Bold,
                                color = OneUiBlue
                            )
                        }
                    }
                }
            }

            // 2. Interactive "Screen time today" Donut Glass Card
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRefresh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Screen time today",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Tap ring",
                                style = MaterialTheme.typography.labelSmall,
                                color = OneUiBlue
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val focusedSeg = selectedSegment?.let { donutSegments.getOrNull(it) }
                                Text(
                                    text = if (focusedSeg != null) {
                                        formatWellbeingDuration(focusedSeg.value.toLong())
                                    } else {
                                        formatWellbeingDuration(summary?.totalForegroundMillis ?: 0L)
                                    },
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (focusedSeg != null) {
                                    Text(
                                        text = focusedSeg.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = focusedSeg.color
                                    )
                                }
                            }
                            UsageDonutChart(
                                segments = donutSegments,
                                selectedIndex = selectedSegment,
                                onSelectIndex = { idx ->
                                    selectedSegment = if (selectedSegment == idx) null else idx
                                },
                                modifier = Modifier.size(124.dp),
                                strokeWidth = 20.dp
                            )
                        }
                        if (top3.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                top3.forEachIndexed { idx, app ->
                                    TopAppWellbeingRow(
                                        app = app,
                                        barColor = segmentColors[idx],
                                        onClick = { onOpenLimits(app.packageName) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. "Most used groups & limits" Glass Card
            item {
                val usageByPkg = apps.associateBy { it.packageName }
                val membersByGroup = groupMembers.groupBy { it.groupId }
                val rulesByPkg = rules.associateBy { it.packageName }

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = if (groups.isNotEmpty()) "Most used app groups" else "Your limited apps",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (groups.isNotEmpty()) {
                            groups.forEachIndexed { idx, grp ->
                                val memberPkgs = membersByGroup[grp.groupId].orEmpty().map { it.packageName }
                                val totalMs = memberPkgs.sumOf { usageByPkg[it]?.foregroundMillis ?: 0L }
                                val labels = memberPkgs.mapNotNull { pkg ->
                                    usageByPkg[pkg]?.appLabel ?: rulesByPkg[pkg]?.appLabel
                                }.joinToString(", ").ifBlank { "${memberPkgs.size} apps" }
                                CategoryBarRow(
                                    title = grp.name,
                                    subtitle = labels,
                                    durationText = formatWellbeingDuration(totalMs),
                                    barColor = segmentColors[idx % segmentColors.size],
                                    onClick = { onOpenLimits(null) }
                                )
                            }
                        } else {
                            val activeRules = rules.filter { it.isEnabled && it.dailyLimitMinutes != null }
                            if (activeRules.isEmpty()) {
                                Text(
                                    text = "Tap any app above or Dashboard to set daily limits.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                activeRules.take(5).forEachIndexed { idx, r ->
                                    val usedMs = usageByPkg[r.packageName]?.foregroundMillis ?: 0L
                                    val limitMs = (r.dailyLimitMinutes ?: 0) * 60_000L
                                    val leftMs = (limitMs - usedMs).coerceAtLeast(0L)
                                    CategoryBarRow(
                                        title = r.appLabel,
                                        subtitle = "Limit ${r.dailyLimitMinutes}m · Left ${formatWellbeingDuration(leftMs)}",
                                        durationText = formatWellbeingDuration(usedMs),
                                        barColor = segmentColors[idx % segmentColors.size],
                                        onClick = { onOpenLimits(r.packageName) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (BuildConfig.DEBUG) {
                item {
                    Button(
                        onClick = onToggleDebugUnlock,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (debugUnlocked) OneUiTeal else MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (debugUnlocked) "DEBUG: Locks Paused (Tap to Resume)"
                            else "DEBUG: Unlock Everything (30m)"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopAppWellbeingRow(
    app: AppUsageSnapshot,
    barColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(barColor)
        )
        Spacer(Modifier.width(10.dp))
        AppIconImage(packageName = app.packageName, contentDescription = app.appLabel, size = 22.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = app.appLabel,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = formatWellbeingDuration(app.foregroundMillis),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun CategoryBarRow(
    title: String,
    subtitle: String,
    durationText: String,
    barColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(barColor)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = durationText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun formatWellbeingDuration(millis: Long): String {
    val totalMinutes = millis / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0 -> "$hours h $minutes m"
        minutes > 0 -> "$minutes m"
        else -> "${millis / 1000L} s"
    }
}
