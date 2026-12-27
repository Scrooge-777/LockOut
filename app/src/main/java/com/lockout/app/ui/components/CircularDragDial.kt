package com.lockout.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Large circular drag dial (5 to 120 min, snaps to 5) with -5/+5 buttons
 * and Custom entry (tap centre or "Custom" button) for over 2 hours.
 */
@Composable
fun CircularDragDial(
    minutes: Int?, // null = Off
    maxAllowedMinutes: Int? = null,
    lockedHint: String? = null,
    onMinutesChange: (Int?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showTypeDialog by remember { mutableStateOf(false) }

    val currentVal = minutes ?: 0
    val maxDial = 120
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val onBg = MaterialTheme.colorScheme.onBackground

    fun applyMinutes(raw: Int) {
        val clamped = raw.coerceIn(0, 600)
        val effective = if (maxAllowedMinutes != null && clamped > maxAllowedMinutes) {
            maxAllowedMinutes
        } else if (maxAllowedMinutes != null && clamped == 0) {
            maxAllowedMinutes
        } else {
            clamped
        }
        val next = if (effective <= 0) null else effective
        if (next != minutes) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onMinutesChange(next)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            FilledTonalButton(
                onClick = { applyMinutes((currentVal - 5).coerceAtLeast(0)) },
                shape = RoundedCornerShape(50)
            ) {
                Text("-5")
            }

            Box(
                modifier = Modifier
                    .size(204.dp)
                    .pointerInput(maxAllowedMinutes) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            var angleDeg = (atan2(dy, dx) * 180.0 / PI) + 90.0
                            if (angleDeg < 0) angleDeg += 360.0
                            val rawMin = ((angleDeg / 360.0) * maxDial).roundToInt()
                            val snapped = (((rawMin + 2) / 5) * 5).coerceIn(5, maxDial)
                            applyMinutes(snapped)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val strokePx = 16.dp.toPx()
                    val diameter = size.minDimension - strokePx
                    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                    val arcSize = Size(diameter, diameter)

                    drawArc(
                        color = track,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx)
                    )

                    val fraction = (currentVal.toFloat() / maxDial.toFloat()).coerceIn(0f, 1f)
                    val sweep = 360f * fraction
                    if (sweep > 0f) {
                        drawArc(
                            color = accent,
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }

                    val rad = Math.toRadians((sweep - 90f).toDouble())
                    val r = diameter / 2f
                    val kx = size.width / 2f + (r * cos(rad)).toFloat()
                    val ky = size.height / 2f + (r * sin(rad)).toFloat()
                    drawCircle(
                        color = onBg,
                        radius = 9.dp.toPx(),
                        center = Offset(kx, ky)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { showTypeDialog = true }
                ) {
                    val displayText = when {
                        minutes == null -> "Off"
                        minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60}h"
                        minutes >= 60 -> "${minutes / 60}h ${minutes % 60}m"
                        else -> "${minutes}m"
                    }
                    Text(
                        text = displayText,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = onBg
                    )
                    Text(
                        text = "Custom",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent
                    )
                }
            }

            val canIncrease = maxAllowedMinutes == null || currentVal < maxAllowedMinutes
            FilledTonalButton(
                onClick = { applyMinutes(currentVal + 5) },
                enabled = canIncrease,
                shape = RoundedCornerShape(50)
            ) {
                Text("+5")
            }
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
        AlertDialog(
            onDismissRequest = { showTypeDialog = false },
            title = { Text("Custom limit (minutes)") },
            text = {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it.filter(Char::isDigit) },
                    placeholder = { Text("Off (or e.g. 150)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = typed.toIntOrNull()
                    showTypeDialog = false
                    if (parsed == null || parsed <= 0) {
                        if (maxAllowedMinutes == null) onMinutesChange(null)
                    } else {
                        applyMinutes(parsed)
                    }
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTypeDialog = false }) { Text("Cancel") }
            }
        )
    }
}
