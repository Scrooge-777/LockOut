package com.lockout.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lockout.app.BuildConfig
import com.lockout.app.data.prefs.ThemeMode
import com.lockout.app.domain.LiveTimerMath
import com.lockout.app.ui.components.LockOutSwitch
import com.lockout.app.ui.components.v2Card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    useMaterialYou: Boolean,
    accentColorArgb: Long,
    bedtimeEnabled: Boolean,
    bedtimeStartMinute: Int,
    bedtimeEndMinute: Int,
    pauseBeforeOpenEnabled: Boolean,
    pauseDurationSeconds: Int,
    askWhyEnabled: Boolean,
    anyPauseEnabled: Boolean = pauseBeforeOpenEnabled,
    protectionCheckEnabled: Boolean,
    showAutoReduceOption: Boolean = false,
    settingsDay: DayOfWeek,
    isSettingsDay: Boolean,
    debugUnlocked: Boolean,
    debugUnlockRemainingMillis: Long = 0L,
    debugDayOffset: Int = 0,
    tempDevMenuUnlocked: Boolean = false,
    onToggleTempDevMenu: (Boolean) -> Unit = {},
    onToggleDebugUnlock: () -> Unit,
    onShiftDebugDay: (Int) -> Unit = {},
    onResetDebugDateAndClock: () -> Unit = {},
    onUpdateTheme: (ThemeMode, Boolean, Long) -> Unit,
    onUpdateBedtime: (Boolean, Int, Int) -> Unit,
    onUpdateNewOptions: (Boolean, Int, Boolean, Boolean) -> Unit,
    onToggleShowAutoReduce: (Boolean) -> Unit = {},
    onExportBackup: suspend () -> String,
    onImportBackup: suspend (String) -> Result<Unit>,
    onOpenPermissions: () -> Unit,
    onOpenLimits: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onOpenHealth: () -> Unit = {},
    onOpenProtection: () -> Unit = {},
    onOpenFocusRules: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var editingStartBedtime by remember { mutableStateOf(false) }
    var editingEndBedtime by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val json = onExportBackup()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                }
                snackbarHostState.showSnackbar("Backup exported")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                }
                val res = onImportBackup(text)
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "Backup restored" else "Restore failed"
                )
            }
        }
    }

    val dayName = settingsDay.getDisplayName(TextStyle.FULL, Locale.getDefault())

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text("Settings", style = MaterialTheme.typography.headlineMedium) },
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
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Look
            item {
                SettingsCategoryCard(title = "Look") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onUpdateTheme(mode, useMaterialYou, accentColorArgb) },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    RowDivider()
                    SettingSwitchRow(
                        title = "Material You",
                        subtitle = "Match phone wallpaper colours",
                        checked = useMaterialYou,
                        onCheckedChange = { onUpdateTheme(themeMode, it, accentColorArgb) }
                    )
                    if (!useMaterialYou) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Accent colour",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val swatches = listOf(0xFFC6FF3DL, 0xFF7A6BFFL, 0xFFFF8A65L, 0xFF3DD6F5L, 0xFFFFB84DL)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                swatches.forEach { argb ->
                                    Box(
                                        modifier = Modifier
                                            .size(if (argb == accentColorArgb) 38.dp else 30.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .clickable { onUpdateTheme(themeMode, false, argb) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Limits
            item {
                SettingsCategoryCard(title = "Limits") {
                    SettingActionRow(
                        title = "Settings day: $dayName",
                        subtitle = if (isSettingsDay) {
                            "Unlocked today · changes apply tomorrow"
                        } else {
                            "Loosening opens every $dayName"
                        },
                        actionLabel = "Manage",
                        onClick = onOpenLimits
                    )
                    RowDivider()
                    SettingSwitchRow(
                        title = "Show Auto reduce",
                        subtitle = "Auto-step limits down on app sheets",
                        checked = showAutoReduceOption,
                        onCheckedChange = onToggleShowAutoReduce
                    )
                }
            }

            // 3. Focus
            item {
                var pauseSec by remember(pauseDurationSeconds) { mutableIntStateOf(pauseDurationSeconds) }
                SettingsCategoryCard(title = "Focus") {
                    SettingSwitchRow(
                        title = "Pause before opening",
                        subtitle = "Short countdown before opening limited apps",
                        checked = pauseBeforeOpenEnabled,
                        onCheckedChange = { onUpdateNewOptions(it, pauseSec, askWhyEnabled, protectionCheckEnabled) }
                    )
                    if (pauseBeforeOpenEnabled) {
                        Text(
                            text = "Duration: ${pauseSec}s (3–60s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = pauseSec.toFloat(),
                            onValueChange = { pauseSec = it.toInt().coerceIn(3, 60) },
                            onValueChangeFinished = {
                                onUpdateNewOptions(pauseBeforeOpenEnabled, pauseSec, askWhyEnabled, protectionCheckEnabled)
                            },
                            valueRange = 3f..60f
                        )
                    }
                    if (anyPauseEnabled || pauseBeforeOpenEnabled || askWhyEnabled) {
                        RowDivider()
                        SettingSwitchRow(
                            title = "Ask why",
                            subtitle = "Pick Bored, Reply, Work, or Other before opening",
                            checked = askWhyEnabled,
                            onCheckedChange = { onUpdateNewOptions(pauseBeforeOpenEnabled, pauseSec, it, protectionCheckEnabled) }
                        )
                    }
                    RowDivider()
                    SettingSwitchRow(
                        title = "Protection check on Today",
                        subtitle = "Warn if a needed permission turns off",
                        checked = protectionCheckEnabled,
                        onCheckedChange = { onUpdateNewOptions(pauseBeforeOpenEnabled, pauseSec, askWhyEnabled, it) }
                    )
                }
            }

            // 4. Bedtime
            item {
                SettingsCategoryCard(title = "Bedtime") {
                    SettingSwitchRow(
                        title = "Enable bedtime block",
                        subtitle = "Lock selected apps overnight",
                        checked = bedtimeEnabled,
                        onCheckedChange = { onUpdateBedtime(it, bedtimeStartMinute, bedtimeEndMinute) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { editingStartBedtime = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Start ${formatTime(bedtimeStartMinute)}")
                        }
                        OutlinedButton(
                            onClick = { editingEndBedtime = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("End ${formatTime(bedtimeEndMinute)}")
                        }
                    }
                }
            }

            // 5. Backup
            item {
                SettingsCategoryCard(title = "Backup") {
                    Text(
                        text = if (isSettingsDay) "Export anytime · Restore open today"
                        else "Export anytime · Restore opens on $dayName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { exportLauncher.launch("lockout-backup.json") },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Export") }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json")) },
                            enabled = isSettingsDay,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text(if (isSettingsDay) "Restore" else "Restore ($dayName)") }
                    }
                }
            }

            // 6. Permissions & Health & Strict Protection
            item {
                SettingsCategoryCard(title = "Protection & health") {
                    SettingActionRow(
                        title = "Protection health",
                        subtitle = "Service status, battery & permissions",
                        actionLabel = "Open",
                        onClick = onOpenHealth
                    )
                    RowDivider()
                    SettingActionRow(
                        title = "Strict protection",
                        subtitle = "Device Owner & uninstall lock",
                        actionLabel = "Open",
                        onClick = onOpenProtection
                    )
                    RowDivider()
                    SettingActionRow(
                        title = "Focus & extra rules",
                        subtitle = "Focus Now, schedules & extra locks",
                        actionLabel = "Open",
                        onClick = onOpenFocusRules
                    )
                    RowDivider()
                    SettingActionRow(
                        title = "Review permissions",
                        subtitle = "Check setup steps",
                        actionLabel = "Open",
                        onClick = onOpenPermissions
                    )
                }
            }

            // 7. Help / User manual (always readable even when Settings Day is locked)
            item {
                SettingsCategoryCard(title = "Help") {
                    SettingActionRow(
                        title = "User manual",
                        subtitle = "Guides & troubleshooting",
                        actionLabel = "Open",
                        onClick = onOpenHelp
                    )
                }
            }

            // Developer (Debug builds OR temporary 7-tap unlock tracked in CLEANUP_LIST.md)
            if (BuildConfig.DEBUG || tempDevMenuUnlocked) {
                item {
                    SettingsCategoryCard(title = "Developer (TEMP)") {
                        Text(
                            text = "Testing only: pauses all locks & Settings Day for 30 min, or shifts test day.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onToggleDebugUnlock,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(
                                if (debugUnlocked) {
                                    val rem = LiveTimerMath.formatMmSs(debugUnlockRemainingMillis)
                                    "Stop Unlock ($rem left)"
                                } else {
                                    "Unlock Everything (30m)"
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onShiftDebugDay(1) },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("+1 Test Day (${debugDayOffset}d)") }
                            OutlinedButton(
                                onClick = onResetDebugDateAndClock,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("Reset Clock") }
                        }
                        if (!BuildConfig.DEBUG && tempDevMenuUnlocked) {
                            TextButton(
                                onClick = {
                                    onToggleTempDevMenu(false)
                                    scope.launch { snackbarHostState.showSnackbar("Developer menu hidden") }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Hide Developer menu") }
                        }
                    }
                }
            }

            item {
                var tapCount by remember { mutableIntStateOf(0) }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "LockOut v${BuildConfig.VERSION_NAME} · Offline",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable {
                            if (!tempDevMenuUnlocked) {
                                tapCount++
                                if (tapCount >= 7) {
                                    tapCount = 0
                                    onToggleTempDevMenu(true)
                                    scope.launch { snackbarHostState.showSnackbar("Developer (TEMP) unlocked below") }
                                } else if (tapCount >= 4) {
                                    scope.launch { snackbarHostState.showSnackbar("${7 - tapCount} more taps for Developer (TEMP)") }
                                }
                            }
                        }
                        .padding(vertical = 8.dp)
                )
            }
        }
    }

    if (editingStartBedtime) {
        BedtimePickerDialog(
            initialMinute = bedtimeStartMinute,
            title = "Bedtime start",
            onDismiss = { editingStartBedtime = false },
            onConfirm = { min ->
                editingStartBedtime = false
                onUpdateBedtime(bedtimeEnabled, min, bedtimeEndMinute)
            }
        )
    }

    if (editingEndBedtime) {
        BedtimePickerDialog(
            initialMinute = bedtimeEndMinute,
            title = "Bedtime end",
            onDismiss = { editingEndBedtime = false },
            onConfirm = { min ->
                editingEndBedtime = false
                onUpdateBedtime(bedtimeEnabled, bedtimeStartMinute, min)
            }
        )
    }
}

@Composable
private fun SettingsCategoryCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .v2Card(22.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        content()
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LockOutSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingActionRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(actionLabel)
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BedtimePickerDialog(
    initialMinute: Int,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
        is24Hour = true
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun formatTime(totalMin: Int): String = String.format("%02d:%02d", totalMin / 60, totalMin % 60)
