package com.lockout.app.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.domain.StatsOverview
import com.lockout.app.domain.TodayUsageSummary
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.V2SegmentedPill
import com.lockout.app.ui.components.formatDayCount
import com.lockout.app.ui.components.formatQuietDuration
import com.lockout.app.ui.components.v2Card
import com.lockout.app.ui.theme.ElectricViolet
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
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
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
    val accent = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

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
                    Text("Stats", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                },
                actions = {
                    V2SegmentedPill(
                        options = listOf("Day", "Week"),
                        selectedIndex = mode,
                        onSelect = { mode = it },
                        height = 36.dp,
                        modifier = Modifier
                            .width(136.dp)
                            .padding(end = 12.dp)
                    )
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Bento Card with indigo-to-lime gradient chart (exact v2.0 match)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .v2Card(24.dp)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column {
                        Text(
                            text = formatQuietDuration(heroMillis),
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (mode == 0) "Total screen time today" else "Total screen time this week",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (mode == 0) {
                        val values = if (hourlyUsageToday.size == 24) hourlyUsageToday else List(24) { 0L }
                        val maxVal = (values.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(126.dp)
                            ) {
                                val gap = 5.dp.toPx()
                                val barWidth = (size.width - gap * 23) / 24f
                                val dotHeight = 8.dp.toPx()
                                values.forEachIndexed { idx, v ->
                                    val x = idx * (barWidth + gap)
                                    if (v > 0L) {
                                        val h = ((v.toFloat() / maxVal) * size.height * chartProgress).coerceAtLeast(dotHeight)
                                        val topY = size.height - h
                                        drawRoundRect(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(accent, ElectricViolet),
                                                startY = topY,
                                                endY = size.height
                                            ),
                                            topLeft = Offset(x, topY),
                                            size = Size(barWidth, h),
                                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                                        )
                                    } else {
                                        drawRoundRect(
                                            color = trackColor,
                                            topLeft = Offset(x, size.height - dotHeight),
                                            size = Size(barWidth, dotHeight),
                                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                listOf("0", "6", "12", "18", "23h").forEach { lbl ->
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
                                    .height(126.dp)
                            ) {
                                val count = bars.size.coerceAtLeast(1)
                                val gap = 16.dp.toPx()
                                val barWidth = (size.width - gap * (count - 1)) / count
                                val minH = 10.dp.toPx()
                                bars.forEachIndexed { i, pt ->
                                    val x = i * (barWidth + gap)
                                    if (pt.totalForegroundMillis > 0L) {
                                        val h = ((pt.totalForegroundMillis.toFloat() / maxVal) * size.height * chartProgress).coerceAtLeast(minH)
                                        val topY = size.height - h
                                        drawRoundRect(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(accent, ElectricViolet),
                                                startY = topY,
                                                endY = size.height
                                            ),
                                            topLeft = Offset(x, topY),
                                            size = Size(barWidth, h),
                                            cornerRadius = CornerRadius(12f, 12f)
                                        )
                                    } else {
                                        drawRoundRect(
                                            color = trackColor,
                                            topLeft = Offset(x, size.height - minH),
                                            size = Size(barWidth, minH),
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
            }

            // 3 equal hairline-bordered metric tiles
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "Unlocks",
                        value = "$unlocksValue",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StatTile(
                        label = "Saved",
                        value = formatQuietDuration(savedMillis),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StatTile(
                        label = "Streak",
                        value = "${streakDays}d",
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
                            .v2Card(20.dp)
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
                            color = accent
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
                        Text(
                            text = "WHY YOU OPENED APPS",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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

            item {
                Text(
                    text = "MOST USED APPS",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                )
            }

            items(apps, key = { it.packageName }) { app ->
                val ratio = (app.foregroundMillis.toFloat() / maxAppMs.toFloat()).coerceIn(0.03f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .v2Card(20.dp)
                        .clickable { onInspectApp(app.packageName, app.appLabel) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIconImage(packageName = app.packageName, contentDescription = app.appLabel, size = 34.dp, cornerRadius = 10.dp)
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
                                text = "${app.openCount} opens",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatQuietDuration(app.foregroundMillis),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    // Slim lime-to-indigo gradient bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(trackColor)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    Brush.horizontalGradient(listOf(accent, ElectricViolet))
                                )
                        )
                    }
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
            .v2Card(18.dp)
            .padding(vertical = 14.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
