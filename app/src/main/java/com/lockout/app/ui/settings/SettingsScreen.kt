package com.lockout.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
    settingsDay: DayOfWeek,
    isSettingsDay: Boolean,
    onUpdateTheme: (ThemeMode, Boolean, Long) -> Unit,
    onUpdateBedtime: (Boolean, Int, Int) -> Unit,
    onUpdateAutoLimits: (Boolean, Int) -> Unit,
    onExportBackup: suspend () -> String,
    onImportBackup: suspend (String) -> Result<Unit>,
    onOpenPermissions: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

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
                    if (res.isSuccess) "Backup restored" else "Restore failed: ${res.exceptionOrNull()?.message}"
                )
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Theme Section
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Theme", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = { onUpdateTheme(mode, useMaterialYou, accentColorArgb) },
                                    label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Material You (Dynamic Color)")
                            Switch(
                                checked = useMaterialYou,
                                onCheckedChange = { onUpdateTheme(themeMode, it, accentColorArgb) }
                            )
                        }
                        if (!useMaterialYou) {
                            Spacer(Modifier.height(6.dp))
                            Text("Accent Color", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                            val swatches = listOf(0xFF6750A4L, 0xFF006A6AL, 0xFFB3261EL, 0xFF1976D2L, 0xFF2E7D32L)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                swatches.forEach { argb ->
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(
                                                width = if (argb == accentColorArgb) 3.dp else 1.dp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                shape = CircleShape
                                            )
                                            .clickable { onUpdateTheme(themeMode, false, argb) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bedtime Section
            item {
                var startH by remember(bedtimeStartMinute) { mutableIntStateOf(bedtimeStartMinute / 60) }
                var endH by remember(bedtimeEndMinute) { mutableIntStateOf(bedtimeEndMinute / 60) }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Bedtime Block", style = MaterialTheme.typography.titleMedium)
                            Switch(
                                checked = bedtimeEnabled,
                                onCheckedChange = { onUpdateBedtime(it, startH * 60, endH * 60) }
                            )
                        }
                        Text(
                            text = "Active from ${String.format("%02d:00", startH)} to ${String.format("%02d:00", endH)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                startH = (startH + 1) % 24
                                onUpdateBedtime(bedtimeEnabled, startH * 60, endH * 60)
                            }) { Text("Start +1h") }
                            OutlinedButton(onClick = {
                                endH = (endH + 1) % 24
                                onUpdateBedtime(bedtimeEnabled, startH * 60, endH * 60)
                            }) { Text("End +1h") }
                        }
                    }
                }
            }

            // Auto Limits Section
            item {
                var cutPct by remember(autoLimitCutPercent) { mutableIntStateOf(autoLimitCutPercent) }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto Limits", style = MaterialTheme.typography.titleMedium)
                            Switch(
                                checked = autoLimitsEnabled,
                                onCheckedChange = { onUpdateAutoLimits(it, cutPct) }
                            )
                        }
                        Text(
                            text = "Cut 7-day average screen time by $cutPct% automatically (increases wait until tomorrow).",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = cutPct.toFloat(),
                            onValueChange = { cutPct = it.toInt() },
                            onValueChangeFinished = { onUpdateAutoLimits(autoLimitsEnabled, cutPct) },
                            valueRange = 5f..60f
                        )
                    }
                }
            }

            // Backup & Restore + Settings Day
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Backup & Restore", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Settings Day: ${settingsDay.getDisplayName(TextStyle.FULL, Locale.getDefault())}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { exportLauncher.launch("lockout-backup.json") },
                                modifier = Modifier.weight(1f)
                            ) { Text("Export") }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("application/json")) },
                                enabled = isSettingsDay,
                                modifier = Modifier.weight(1f)
                            ) { Text("Restore") }
                        }
                        if (!isSettingsDay) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Restore is only allowed on your Settings Day.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onOpenPermissions,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Review Permissions & Onboarding")
                }
            }
        }
    }
}
