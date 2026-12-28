package com.lockout.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Compact time limit editor with -5 / tap-to-type / +5 and long-press to repeat.
 * Enforces [maxAllowedMinutes] outside Settings Day.
 */
@Composable
fun CompactLimitEditor(
    minutes: Int?,
    maxAllowedMinutes: Int? = null,
    lockedHint: String? = null,
    onMinutesChange: (Int?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var showTypeDialog by remember { mutableStateOf(false) }

    val latestMinutes by rememberUpdatedState(minutes)
    val latestMax by rememberUpdatedState(maxAllowedMinutes)
    val currentVal = minutes ?: 0

    fun applyMinutes(raw: Int) {
        val clamped = raw.coerceIn(0, 600)
        val max = latestMax
        val effective = when {
            max != null && clamped > max -> max
            max != null && clamped <= 0 -> 5.coerceAtMost(max)
            else -> clamped
        }
        val next = if (effective <= 0) null else effective
        if (next != latestMinutes) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onMinutesChange(next)
        }
    }

    val canDecrease = currentVal > 0 && (maxAllowedMinutes == null || currentVal > 5)
    val canIncrease = maxAllowedMinutes == null || currentVal < maxAllowedMinutes

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .v2Card(20.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            RepeatStepButton(
                label = "-5",
                enabled = canDecrease,
                onStep = {
                    val cur = latestMinutes ?: 0
                    applyMinutes((cur - 5).coerceAtLeast(0))
                },
                scope = scope
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showTypeDialog = true }
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                val displayText = when {
                    minutes == null -> "Off"
                    minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60}h"
                    minutes >= 60 -> "${minutes / 60}h ${minutes % 60}m"
                    else -> "${minutes}m"
                }
                Text(
                    text = displayText,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap to type",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            RepeatStepButton(
                label = "+5",
                enabled = canIncrease,
                onStep = {
                    val cur = latestMinutes ?: 0
                    applyMinutes(cur + 5)
                },
                scope = scope
            )
        }

        if (lockedHint != null) {
            Text(
                text = lockedHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showTypeDialog) {
        var typed by remember { mutableStateOf(minutes?.toString() ?: "") }
        val parsed = typed.toIntOrNull()
        val wouldLoosen = maxAllowedMinutes != null && (parsed == null || parsed <= 0 || parsed > maxAllowedMinutes)
        AlertDialog(
            onDismissRequest = { showTypeDialog = false },
            title = { Text("Custom limit (minutes)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it.filter(Char::isDigit) },
                        placeholder = { Text(if (maxAllowedMinutes != null) "Max ${maxAllowedMinutes}m" else "Off (or e.g. 150)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    if (maxAllowedMinutes != null) {
                        Text(
                            text = lockedHint ?: "Cannot exceed ${maxAllowedMinutes}m today",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !wouldLoosen,
                    onClick = {
                        showTypeDialog = false
                        if (parsed == null || parsed <= 0) {
                            if (maxAllowedMinutes == null) onMinutesChange(null)
                        } else {
                            applyMinutes(parsed)
                        }
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTypeDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun RepeatStepButton(
    label: String,
    enabled: Boolean,
    onStep: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope
) {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnStep by rememberUpdatedState(onStep)
    val shape = RoundedCornerShape(50)
    val bg = if (enabled) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    val fg = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)

    Box(
        modifier = Modifier
            .widthIn(min = 64.dp)
            .height(48.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        if (!latestEnabled) return@detectTapGestures
                        var repeatJob: Job? = null
                        latestOnStep()
                        repeatJob = scope.launch {
                            delay(380L)
                            while (latestEnabled) {
                                latestOnStep()
                                delay(110L)
                            }
                        }
                        try {
                            awaitRelease()
                        } finally {
                            repeatJob?.cancel()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}
