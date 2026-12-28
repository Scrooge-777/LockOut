package com.lockout.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lockout.app.data.db.LimitHistoryEntity
import com.lockout.app.domain.AutoReduceConfig
import com.lockout.app.domain.AutoReduceEngine
import com.lockout.app.domain.AutoReduceFrequency
import java.time.format.DateTimeFormatter

@Composable
fun AutoReduceSection(
    currentLimitMinutes: Int?,
    config: AutoReduceConfig,
    todayEpochDay: Long,
    history: List<LimitHistoryEntity>,
    onConfigChange: (AutoReduceConfig) -> Unit
) {
    val preview = AutoReduceEngine.preview(currentLimitMinutes, config, todayEpochDay)
    val dateFmt = DateTimeFormatter.ofPattern("MMM d")

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Auto reduce", style = MaterialTheme.typography.titleMedium)
            Switch(
                checked = config.enabled,
                onCheckedChange = { enabled ->
                    val nextDue = if (enabled) {
                        config.nextEpochDay ?: AutoReduceEngine.scheduleFrom(todayEpochDay, config.frequency)
                    } else null
                    onConfigChange(config.copy(enabled = enabled, nextEpochDay = nextDue))
                }
            )
        }

        AnimatedVisibility(visible = config.enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Frequency: Daily / Weekly (default Weekly)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Frequency", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AutoReduceFrequency.entries.forEach { freq ->
                            FilterChip(
                                selected = config.frequency == freq,
                                onClick = {
                                    onConfigChange(
                                        config.copy(
                                            frequency = freq,
                                            nextEpochDay = AutoReduceEngine.scheduleFrom(todayEpochDay, freq)
                                        )
                                    )
                                },
                                label = { Text(freq.label) }
                            )
                        }
                    }
                }

                // Step picker: 1m / 5m / 10m (default 5m)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Step per reduction", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 5, 10).forEach { step ->
                            FilterChip(
                                selected = config.stepMinutes == step,
                                onClick = { onConfigChange(config.copy(stepMinutes = step)) },
                                label = { Text("${step}m") }
                            )
                        }
                    }
                }

                // Minimum (default 15 min)
                StepperSettingRow(
                    label = "Minimum limit",
                    valueText = "${config.minMinutes}m",
                    onDecrement = {
                        onConfigChange(config.copy(minMinutes = (config.minMinutes - 5).coerceAtLeast(5)))
                    },
                    onIncrement = {
                        onConfigChange(config.copy(minMinutes = (config.minMinutes + 5).coerceAtMost(180)))
                    }
                )

                // Schedule summary card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (preview == null) {
                        Text(
                            text = "Set a daily limit above to schedule auto reductions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (preview.alreadyAtOrBelowMinimum) {
                        Text(
                            text = "Current limit (${preview.currentLimitMinutes}m) is already at or below minimum (${config.minMinutes}m). It will not be raised.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        SummaryLine("Current limit", "${preview.currentLimitMinutes}m")
                        SummaryLine(
                            "Next reduction",
                            preview.nextReductionDate?.format(dateFmt) ?: "—"
                        )
                        SummaryLine("New value", "${preview.nextLimitMinutes}m (at midnight)")
                        SummaryLine("Final target", "${preview.finalTargetMinutes}m")
                    }
                }
            }
        }

        // Limit History Graph
        if (history.size >= 2) {
            LimitHistoryGraph(history = history)
        } else if (history.size == 1) {
            Text(
                text = "Limit history: ${history[0].limitMinutes}m (more points appear as limits change)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StepperSettingRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onDecrement,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) { Text("-") }
            Text(valueText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            FilledTonalButton(
                onClick = onIncrement,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) { Text("+") }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun LimitHistoryGraph(
    history: List<LimitHistoryEntity>,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val maxVal = (history.maxOfOrNull { it.limitMinutes } ?: 60).coerceAtLeast(15).toFloat()
    val minVal = (history.minOfOrNull { it.limitMinutes } ?: 0).coerceAtLeast(0).toFloat()
    val span = (maxVal - minVal).coerceAtLeast(10f)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Limit history",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(trackColor)
                .padding(12.dp)
        ) {
            val stepX = if (history.size > 1) size.width / (history.size - 1) else 0f
            val path = Path()
            history.forEachIndexed { idx, entry ->
                val x = idx * stepX
                val normY = ((entry.limitMinutes - minVal) / span).coerceIn(0f, 1f)
                val y = size.height - (normY * size.height)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x, y))
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "Start: ${history.first().limitMinutes}m",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Now: ${history.last().limitMinutes}m",
                style = MaterialTheme.typography.bodySmall,
                color = lineColor
            )
        }
    }
}
