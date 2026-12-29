package com.lockout.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.lockout.app.domain.SettingsDayPolicy
import java.time.format.DateTimeFormatter

@Composable
fun AutoReduceSection(
    currentLimitMinutes: Int?,
    config: AutoReduceConfig,
    existingConfig: AutoReduceConfig? = null,
    isSettingsDay: Boolean = true,
    settingsDayName: String = "Sunday",
    todayEpochDay: Long,
    history: List<LimitHistoryEntity>,
    collapsible: Boolean = false,
    onConfigChange: (AutoReduceConfig) -> Unit
) {
    val preview = AutoReduceEngine.preview(currentLimitMinutes, config, todayEpochDay)
    val dateFmt = DateTimeFormatter.ofPattern("MMM d")
    val lockExistingAutoReduce = !isSettingsDay && existingConfig?.enabled == true
    var expanded by remember(collapsible) { mutableStateOf(!collapsible) }

    val summaryLine = if (config.enabled) {
        "-${config.stepMinutes}m ${config.frequency.label.lowercase()} · min ${config.minMinutes}m"
    } else {
        "Off"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .v2Card(18.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .then(if (collapsible) Modifier.clickable { expanded = !expanded } else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto reduce", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (config.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (collapsible) {
                Icon(
                    imageVector = if (expanded) LockOutIcons.ExpandLess else LockOutIcons.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Enable auto reduce", style = MaterialTheme.typography.bodyMedium)
                    LockOutSwitch(
                        checked = config.enabled,
                        enabled = !lockExistingAutoReduce,
                        onCheckedChange = { enabled ->
                            val nextDue = if (enabled) {
                                config.nextEpochDay ?: AutoReduceEngine.scheduleFrom(todayEpochDay, config.frequency)
                            } else null
                            onConfigChange(config.copy(enabled = enabled, nextEpochDay = nextDue))
                        }
                    )
                }

                if (lockExistingAutoReduce) {
                    Text(
                        text = "Loosening Auto reduce opens $settingsDayName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = config.enabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Frequency: label stacked cleanly above chips
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Frequency", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AutoReduceFrequency.entries.forEach { freq ->
                                    val wouldLoosen = lockExistingAutoReduce && existingConfig?.let {
                                        SettingsDayPolicy.isAutoReduceLooser(
                                            oldEnabled = it.enabled,
                                            oldStep = it.stepMinutes,
                                            oldFreq = it.frequency,
                                            oldMin = it.minMinutes,
                                            newEnabled = config.enabled,
                                            newStep = config.stepMinutes,
                                            newFreq = freq,
                                            newMin = config.minMinutes
                                        )
                                    } == true
                                    FilterChip(
                                        selected = config.frequency == freq,
                                        enabled = !wouldLoosen,
                                        onClick = {
                                            onConfigChange(
                                                config.copy(
                                                    frequency = freq,
                                                    nextEpochDay = AutoReduceEngine.scheduleFrom(todayEpochDay, freq)
                                                )
                                            )
                                        },
                                        label = { Text(freq.label, maxLines = 1) }
                                    )
                                }
                            }
                        }

                        // L01: Step per reduction label stacked ABOVE single-line chips (10m stays on 1 line)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Step per reduction", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1, 5, 10).forEach { step ->
                                    val wouldLoosen = lockExistingAutoReduce && existingConfig?.let {
                                        step < it.stepMinutes
                                    } == true
                                    FilterChip(
                                        selected = config.stepMinutes == step,
                                        enabled = !wouldLoosen,
                                        onClick = { onConfigChange(config.copy(stepMinutes = step)) },
                                        label = { Text("${step}m", maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                        }

                        // Minimum (default 15 min)
                        val canRaiseMin = !lockExistingAutoReduce ||
                            (existingConfig?.let { config.minMinutes < it.minMinutes } == true)
                        StepperSettingRow(
                            label = "Minimum limit",
                            valueText = "${config.minMinutes}m",
                            incrementEnabled = canRaiseMin,
                            onDecrement = {
                                onConfigChange(config.copy(minMinutes = (config.minMinutes - 5).coerceAtLeast(5)))
                            },
                            onIncrement = {
                                val maxMin = if (lockExistingAutoReduce) existingConfig?.minMinutes ?: 180 else 180
                                onConfigChange(config.copy(minMinutes = (config.minMinutes + 5).coerceAtMost(maxMin)))
                            }
                        )

                        // Schedule summary card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (preview == null) {
                                Text(
                                    text = "Set a daily limit above to schedule auto reductions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (preview.alreadyAtOrBelowMinimum) {
                                Text(
                                    text = "Current limit (${preview.currentLimitMinutes}m) is at or below minimum (${config.minMinutes}m). It will not be raised.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                SummaryLine("Current limit", "${preview.currentLimitMinutes}m")
                                SummaryLine("Next reduction", preview.nextReductionDate?.format(dateFmt) ?: "—")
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
    }
}

@Composable
private fun StepperSettingRow(
    label: String,
    valueText: String,
    incrementEnabled: Boolean = true,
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
                enabled = incrementEnabled,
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
