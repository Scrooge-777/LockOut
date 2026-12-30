package com.lockout.app.ui.limits

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.QuarantinedAppEntity
import com.lockout.app.data.db.ReplacementTaskEntity
import com.lockout.app.data.db.ScheduleEntity
import com.lockout.app.data.prefs.AppPrefs
import com.lockout.app.domain.BlockingFeaturesMath
import com.lockout.app.domain.GrayscaleController
import com.lockout.app.domain.LiveTimerMath
import com.lockout.app.ui.components.LockOutSwitch
import com.lockout.app.ui.components.v2Card
import com.lockout.app.ui.theme.ElectricAmber
import com.lockout.app.ui.theme.ElectricLime
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FocusAndSchedulesScreen(
    prefs: AppPrefs,
    groups: List<AppGroupEntity>,
    schedules: List<ScheduleEntity>,
    quarantinedApps: List<QuarantinedAppEntity>,
    tasks: List<ReplacementTaskEntity>,
    settingsDay: DayOfWeek,
    isSettingsDay: Boolean,
    nowElapsedMs: Long,
    nowEpochMs: Long,
    prefillWeakestHour: Int? = null,
    onAddSchedule: suspend (ScheduleEntity) -> Unit,
    onToggleSchedule: suspend (ScheduleEntity, Boolean) -> Unit,
    onDeleteSchedule: suspend (ScheduleEntity) -> Unit,
    onReleaseQuarantined: suspend (String) -> Unit,
    onAddTask: suspend (String) -> Unit,
    onDeleteTask: suspend (Long) -> Unit,
    onEngineRuleChanged: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val dayName = settingsDay.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val use24h = com.lockout.app.ui.theme.LocalUse24HourClock.current

    var selectedGroupIds by remember(groups) { mutableStateOf(groups.map { it.groupId }.toSet()) }
    var focusDurationMin by remember { mutableIntStateOf(30) }
    var morningLockOn by remember { mutableStateOf(prefs.morningLockEnabled) }
    var totalBudgetMin by remember { mutableIntStateOf(prefs.totalDailyBudgetMinutes) }
    var growingPauseOn by remember { mutableStateOf(prefs.growingPauseEnabled) }
    var pickTimeOn by remember { mutableStateOf(prefs.pickYourTimeEnabled) }
    var quarantineOn by remember { mutableStateOf(prefs.newAppQuarantineEnabled) }
    var grayscaleOn by remember { mutableStateOf(prefs.grayscaleNearLimitEnabled) }
    var showGrayscaleSetup by remember { mutableStateOf(false) }
    var newTaskTitle by remember { mutableStateOf("") }

    val focusRemMs = BlockingFeaturesMath.focusRemainingMillis(
        untilElapsedMs = prefs.focusActiveUntilElapsedMs,
        untilWallMs = prefs.focusActiveUntilWallMs,
        nowElapsedMs = nowElapsedMs,
        nowWallMs = nowEpochMs
    )
    val hasGrayscalePerm = remember { GrayscaleController.hasPermission(context) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Focus & rules", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) },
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
            if (!isSettingsDay) {
                item {
                    Text(
                        text = "Tightening locks works today · turning off active rules opens $dayName.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            // F1: Focus Now (no cancel once started)
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Focus Now", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (focusRemMs > 0L) {
                        Text(
                            text = "Active · ${LiveTimerMath.formatHms(focusRemMs)} left",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Selected groups stay locked until the timer ends.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Lock selected groups for 15–120m (cannot stop early).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (groups.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                groups.forEach { g ->
                                    FilterChip(
                                        selected = g.groupId in selectedGroupIds,
                                        onClick = {
                                            selectedGroupIds = if (g.groupId in selectedGroupIds) selectedGroupIds - g.groupId
                                            else selectedGroupIds + g.groupId
                                        },
                                        label = { Text(g.name) }
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Add a group in Limits → Groups first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricAmber
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BlockingFeaturesMath.FOCUS_DURATION_OPTIONS_MIN.forEach { m ->
                                FilterChip(
                                    selected = focusDurationMin == m,
                                    onClick = { focusDurationMin = m },
                                    label = { Text("${m}m") }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                if (selectedGroupIds.isEmpty()) return@Button
                                val durMs = focusDurationMin * 60_000L
                                prefs.focusGroupIdsCsv = selectedGroupIds.joinToString(",")
                                prefs.focusActiveUntilElapsedMs = SystemClock.elapsedRealtime() + durMs
                                prefs.focusActiveUntilWallMs = nowEpochMs + durMs
                                prefs.focusLabel = "Focus Now (${focusDurationMin}m)"
                                onEngineRuleChanged()
                                scope.launch { snackbar.showSnackbar("Focus Now started for ${focusDurationMin}m") }
                            },
                            enabled = selectedGroupIds.isNotEmpty(),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Start ${focusDurationMin}m Focus")
                        }
                    }
                }
            }

            // F2: Schedules & Exam week template (+ optional weakest hour shortcut from Breakdown D6)
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Schedules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (prefillWeakestHour != null) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    onAddSchedule(
                                        ScheduleEntity(
                                            name = "Guard ${LiveTimerMath.formatHourPoint(prefillWeakestHour, use24h)}",
                                            daysMask = 0b1111111,
                                            startMinute = prefillWeakestHour * 60,
                                            endMinute = ((prefillWeakestHour + 1) % 24) * 60,
                                            groupIdsCsv = groups.joinToString(",") { it.groupId.toString() }
                                        )
                                    )
                                    snackbar.showSnackbar("Schedule added for heaviest hour")
                                }
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Block heaviest hour (${LiveTimerMath.formatHourWindow(prefillWeakestHour, use24h)})")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val allGrpCsv = groups.joinToString(",") { it.groupId.toString() }
                        BlockingFeaturesMath.defaultTemplates(allGrpCsv).forEach { tpl ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val duplicate = schedules.any {
                                        it.name == tpl.name &&
                                            it.startMinute == tpl.startMinute &&
                                            it.endMinute == tpl.endMinute
                                    }
                                    scope.launch {
                                        if (duplicate) {
                                            snackbar.showSnackbar("\"${tpl.name}\" is already added")
                                        } else {
                                            onAddSchedule(tpl)
                                            snackbar.showSnackbar("Added \"${tpl.name}\"")
                                        }
                                    }
                                },
                                label = { Text("+ ${tpl.name}") }
                            )
                        }
                    }
                    if (schedules.isEmpty()) {
                        Text(
                            text = "No schedules yet. Tap a template above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        schedules.forEach { s ->
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "${LiveTimerMath.formatClockMinute(s.startMinute, use24h)}–${LiveTimerMath.formatClockMinute(s.endMinute, use24h)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LockOutSwitch(
                                    checked = s.isEnabled,
                                    enabled = !s.isEnabled || isSettingsDay,
                                    onCheckedChange = { en ->
                                        if (!en && !isSettingsDay) return@LockOutSwitch
                                        scope.launch { onToggleSchedule(s, en) }
                                    }
                                )
                                // Allow deleting inactive schedules anytime; active schedules only on Settings Day
                                if (!s.isEnabled || isSettingsDay) {
                                    IconButton(onClick = { scope.launch { onDeleteSchedule(s) } }) {
                                        Icon(Icons.Default.Close, contentDescription = "Delete schedule")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // F3 + F4 + F5 + F6: Morning Lock, Total Daily Budget, Growing Pause, Pick-your-time
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Extra locks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    ToggleLine(
                        title = "Morning lock (45m)",
                        subtitle = "Blocks limited apps for 45m after first unlock",
                        checked = morningLockOn,
                        enabled = !morningLockOn || isSettingsDay,
                        onCheckedChange = {
                            val eng = (context.applicationContext as? com.lockout.app.LockOutApp)?.engine
                            val ok = eng?.updateMorningLockWithPolicy(it) ?: (it || isSettingsDay)
                            if (ok) {
                                if (eng == null) prefs.morningLockEnabled = it
                                morningLockOn = it
                                onEngineRuleChanged()
                            } else {
                                morningLockOn = prefs.morningLockEnabled
                                scope.launch { snackbar.showSnackbar("Turning off Morning lock opens $dayName") }
                            }
                        }
                    )
                    ToggleLine(
                        title = "Growing pause",
                        subtitle = "Longer wait (10s–60s) on repeat opens",
                        checked = growingPauseOn,
                        enabled = !growingPauseOn || isSettingsDay,
                        onCheckedChange = {
                            val eng = (context.applicationContext as? com.lockout.app.LockOutApp)?.engine
                            val ok = eng?.updateGrowingPauseWithPolicy(it) ?: (it || isSettingsDay)
                            if (ok) {
                                if (eng == null) prefs.growingPauseEnabled = it
                                growingPauseOn = it
                                onEngineRuleChanged()
                            } else {
                                growingPauseOn = prefs.growingPauseEnabled
                                scope.launch { snackbar.showSnackbar("Turning off Growing pause opens $dayName") }
                            }
                        }
                    )
                    ToggleLine(
                        title = "Pick-your-time",
                        subtitle = "Choose 2, 5, or 10m when opening",
                        checked = pickTimeOn,
                        enabled = !pickTimeOn || isSettingsDay,
                        onCheckedChange = {
                            val eng = (context.applicationContext as? com.lockout.app.LockOutApp)?.engine
                            val ok = eng?.updatePickYourTimeWithPolicy(it) ?: (it || isSettingsDay)
                            if (ok) {
                                if (eng == null) prefs.pickYourTimeEnabled = it
                                pickTimeOn = it
                                onEngineRuleChanged()
                            } else {
                                pickTimeOn = prefs.pickYourTimeEnabled
                                scope.launch { snackbar.showSnackbar("Turning off Pick-your-time opens $dayName") }
                            }
                        }
                    )
                    Text(
                        text = "Daily budget: ${if (totalBudgetMin <= 0) "Off" else "${totalBudgetMin}m"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Off", 60 to "1h", 90 to "1.5h", 120 to "2h", 180 to "3h").forEach { (valMin, lbl) ->
                            val isLooser = totalBudgetMin > 0 && (valMin == 0 || valMin > totalBudgetMin)
                            FilterChip(
                                selected = totalBudgetMin == valMin,
                                enabled = !isLooser || isSettingsDay,
                                onClick = {
                                    val eng = (context.applicationContext as? com.lockout.app.LockOutApp)?.engine
                                    val ok = eng?.updateTotalDailyBudgetWithPolicy(valMin) ?: (!isLooser || isSettingsDay)
                                    if (ok) {
                                        if (eng == null) prefs.totalDailyBudgetMinutes = valMin
                                        totalBudgetMin = valMin
                                        onEngineRuleChanged()
                                    } else {
                                        totalBudgetMin = prefs.totalDailyBudgetMinutes
                                        scope.launch { snackbar.showSnackbar("Raising daily budget opens $dayName") }
                                    }
                                },
                                label = { Text(lbl) }
                            )
                        }
                    }
                }
            }

            // F7: New app quarantine until Settings Day
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToggleLine(
                        title = "Quarantine new apps",
                        subtitle = "Block newly installed apps until $dayName",
                        checked = quarantineOn,
                        enabled = !quarantineOn || isSettingsDay,
                        onCheckedChange = {
                            val eng = (context.applicationContext as? com.lockout.app.LockOutApp)?.engine
                            val ok = eng?.updateQuarantineWithPolicy(it) ?: (it || isSettingsDay)
                            if (ok) {
                                if (eng == null) prefs.newAppQuarantineEnabled = it
                                quarantineOn = it
                                onEngineRuleChanged()
                            } else {
                                quarantineOn = prefs.newAppQuarantineEnabled
                                scope.launch { snackbar.showSnackbar("Turning off app quarantine opens $dayName") }
                            }
                        }
                    )
                    quarantinedApps.forEach { q ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(q.appLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = { scope.launch { onReleaseQuarantined(q.packageName) } },
                                enabled = isSettingsDay
                            ) { Text(if (isSettingsDay) "Allow" else "Until $dayName") }
                        }
                    }
                }
            }

            // F8: "Do this instead" task list
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("\"Do this instead\" tasks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Shown on Lock & Pause screens",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newTaskTitle,
                            onValueChange = { newTaskTitle = it },
                            placeholder = { Text("e.g. Drink water, read 2 pages") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val t = newTaskTitle.trim()
                                if (t.isNotEmpty()) {
                                    newTaskTitle = ""
                                    scope.launch { onAddTask(t) }
                                }
                            },
                            enabled = newTaskTitle.isNotBlank(),
                            shape = RoundedCornerShape(50)
                        ) { Text("Add") }
                    }
                    tasks.forEach { task ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("• ${task.title}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { scope.launch { onDeleteTask(task.taskId) } }) {
                                Icon(Icons.Default.Close, contentDescription = "Delete task")
                            }
                        }
                    }
                }
            }

            // F9: Grayscale near limit (WRITE_SECURE_SETTINGS via ADB)
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToggleLine(
                        title = "Grayscale near limit",
                        subtitle = if (hasGrayscalePerm) "Turns screen grey with <= 5m left" else "Requires one-time ADB permission",
                        checked = grayscaleOn,
                        enabled = hasGrayscalePerm,
                        onCheckedChange = {
                            grayscaleOn = it
                            prefs.grayscaleNearLimitEnabled = it
                            if (!it) GrayscaleController.restoreIfOwned(context, prefs)
                        }
                    )
                    if (!hasGrayscalePerm) {
                        TextButton(onClick = { showGrayscaleSetup = !showGrayscaleSetup }) {
                            Text(if (showGrayscaleSetup) "Hide ADB setup" else "Show ADB setup")
                        }
                        if (showGrayscaleSetup) {
                            Text(
                                text = GrayscaleController.GRANT_ADB_COMMAND,
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricAmber
                            )
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Grayscale ADB", GrayscaleController.GRANT_ADB_COMMAND))
                                    scope.launch { snackbar.showSnackbar("ADB command copied") }
                                },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text("Copy ADB command") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleLine(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LockOutSwitch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}
