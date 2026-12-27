package com.lockout.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Smooth draggable circular dial (5 to 120 min, snaps to 5) with -5/+5 buttons,
 * tap-on-ring to jump, and tap centre number for custom entry (over 2 hours).
 */
@Composable
fun CircularDragDial(
    minutes: Int?, // null = Off
    maxAllowedMinutes: Int? = null,
    lockedHint: String? = null,
    onMinutesChange: (Int?) -> Unit
) {
    val context = LocalContext.current
    val noAnim = remember(context) { areAnimationsRemoved(context) }
    val haptic = LocalHapticFeedback.current
    var showTypeDialog by remember { mutableStateOf(false) }

    val currentVal = minutes ?: 0
    val maxDial = 120
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val onBg = MaterialTheme.colorScheme.onBackground

    val targetFraction = (currentVal.toFloat() / maxDial.toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (noAnim) tween(0) else tween(140, easing = FastOutSlowInEasing),
        label = "dialSweep"
    )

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

    fun angleToSnappedMinutes(pos: Offset, w: Float, h: Float): Int {
        val dx = pos.x - w / 2f
        val dy = pos.y - h / 2f
        var angleDeg = (atan2(dy, dx) * 180.0 / PI) + 90.0
        if (angleDeg < 0) angleDeg += 360.0
        val rawMin = ((angleDeg / 360.0) * maxDial).roundToInt()
        return (((rawMin + 2) / 5) * 5).coerceIn(5, maxDial)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            FilledTonalButton(
                onClick = { applyMinutes((currentVal - 5).coerceAtLeast(0)) },
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Text("-5")
            }

            Box(
                modifier = Modifier
                    .size(196.dp)
                    .pointerInput(maxAllowedMinutes) {
                        detectTapGestures { pos ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dist = hypot(pos.x - cx, pos.y - cy)
                            if (dist < size.width * 0.30f) {
                                showTypeDialog = true
                            } else {
                                applyMinutes(angleToSnappedMinutes(pos, size.width.toFloat(), size.height.toFloat()))
                            }
                        }
                    }
                    .pointerInput(maxAllowedMinutes) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            applyMinutes(angleToSnappedMinutes(change.position, size.width.toFloat(), size.height.toFloat()))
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

                    val sweep = 360f * animatedFraction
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
                        text = "Tap to type",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent
                    )
                }
            }

            val canIncrease = maxAllowedMinutes == null || currentVal < maxAllowedMinutes
            FilledTonalButton(
                onClick = { applyMinutes(currentVal + 5) },
                enabled = canIncrease,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
