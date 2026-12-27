package com.lockout.app.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.domain.StatsOverview
import com.lockout.app.domain.TodayUsageSummary
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.formatDayCount
import com.lockout.app.ui.components.formatQuietDuration
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    todaySummary: TodayUsageSummary?,
    overview: StatsOverview?,
    hourlyUsageToday: List<Long>,
    onInspectApp: (String, String) -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var mode by remember { mutableIntStateOf(0) } // 0 = Day, 1 = Week

    var animateChart by remember { mutableStateOf(false) }
    LaunchedEffect(mode, hourlyUsageToday, overview) { animateChart = true }
    val chartProgress by animateFloatAsState(
        targetValue = if (animateChart) 1f else 0f,
        animationSpec = tween(450),
        label = "statsBars"
    )

    val heroMillis = if (mode == 0) {
        todaySummary?.totalForegroundMillis ?: 0L
    } else {
        overview?.weeklyTotalForegroundMillis ?: 0L
    }

    val unlocksValue = if (mode == 0) {
        todaySummary?.phoneUnlocks ?: 0
    } else {
        overview?.weeklyUnlocks ?: 0
    }

    val savedMillis = if (mode == 0) {
        overview?.todayTimeSavedMillis ?: 0L
    } else {
        overview?.weeklyTimeSavedMillis ?: 0L
    }

    val streakDays = overview?.currentStreakDays ?: 0
    val apps = todaySummary?.apps.orEmpty()
    val maxAppMs = (apps.maxOfOrNull { it.foregroundMillis } ?: 1L).coerceAtLeast(1L)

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
                title = { Text("Stats", style = MaterialTheme.typography.headlineMedium) }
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
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(
                        selected = mode == 0,
                        onClick = { mode = 0 },
                        label = { Text("Day") }
                    )
                    FilterChip(
                        selected = mode == 1,
                        onClick = { mode = 1 },
                        label = { Text("Week") }
                    )
                }
            }

            item {
                Column {
                    Text(
                        text = formatQuietDuration(heroMillis),
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (mode == 0) "Screen time today" else "Screen time this week",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                val barColor = MaterialTheme.colorScheme.primary
                val trackColor = MaterialTheme.colorScheme.surface

                if (mode == 0) {
                    val values = if (hourlyUsageToday.size == 24) hourlyUsageToday else List(24) { 0L }
                    val maxVal = (values.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                        ) {
                            val gap = 4.dp.toPx()
                            val barWidth = (size.width - gap * 23) / 24f
                            values.forEachIndexed { idx, v ->
                                val x = idx * (barWidth + gap)
                                drawRoundRect(
                                    color = trackColor,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barWidth, size.height),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                if (v > 0L) {
                                    val h = ((v.toFloat() / maxVal) * size.height * chartProgress).coerceAtLeast(6f)
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(x, size.height - h),
                                        size = Size(barWidth, h),
                                        cornerRadius = CornerRadius(6f, 6f)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            listOf("0", "6", "12", "18", "23").forEach { lbl ->
                                Text(
                                    text = lbl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    val points = overview?.weeklyBars.orEmpty()
                    val bars = if (points.size == 7) points else emptyList()
                    val maxVal = (bars.maxOfOrNull { it.totalForegroundMillis } ?: 1L).coerceAtLeast(1L).toFloat()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                        ) {
                            val count = bars.size.coerceAtLeast(1)
                            val gap = 14.dp.toPx()
                            val barWidth = (size.width - gap * (count - 1)) / count
                            bars.forEachIndexed { i, pt ->
                                val x = i * (barWidth + gap)
                                drawRoundRect(
                                    color = trackColor,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barWidth, size.height),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                                if (pt.totalForegroundMillis > 0L) {
                                    val h = ((pt.totalForegroundMillis.toFloat() / maxVal) * size.height * chartProgress).coerceAtLeast(8f)
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(x, size.height - h),
                                        size = Size(barWidth, h),
                                        cornerRadius = CornerRadius(12f, 12f)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            bars.forEach { pt ->
                                val dayLabel = LocalDate.ofEpochDay(pt.epochDay)
                                    .dayOfWeek
                                    .getDisplayName(TextStyle.SHORT, Locale.getDefault())
                                Text(
                                    text = dayLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatTile(
                        label = "Unlocks",
                        value = "$unlocksValue",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StatTile(
                        label = "Time saved",
                        value = formatQuietDuration(savedMillis),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StatTile(
                        label = "Streak",
                        value = formatDayCount(streakDays),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }

            // Weekly Report summary card in Week view
            if (mode == 1) {
                item {
                    val topReason = overview?.openReasonsWeek.orEmpty().maxByOrNull { it.value }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Weekly report", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Screen time: ${formatQuietDuration(overview?.weeklyTotalForegroundMillis ?: 0L)} · Unlocks: ${overview?.weeklyUnlocks ?: 0}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Time saved: ${formatQuietDuration(overview?.weeklyTimeSavedMillis ?: 0L)} · Streak: ${formatDayCount(streakDays)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (topReason != null && topReason.value > 0) {
                            Text(
                                text = "Top reason for opening: ${topReason.key} (${topReason.value})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Open reasons totals (Ask why)
            val reasonMap = if (mode == 0) overview?.openReasonsToday.orEmpty() else overview?.openReasonsWeek.orEmpty()
            if (reasonMap.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Why you opened apps", style = MaterialTheme.typography.titleLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Bored", "Reply", "Work", "Other").forEach { r ->
                                val count = reasonMap[r] ?: 0
                                StatTile(
                                    label = r,
                                    value = "$count",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }

            item {
                Text("Apps", style = MaterialTheme.typography.titleLarge)
            }

            items(apps, key = { it.packageName }) { app ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onInspectApp(app.packageName, app.appLabel) }
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                text = "${app.openCount} opens",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatQuietDuration(app.foregroundMillis),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (app.foregroundMillis.toFloat() / maxAppMs.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surface
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
