package com.lockout.app.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.domain.AppUsageSnapshot
import com.lockout.app.domain.LiveTimerMath
import com.lockout.app.domain.NeverLockAllowlist
import com.lockout.app.domain.StatsOverview
import com.lockout.app.domain.TodayUsageSummary
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.V2SegmentedPill
import com.lockout.app.ui.components.formatQuietDuration
import com.lockout.app.ui.components.v2Card
import com.lockout.app.ui.theme.LocalUse24HourClock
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
    val context = LocalContext.current
    val pm = context.packageManager
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var mode by remember { mutableIntStateOf(0) } // 0 = Day, 1 = Week
    var selectedHour by remember { mutableStateOf<Int?>(null) }
    var selectedDayIdx by remember { mutableStateOf<Int?>(null) }
    var showSavedInfo by remember { mutableStateOf(false) }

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
    val apps = remember(mode, todaySummary, overview) {
        if (mode == 0) {
            todaySummary?.apps.orEmpty()
        } else {
            val todayLabels = todaySummary?.apps.orEmpty().associate { it.packageName to it.appLabel }
            overview?.weeklyUsageByPkg.orEmpty()
                .filter { it.value.first >= 60_000L }
                .map { (pkg, pair) ->
                    val lbl = todayLabels[pkg] ?: runCatching {
                        val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            pm.getApplicationInfo(pkg, android.content.pm.PackageManager.ApplicationInfoFlags.of(0))
                        } else {
                            @Suppress("DEPRECATION")
                            pm.getApplicationInfo(pkg, 0)
                        }
                        pm.getApplicationLabel(info).toString()
                    }.getOrDefault(pkg)
                    AppUsageSnapshot(
                        packageName = pkg,
                        appLabel = lbl,
                        foregroundMillis = pair.first,
                        openCount = pair.second,
                        isNeverLock = NeverLockAllowlist.isNeverLock(context, pkg)
                    )
                }
                .sortedByDescending { it.foregroundMillis }
        }
    }
    val maxAppMs = (apps.maxOfOrNull { it.foregroundMillis } ?: 1L).coerceAtLeast(1L)
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val use24h = LocalUse24HourClock.current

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
                        height = 38.dp,
                        modifier = Modifier
                            .width(152.dp)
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
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val density = LocalDensity.current
                                val totalWidthPx = with(density) { maxWidth.toPx() }
                                val gapPx = with(density) { 5.dp.toPx() }
                                val barWidthPx = (totalWidthPx - gapPx * 23) / 24f

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(126.dp)
                                            .pointerInput(values, barWidthPx, gapPx) {
                                                detectTapGestures { offset ->
                                                    val idx = (offset.x / (barWidthPx + gapPx)).toInt().coerceIn(0, 23)
                                                    selectedHour = if (selectedHour == idx) null else idx
                                                }
                                            }
                                    ) {
                                        val dotHeight = 8.dp.toPx()
                                        values.forEachIndexed { idx, v ->
                                            val x = idx * (barWidthPx + gapPx)
                                            if (v > 0L) {
                                                val h = ((v.toFloat() / maxVal) * size.height * chartProgress).coerceAtLeast(dotHeight)
                                                val topY = size.height - h
                                                drawRoundRect(
                                                    brush = Brush.verticalGradient(
                                                        colors = listOf(accent, secondary),
                                                        startY = topY,
                                                        endY = size.height
                                                    ),
                                                    topLeft = Offset(x, topY),
                                                    size = Size(barWidthPx, h),
                                                    cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
                                                )
                                            } else {
                                                drawRoundRect(
                                                    color = trackColor,
                                                    topLeft = Offset(x, size.height - dotHeight),
                                                    size = Size(barWidthPx, dotHeight),
                                                    cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
                                                )
                                            }
                                        }
                                    }
                                    // B04: Position each label strictly from its bar's exact centre x-coordinate
                                    Box(modifier = Modifier.fillMaxWidth().height(18.dp)) {
                                        listOf(0, 6, 12, 18, 23).forEach { hourIdx ->
                                            val lbl = LiveTimerMath.formatHourAxis(hourIdx, use24h)
                                            val centerX = hourIdx * (barWidthPx + gapPx) + barWidthPx / 2f
                                            val labelHalfPx = with(density) { 14.dp.toPx() }
                                            val clampedLeft = (centerX - labelHalfPx).coerceIn(0f, (totalWidthPx - labelHalfPx * 2f).coerceAtLeast(0f))
                                            Text(
                                                text = lbl,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                modifier = Modifier
                                                    .width(28.dp)
                                                    .offset(x = with(density) { clampedLeft.toDp() })
                                            )
                                        }
                                    }
                                    // Tap readout pill for selected hour
                                    selectedHour?.let { hr ->
                                        Text(
                                            text = "${LiveTimerMath.formatHourSlot(hr, use24h)} · ${formatQuietDuration(values[hr])}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = accent,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val points = overview?.weeklyBars.orEmpty()
                        val bars = if (points.size == 7) points else emptyList()
                        val maxVal = (bars.maxOfOrNull { it.totalForegroundMillis } ?: 1L).coerceAtLeast(1L).toFloat()

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val density = LocalDensity.current
                                val totalWidthPx = with(density) { maxWidth.toPx() }
                                val count = bars.size.coerceAtLeast(1)
                                val gapPx = with(density) { 16.dp.toPx() }
                                val barWidthPx = (totalWidthPx - gapPx * (count - 1)) / count

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(126.dp)
                                            .pointerInput(bars, barWidthPx, gapPx) {
                                                detectTapGestures { offset ->
                                                    if (bars.isNotEmpty()) {
                                                        val idx = (offset.x / (barWidthPx + gapPx)).toInt().coerceIn(0, bars.lastIndex)
                                                        selectedDayIdx = if (selectedDayIdx == idx) null else idx
                                                    }
                                                }
                                            }
                                    ) {
                                        val minH = 10.dp.toPx()
                                        bars.forEachIndexed { i, pt ->
                                            val x = i * (barWidthPx + gapPx)
                                            if (pt.totalForegroundMillis > 0L) {
                                                val h = ((pt.totalForegroundMillis.toFloat() / maxVal) * size.height * chartProgress).coerceAtLeast(minH)
                                                val topY = size.height - h
                                                drawRoundRect(
                                                    brush = Brush.verticalGradient(
                                                        colors = listOf(accent, secondary),
                                                        startY = topY,
                                                        endY = size.height
                                                    ),
                                                    topLeft = Offset(x, topY),
                                                    size = Size(barWidthPx, h),
                                                    cornerRadius = CornerRadius(12f, 12f)
                                                )
                                            } else {
                                                drawRoundRect(
                                                    color = trackColor,
                                                    topLeft = Offset(x, size.height - minH),
                                                    size = Size(barWidthPx, minH),
                                                    cornerRadius = CornerRadius(12f, 12f)
                                                )
                                            }
                                        }
                                    }
                                    // L03: Weekday letters centred directly under their bars
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        bars.forEach { pt ->
                                            val dayLabel = LocalDate.ofEpochDay(pt.epochDay)
                                                .dayOfWeek
                                                .getDisplayName(TextStyle.NARROW, Locale.getDefault())
                                            Text(
                                                text = dayLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                    selectedDayIdx?.takeIf { it in bars.indices }?.let { idx ->
                                        val pt = bars[idx]
                                        val dayName = LocalDate.ofEpochDay(pt.epochDay).dayOfWeek
                                            .getDisplayName(TextStyle.FULL, Locale.getDefault())
                                        Text(
                                            text = "$dayName · ${formatQuietDuration(pt.totalForegroundMillis)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = accent,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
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
                        label = "Phone unlocks",
                        value = "$unlocksValue",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StatTile(
                        label = "Saved ⓘ",
                        value = formatQuietDuration(savedMillis),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { showSavedInfo = true }
                    )
                    StatTile(
                        label = "Streak",
                        value = "${streakDays}d",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }

            // Open reasons totals (Ask why)
            val reasonMap = if (mode == 0) overview?.openReasonsToday.orEmpty() else overview?.openReasonsWeek.orEmpty()
            if (reasonMap.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "OPEN REASONS",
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
                    text = if (mode == 0) "MOST USED TODAY" else "MOST USED THIS WEEK",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                )
            }

            items(apps, key = { it.packageName }) { app ->
                val isNeverLock = remember(app.packageName) {
                    NeverLockAllowlist.isNeverLock(context, app.packageName)
                }
                val ratio = (app.foregroundMillis.toFloat() / maxAppMs.toFloat()).coerceIn(0.03f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .v2Card(20.dp)
                        .then(if (isNeverLock) Modifier else Modifier.clickable { onInspectApp(app.packageName, app.appLabel) })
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
                            val openLabel = "${app.openCount} ${if (app.openCount == 1) "open" else "opens"}"
                            Text(
                                text = if (isNeverLock) "$openLabel · Always allowed" else openLabel,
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
                                    Brush.horizontalGradient(listOf(accent, secondary))
                                )
                        )
                    }
                }
            }
        }
    }

    if (showSavedInfo) {
        AlertDialog(
            onDismissRequest = { showSavedInfo = false },
            title = { Text("Time saved") },
            text = {
                Text("Compares today's limited apps against your past 7-day average. Anything lower counts as time saved.")
            },
            confirmButton = {
                TextButton(onClick = { showSavedInfo = false }) { Text("OK") }
            }
        )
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
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}
