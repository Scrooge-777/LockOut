package com.lockout.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import androidx.compose.ui.unit.dp
import com.lockout.app.BuildConfig
import com.lockout.app.data.prefs.ThemeMode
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
    autoLimitsEnabled: Boolean,
    autoLimitCutPercent: Int,
    pauseBeforeOpenEnabled: Boolean,
    pauseDurationSeconds: Int,
    askWhyEnabled: Boolean,
    protectionCheckEnabled: Boolean,
    settingsDay: DayOfWeek,
    isSettingsDay: Boolean,
    debugUnlocked: Boolean,
    onToggleDebugUnlock: () -> Unit,
    onUpdateTheme: (ThemeMode, Boolean, Long) -> Unit,
    onUpdateBedtime: (Boolean, Int, Int) -> Unit,
    onUpdateAutoLimits: (Boolean, Int) -> Unit,
    onUpdateNewOptions: (Boolean, Int, Boolean, Boolean) -> Unit,
    onExportBackup: suspend () -> String,
    onImportBackup: suspend (String) -> Result<Unit>,
    onOpenPermissions: () -> Unit,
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

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeTopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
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
                start = 24.dp,
                end = 24.dp,
                top = innerPadding.calculateTopPadding() + 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Appearance
            item { SectionHeader("Appearance") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onUpdateTheme(mode, useMaterialYou, accentColorArgb) },
                            label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Material You", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = useMaterialYou,
                        onCheckedChange = { onUpdateTheme(themeMode, it, accentColorArgb) }
                    )
                }
            }
            if (!useMaterialYou) {
                item {
                    val swatches = listOf(0xFFC8FF4DL, 0xFF8B7CFFL, 0xFFFF8A65L, 0xFF4DD8FFL, 0xFFFFC65CL)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        swatches.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .size(if (argb == accentColorArgb) 38.dp else 32.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .clickable { onUpdateTheme(themeMode, false, argb) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }

            // Bedtime
            item { SectionHeader("Bedtime") }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable bedtime block", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = bedtimeEnabled,
                        onCheckedChange = { onUpdateBedtime(it, bedtimeStartMinute, bedtimeEndMinute) }
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { editingStartBedtime = true },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Start: ${formatTime(bedtimeStartMinute)}")
                    }
                    OutlinedButton(
                        onClick = { editingEndBedtime = true },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("End: ${formatTime(bedtimeEndMinute)}")
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }

            // Auto limits
            item { SectionHeader("Auto limits") }
            item {
                var cutPct by remember(autoLimitCutPercent) { mutableIntStateOf(autoLimitCutPercent) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable auto limits", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = autoLimitsEnabled,
                            onCheckedChange = { onUpdateAutoLimits(it, cutPct) }
                        )
                    }
                    Text(
                        text = "Reduction: $cutPct%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = cutPct.toFloat(),
                        onValueChange = { cutPct = it.toInt() },
                        onValueChangeFinished = { onUpdateAutoLimits(autoLimitsEnabled, cutPct) },
                        valueRange = 5f..60f
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }

            // Mindful pause & Protection options
            item { SectionHeader("Focus options") }
            item {
                var pauseSec by remember(pauseDurationSeconds) { mutableIntStateOf(pauseDurationSeconds) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Pause before opening", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = pauseBeforeOpenEnabled,
                            onCheckedChange = { onUpdateNewOptions(it, pauseSec, askWhyEnabled, protectionCheckEnabled) }
                        )
                    }
                    if (pauseBeforeOpenEnabled) {
                        Text(
                            text = "Breathing pause: ${pauseSec}s",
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
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ask why on pause screen", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = askWhyEnabled,
                            onCheckedChange = { onUpdateNewOptions(pauseBeforeOpenEnabled, pauseSec, it, protectionCheckEnabled) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Protection check on Today", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = protectionCheckEnabled,
                            onCheckedChange = { onUpdateNewOptions(pauseBeforeOpenEnabled, pauseSec, askWhyEnabled, it) }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }

            // Settings day
            item { SectionHeader("Settings day") }
            item {
                val dayName = settingsDay.getDisplayName(TextStyle.FULL, Locale.getDefault())
                Text(
                    text = "You can loosen limits every $dayName.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item { Spacer(Modifier.height(16.dp)) }

            // Backup
            item { SectionHeader("Backup") }
            item {
                Text(
                    text = if (isSettingsDay) "Export anytime. Restore is unlocked today."
                    else "Export anytime. Restore is locked until Settings day.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { exportLauncher.launch("lockout-backup.json") },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Export") }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json")) },
                        enabled = isSettingsDay,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Restore") }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }

            // Permissions
            item { SectionHeader("Permissions") }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(onClick = onOpenPermissions),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Review permissions & onboarding",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Developer (Debug builds only)
            if (BuildConfig.DEBUG) {
                item { Spacer(Modifier.height(16.dp)) }
                item { SectionHeader("Developer") }
                item {
                    Button(
                        onClick = onToggleDebugUnlock,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(
                            if (debugUnlocked) "Resume Locks" else "Unlock Everything (30m)"
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "LockOut · Offline & private · v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun SectionHeader(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        HorizontalDivider(color = MaterialTheme.colorScheme.surface)
    }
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
