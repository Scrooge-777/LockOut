package com.lockout.app.ui.stats

import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockout.app.data.db.DailyStatsEntity
import com.lockout.app.data.db.DailyUsageEntity
import com.lockout.app.data.db.HourlyUsageEntity
import com.lockout.app.data.db.LockOutDatabase
import com.lockout.app.data.prefs.AppPrefs
import com.lockout.app.domain.BreakdownMath
import com.lockout.app.domain.HeatmapCell
import com.lockout.app.domain.LiveTimerMath
import com.lockout.app.domain.NeverLockAllowlist
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.formatQuietDuration
import com.lockout.app.ui.components.v2Card
import com.lockout.app.ui.theme.ElectricAmber
import com.lockout.app.ui.theme.LocalUse24HourClock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Full Screen Time Breakdown page (D1–D7) — opens when tapping the TodayUsageRingCard.
 * Uses ONLY real persisted Room data; shows honest empty states when history is absent.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BreakdownScreen(
    database: LockOutDatabase,
    prefs: AppPrefs,
    todayEpochDay: Long,
    todayTotalMillis: Long,
    onCreateScheduleForHour: (Int) -> Unit,
    onInspectApp: (String, String) -> Unit,
    onSyncRecentHistory: (suspend () -> Unit)? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val pm = context.packageManager
    val use24h = LocalUse24HourClock.current
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    var weekOffset by remember { mutableIntStateOf(0) } // 0 = current 7d, 1 = prev, 2, 3
    var selectedDayInWeek by remember { mutableStateOf<Long?>(null) }
    var selectedHeatCell by remember { mutableStateOf<HeatmapCell?>(null) }
    var goalMinutes by remember { mutableIntStateOf(prefs.dailyGoalMinutes) }

    var allDaily by remember { mutableStateOf<List<DailyUsageEntity>>(emptyList()) }
    var weekHourly by remember { mutableStateOf<List<HourlyUsageEntity>>(emptyList()) }
    var statsByDay by remember { mutableStateOf<Map<Long, DailyStatsEntity>>(emptyMap()) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    val weekEndDay = todayEpochDay - (weekOffset * 7L)
    val weekDays = remember(weekEndDay) { (6 downTo 0).map { weekEndDay - it } }

    LaunchedEffect(todayEpochDay) {
        onSyncRecentHistory?.invoke()
        refreshTrigger++
    }

    LaunchedEffect(todayEpochDay, weekEndDay, refreshTrigger) {
        allDaily = database.dailyUsageDao().getSince(todayEpochDay - 35L)
        weekHourly = database.hourlyUsageDao().getRange(weekDays.first(), weekDays.last())
        statsByDay = database.dailyStatsDao().getSince(todayEpochDay - 35L).associateBy { it.epochDay }
    }

    val weekDailyRows = remember(allDaily, weekDays) {
        val set = weekDays.toSet()
        allDaily.filter { it.epochDay in set }
    }
    val prior3WeeksRows = remember(allDaily, weekDays) {
        val start = weekDays.first() - 21L
        val end = weekDays.first() - 1L
        allDaily.filter { it.epochDay in start..end }
    }
    val dailyTotalsMap = remember(weekDailyRows) {
        weekDailyRows.groupBy { it.epochDay }.mapValues { (_, l) -> l.sumOf { it.foregroundMillis } }
    }
    val heatmap = remember(weekDays, weekHourly) { BreakdownMath.buildHeatmap(weekDays, weekHourly) }
    val weakestHour = remember(weekHourly) { BreakdownMath.findWeakestHour(weekHourly) }
    val categoryDelta = remember(weekDailyRows, prior3WeeksRows) {
        BreakdownMath.biggestCategoryChange(weekDailyRows, prior3WeeksRows) { pkg ->
            resolveAndroidCategory(pm, pkg)
        }
    }
    val monthlyTrend = remember(allDaily) { BreakdownMath.monthlyTrendPoints(allDaily) }

    val activeDay = selectedDayInWeek ?: weekDays.last()
    val top3Apps = remember(weekDailyRows, activeDay, selectedDayInWeek) {
        val rows = if (selectedDayInWeek != null) weekDailyRows.filter { it.epochDay == activeDay } else weekDailyRows
        rows.groupBy { it.packageName }
            .mapValues { (_, l) -> l.sumOf { it.foregroundMillis } }
            .entries.sortedByDescending { it.value }
            .take(3)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Screen time breakdown", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // D1: Week selector & 7 daily bars (tap a bar for that day)
            item {
                val wf = WeekFields.of(Locale.getDefault())
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (3 downTo 0).forEach { off ->
                            val endDate = LocalDate.ofEpochDay(todayEpochDay - off * 7L)
                            val wkNum = endDate.get(wf.weekOfWeekBasedYear())
                            FilterChip(
                                selected = weekOffset == off,
                                onClick = {
                                    weekOffset = off
                                    selectedDayInWeek = null
                                },
                                label = { Text("W$wkNum") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    val maxDayMs = (weekDays.maxOfOrNull { dailyTotalsMap[it] ?: 0L } ?: 0L).coerceAtLeast(1L).toFloat()
                    if (weekDailyRows.isEmpty()) {
                        Text(
                            text = "No usage data recorded for this week yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .pointerInput(weekDays) {
                                    detectTapGestures { offset ->
                                        val colW = size.width / 7f
                                        val idx = (offset.x / colW).toInt().coerceIn(0, 6)
                                        val tapped = weekDays[idx]
                                        selectedDayInWeek = if (selectedDayInWeek == tapped) null else tapped
                                    }
                                }
                        ) {
                            val colW = size.width / 7f
                            val barW = colW * 0.56f
                            weekDays.forEachIndexed { idx, day ->
                                val ms = dailyTotalsMap[day] ?: 0L
                                val h = if (ms > 0L) ((ms / maxDayMs) * size.height).coerceAtLeast(8.dp.toPx()) else 6.dp.toPx()
                                val x = idx * colW + (colW - barW) / 2f
                                val selected = selectedDayInWeek == day
                                drawRoundRect(
                                    brush = if (ms > 0L) Brush.verticalGradient(
                                        listOf(if (selected) tertiary else accent, secondary)
                                    ) else Brush.verticalGradient(listOf(trackColor, trackColor)),
                                    topLeft = Offset(x, size.height - h),
                                    size = Size(barW, h),
                                    cornerRadius = CornerRadius(10f, 10f)
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            weekDays.forEach { day ->
                                val lbl = LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                                Text(
                                    text = lbl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selectedDayInWeek == day) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        val readoutLabel = if (selectedDayInWeek != null) {
                            val d = LocalDate.ofEpochDay(selectedDayInWeek!!)
                            "${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} · ${formatQuietDuration(dailyTotalsMap[selectedDayInWeek] ?: 0L)}"
                        } else {
                            "Week · ${formatQuietDuration(weekDailyRows.sumOf { it.foregroundMillis })} · Tap a day"
                        }
                        Text(readoutLabel, style = MaterialTheme.typography.labelMedium, color = accent)
                    }
                }
            }

            // Selected Day Details (Digital Wellbeing style: date, metrics, 24h chart, categories, full app list)
            selectedDayInWeek?.let { day ->
                item(key = "selected_day_detail_$day") {
                    SelectedDayDetailCard(
                        day = day,
                        isToday = day == todayEpochDay,
                        todayTotalMillis = todayTotalMillis,
                        allDaily = allDaily,
                        weekHourly = weekHourly,
                        dayStats = statsByDay[day],
                        pm = pm,
                        onClearSelection = { selectedDayInWeek = null },
                        onInspectApp = onInspectApp
                    )
                }
            }

            // D2: Daily goal half-circle gauge
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Daily screen time goal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val goalMs = goalMinutes * 60_000L
                    val ratio = if (goalMs > 0L) (todayTotalMillis.toFloat() / goalMs.toFloat()).coerceIn(0f, 1f) else 0f
                    Box(modifier = Modifier.size(width = 232.dp, height = 122.dp), contentAlignment = Alignment.BottomCenter) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                            val strokePx = 14.dp.toPx()
                            val arcSize = Size(size.width, size.height * 2f)
                            drawArc(
                                color = trackColor,
                                startAngle = 180f,
                                sweepAngle = 180f,
                                useCenter = false,
                                topLeft = Offset.Zero,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                            if (goalMinutes > 0 && ratio > 0f) {
                                drawArc(
                                    color = if (todayTotalMillis > goalMs) ElectricAmber else accent,
                                    startAngle = 180f,
                                    sweepAngle = 180f * ratio,
                                    useCenter = false,
                                    topLeft = Offset.Zero,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                            }
                        }
                        Text(
                            text = if (goalMinutes <= 0) "No goal set" else "${formatQuietDuration(todayTotalMillis)} / ${formatQuietDuration(goalMs)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 2.dp)
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Off", 120 to "2h", 180 to "3h", 240 to "4h", 300 to "5h").forEach { (m, lbl) ->
                            FilterChip(
                                selected = goalMinutes == m,
                                onClick = {
                                    goalMinutes = m
                                    prefs.dailyGoalMinutes = m
                                },
                                label = { Text(lbl) }
                            )
                        }
                    }
                }
            }

            // D3: 7x24 Hourly Heatmap
            item {
                val bucketColors = listOf(
                    MaterialTheme.colorScheme.surfaceVariant,
                    secondary.copy(alpha = 0.45f),
                    secondary,
                    tertiary,
                    accent
                )
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("7×24 usage heatmap", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (weekHourly.isEmpty()) {
                        Text(
                            text = "No hourly data yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            weekDays.forEachIndexed { dIdx, day ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    val dayChar = LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                                    Text(dayChar, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(16.dp))
                                    for (h in 0..23) {
                                        val cell = heatmap[dIdx * 24 + h]
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(14.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(bucketColors[cell.bucket])
                                                .clickable { selectedHeatCell = cell }
                                        )
                                    }
                                }
                            }
                        }
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(start = 18.dp).height(18.dp)) {
                            val density = LocalDensity.current
                            val totalPx = with(density) { maxWidth.toPx() }
                            val gapPx = with(density) { 2.dp.toPx() }
                            val cellPx = ((totalPx - gapPx * 23f) / 24f).coerceAtLeast(1f)
                            val halfLblPx = with(density) { 14.dp.toPx() }
                            listOf(0, 6, 12, 18, 23).forEach { hr ->
                                val cx = hr * (cellPx + gapPx) + cellPx / 2f
                                val leftPx = (cx - halfLblPx).coerceIn(0f, (totalPx - halfLblPx * 2f).coerceAtLeast(0f))
                                Text(
                                    text = LiveTimerMath.formatHourAxis(hr, use24h, withUnit = true),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .width(28.dp)
                                        .offset(x = with(density) { leftPx.toDp() })
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf("0", "1-15", "15-30", "30-45", "45-60m").forEachIndexed { idx, lbl ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(bucketColors[idx]))
                                    Text(lbl, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        selectedHeatCell?.let { cell ->
                            val dName = LocalDate.ofEpochDay(cell.epochDay).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                            Text(
                                text = "$dName ${LiveTimerMath.formatHourPoint(cell.hour, use24h)} · ${formatQuietDuration(cell.millis)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent
                            )
                        }
                    }
                }
            }

            // D4: Top 3 apps + biggest category change vs 3-week average
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (selectedDayInWeek != null) "Top 3 apps (selected day)" else "Top 3 apps (this week)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (top3Apps.isEmpty()) {
                        Text("No app usage yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        top3Apps.forEach { (pkg, ms) ->
                            val lbl = resolveLabelSafe(pm, pkg)
                            val allowlisted = NeverLockAllowlist.isNeverLock(context, pkg)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (allowlisted) Modifier else Modifier.clickable { onInspectApp(pkg, lbl) })
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppIconImage(packageName = pkg, contentDescription = lbl, size = 32.dp, cornerRadius = 8.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(lbl, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(formatQuietDuration(ms), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    if (categoryDelta != null) {
                        val sign = if (categoryDelta.deltaMillis >= 0) "+" else "-"
                        Text(
                            text = "Biggest shift vs 3-week avg: ${categoryDelta.categoryName} ($sign${formatQuietDuration(kotlin.math.abs(categoryDelta.deltaMillis))})",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (categoryDelta.deltaMillis > 0) ElectricAmber else accent
                        )
                    }
                }
            }

            // D5: Monthly trend line (shown only once >= 14 real days exist)
            if (monthlyTrend.size >= 2) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Monthly trend", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        val maxT = monthlyTrend.maxOf { it.second }.coerceAtLeast(1L).toFloat()
                        Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
                            val path = Path()
                            monthlyTrend.forEachIndexed { idx, (_, ms) ->
                                val x = (idx.toFloat() / (monthlyTrend.size - 1)) * size.width
                                val y = size.height - ((ms.toFloat() / maxT) * size.height * 0.85f) - 6.dp.toPx()
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, color = accent, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                        }
                    }
                }
            }

            // D6: Weakest hour insight (shown only once hourly data identifies one)
            if (weakestHour != null) {
                item {
                    val (hr, ms) = weakestHour
                    Column(
                        modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Heaviest hour", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${LiveTimerMath.formatHourWindow(hr, use24h)} · ${formatQuietDuration(ms)} recorded this week.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { onCreateScheduleForHour(hr) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Create schedule for ${LiveTimerMath.formatHourPoint(hr, use24h)}")
                        }
                    }
                }
            }
        }
    }
}

private fun resolveAndroidCategory(pm: android.content.pm.PackageManager, pkg: String): String {
    return runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, android.content.pm.PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        when (info.category) {
            ApplicationInfo.CATEGORY_SOCIAL -> "Social"
            ApplicationInfo.CATEGORY_VIDEO -> "Video"
            ApplicationInfo.CATEGORY_GAME -> "Games"
            ApplicationInfo.CATEGORY_AUDIO -> "Audio"
            ApplicationInfo.CATEGORY_IMAGE -> "Image"
            ApplicationInfo.CATEGORY_NEWS -> "News"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
            else -> "Other"
        }
    }.getOrDefault("Other")
}

private fun resolveLabelSafe(pm: android.content.pm.PackageManager, pkg: String): String {
    return runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, android.content.pm.PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        pm.getApplicationLabel(info).toString()
    }.getOrDefault(pkg)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedDayDetailCard(
    day: Long,
    isToday: Boolean,
    todayTotalMillis: Long,
    allDaily: List<DailyUsageEntity>,
    weekHourly: List<HourlyUsageEntity>,
    dayStats: DailyStatsEntity?,
    pm: android.content.pm.PackageManager,
    onClearSelection: () -> Unit,
    onInspectApp: (String, String) -> Unit
) {
    var selectedHour by remember(day) { mutableStateOf<Int?>(null) }
    var showAllApps by remember(day) { mutableStateOf(false) }
    val use24h = LocalUse24HourClock.current
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    val dayRows = remember(allDaily, day) {
        allDaily.filter { it.epochDay == day }.sortedByDescending { it.foregroundMillis }
    }
    val rowSumMs = remember(dayRows) { dayRows.sumOf { it.foregroundMillis } }
    val dayTotalMs = if (isToday) maxOf(todayTotalMillis, rowSumMs) else rowSumMs
    val dayTotalOpens = remember(dayRows) { dayRows.sumOf { it.openCount } }

    val hourlyBuckets = remember(weekHourly, day) {
        LongArray(24).also { buckets ->
            weekHourly.filter { it.epochDay == day }.forEach { h ->
                if (h.hour in 0..23) buckets[h.hour] += h.foregroundMillis
            }
        }
    }
    val maxHourMs = remember(hourlyBuckets) { hourlyBuckets.maxOrNull()?.coerceAtLeast(1L) ?: 1L }

    val dayCategories = remember(dayRows) {
        dayRows.groupBy { resolveAndroidCategory(pm, it.packageName) }
            .map { (cat, list) -> cat to list.sumOf { it.foregroundMillis } }
            .filter { it.second > 0L }
            .sortedByDescending { it.second }
    }

    val dateLabel = remember(day, isToday) {
        val local = LocalDate.ofEpochDay(day)
        val formatted = local.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))
        if (isToday) "Today · $formatted" else formatted
    }

    Column(
        modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + All week button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = formatQuietDuration(dayTotalMs),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            TextButton(onClick = onClearSelection) {
                Text("All week", color = tertiary)
            }
        }

        // Unlocks, App opens, Time saved metrics row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DayMetricTile(
                label = "Unlocks",
                value = "${dayStats?.phoneUnlocks ?: 0}",
                modifier = Modifier.weight(1f)
            )
            DayMetricTile(
                label = "Opens",
                value = "$dayTotalOpens",
                modifier = Modifier.weight(1f)
            )
            DayMetricTile(
                label = "Saved",
                value = formatQuietDuration(dayStats?.estimatedTimeSavedMillis ?: 0L),
                modifier = Modifier.weight(1f)
            )
        }

        // 24h Hourly chart for this day
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hourly breakdown",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                val readout = selectedHour?.let { hr ->
                    "${LiveTimerMath.formatHourSlot(hr, use24h)} · ${formatQuietDuration(hourlyBuckets[hr])}"
                } ?: "Tap a bar"
                Text(
                    text = readout,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selectedHour != null) accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (hourlyBuckets.sum() == 0L) {
                Text(
                    text = "No hourly breakdown recorded for this day.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .pointerInput(day) {
                            detectTapGestures { offset ->
                                val idx = ((offset.x / size.width) * 24f).toInt().coerceIn(0, 23)
                                selectedHour = if (selectedHour == idx) null else idx
                            }
                        }
                ) {
                    val slotW = size.width / 24f
                    val barW = (slotW * 0.62f).coerceAtLeast(4f)
                    val bottomY = size.height
                    for (hr in 0..23) {
                        val ms = hourlyBuckets[hr]
                        val frac = (ms.toFloat() / maxHourMs.toFloat()).coerceIn(0f, 1f)
                        val barH = if (ms > 0L) (frac * (size.height - 6.dp.toPx())).coerceAtLeast(5.dp.toPx()) else 2.dp.toPx()
                        val left = hr * slotW + (slotW - barW) / 2f
                        val isSel = selectedHour == hr
                        val dim = selectedHour != null && !isSel
                        val topColor = when {
                            ms <= 0L -> trackColor.copy(alpha = 0.5f)
                            isSel -> accent
                            dim -> tertiary.copy(alpha = 0.35f)
                            else -> tertiary
                        }
                        val botColor = when {
                            ms <= 0L -> trackColor.copy(alpha = 0.5f)
                            isSel -> accent
                            dim -> secondary.copy(alpha = 0.35f)
                            else -> secondary
                        }
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(topColor, botColor)),
                            topLeft = Offset(left, bottomY - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf(0, 6, 12, 18, 23).forEach { hr ->
                        Text(
                            text = LiveTimerMath.formatHourAxis(hr, use24h, withUnit = true),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Category pills for that day
        if (dayCategories.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Categories",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dayCategories.forEach { (cat, ms) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "$cat · ${formatQuietDuration(ms)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Full ranked app list for that day
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Apps (${dayRows.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (dayRows.isEmpty()) {
                Text(
                    text = "No app usage recorded for this day.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val dayContext = LocalContext.current
                val maxAppMs = dayRows.first().foregroundMillis.coerceAtLeast(1L)
                val visibleRows = if (showAllApps || dayRows.size <= 8) dayRows else dayRows.take(8)
                visibleRows.forEach { row ->
                    val appLabel = remember(row.packageName) { resolveLabelSafe(pm, row.packageName) }
                    val allowlisted = remember(row.packageName) { NeverLockAllowlist.isNeverLock(dayContext, row.packageName) }
                    val frac = (row.foregroundMillis.toFloat() / maxAppMs.toFloat()).coerceIn(0.04f, 1f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .then(if (allowlisted) Modifier else Modifier.clickable { onInspectApp(row.packageName, appLabel) })
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppIconImage(
                            packageName = row.packageName,
                            contentDescription = appLabel,
                            size = 34.dp,
                            cornerRadius = 8.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = appLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = formatQuietDuration(row.foregroundMillis),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accent
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Brush.horizontalGradient(listOf(accent, secondary)))
                                    )
                                }
                                Text(
                                    text = "${row.openCount} ${if (row.openCount == 1) "open" else "opens"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (dayRows.size > 8) {
                    TextButton(
                        onClick = { showAllApps = !showAllApps },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (showAllApps) "Show top 8 apps" else "Show all ${dayRows.size} apps",
                            color = tertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
