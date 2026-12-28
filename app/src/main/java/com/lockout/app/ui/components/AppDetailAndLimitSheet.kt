package com.lockout.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lockout.app.BuildConfig
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.LimitHistoryEntity
import com.lockout.app.domain.AutoReduceConfig
import com.lockout.app.domain.AutoReduceFrequency
import com.lockout.app.domain.DailyBarPoint
import com.lockout.app.domain.LiveTimerMath
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppDetailAndLimitSheet(
    packageName: String,
    appLabel: String,
    todayUsageMillis: Long,
    bars7Day: List<DailyBarPoint>,
    existing: AppRuleEntity?,
    todayEpochDay: Long = 0L,
    nowEpochMs: Long = System.currentTimeMillis(),
    isAppActiveNow: Boolean = false,
    limitHistory: List<LimitHistoryEntity> = emptyList(),
    isSettingsDay: Boolean = true,
    settingsDayName: String = "Sunday",
    isInGroup: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (AppRuleEntity) -> Unit,
    onTempRemove: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    var selectedDailyMin by remember(packageName, existing) { mutableStateOf(existing?.dailyLimitMinutes) }
    var showMoreOptions by remember(packageName, existing) { mutableStateOf(false) }
    var openLimit by remember(packageName, existing) { mutableStateOf(existing?.dailyOpenLimit?.toString() ?: "") }
    var sessionMin by remember(packageName, existing) { mutableStateOf(existing?.sessionLimitMinutes?.toString() ?: "") }
    var cooldownMin by remember(packageName, existing) { mutableStateOf(existing?.sessionCooldownMinutes?.toString() ?: "") }
    var bedtime by remember(packageName, existing) { mutableStateOf(existing?.bedtimeEnabled ?: false) }
    var domains by remember(packageName, existing) { mutableStateOf(existing?.blockedDomainsCsv ?: "") }
    var autoReduceConfig by remember(packageName, existing) {
        mutableStateOf(
            AutoReduceConfig(
                enabled = existing?.autoReduceEnabled ?: false,
                stepMinutes = existing?.autoReduceStepMinutes ?: 5,
                frequency = AutoReduceFrequency.fromString(existing?.autoReduceFrequency),
                minMinutes = existing?.autoReduceMinMinutes ?: 15,
                nextEpochDay = existing?.autoReduceNextEpochDay,
                notifiedEpochDay = existing?.autoReduceNotifiedEpochDay
            )
        )
    }

    val maxAllowed = if (!isSettingsDay) existing?.dailyLimitMinutes else null
    val lockedHint = if (maxAllowed != null) "Loosening opens $settingsDayName" else null

    val suggestedPreset = when {
        todayUsageMillis >= 45 * 60_000L -> 30
        todayUsageMillis >= 20 * 60_000L -> 15
        else -> 60
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIconImage(packageName = packageName, contentDescription = appLabel, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(appLabel, style = MaterialTheme.typography.titleLarge)
                        val infoText = buildString {
                            append("Today: ${formatQuietDuration(todayUsageMillis)}")
                            val lim = selectedDailyMin ?: existing?.dailyLimitMinutes
                            if (lim != null) {
                                val leftMs = (lim * 60_000L - todayUsageMillis).coerceAtLeast(0L)
                                append(if (leftMs <= 0L) " · Locked" else " · Left: ${LiveTimerMath.formatHms(leftMs)}")
                            }
                            if (autoReduceConfig.enabled) {
                                append(" · Auto -${autoReduceConfig.stepMinutes}m ${autoReduceConfig.frequency.label.lowercase()}")
                            }
                        }
                        Text(
                            text = infoText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Live countdown ring matching real usage (pauses when app isn't active)
                val activeLimitMin = selectedDailyMin ?: existing?.dailyLimitMinutes
                if (activeLimitMin != null && activeLimitMin > 0) {
                    val limitMs = activeLimitMin * 60_000L
                    val leftMs = (limitMs - todayUsageMillis).coerceAtLeast(0L)
                    val isLocked = leftMs <= 0L
                    val ringProgress = if (isLocked) {
                        val unlockMs = LiveTimerMath.remainingUntilMidnightMillis(nowEpochMs, ZoneId.systemDefault())
                        (unlockMs.toFloat() / (24f * 3_600_000f)).coerceIn(0f, 1f)
                    } else {
                        (leftMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f)
                    }
                    val ringLabel = if (isLocked) {
                        LiveTimerMath.formatHms(LiveTimerMath.remainingUntilMidnightMillis(nowEpochMs, ZoneId.systemDefault()))
                    } else {
                        LiveTimerMath.formatHms(leftMs)
                    }
                    val subLabel = when {
                        isLocked -> "unlocks in"
                        isAppActiveNow -> "left · live"
                        else -> "paused · not in use"
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        DrainingTimerRing(
                            progress = ringProgress,
                            modifier = Modifier.size(136.dp),
                            strokeWidth = 12.dp
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = ringLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = subLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 7-day chart
                if (bars7Day.isNotEmpty()) {
                    val barColor = MaterialTheme.colorScheme.primary
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    val maxVal = (bars7Day.maxOfOrNull { it.totalForegroundMillis } ?: 1L).coerceAtLeast(1L).toFloat()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Last 7 days", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                        ) {
                            val count = bars7Day.size.coerceAtLeast(1)
                            val gap = 10.dp.toPx()
                            val barW = (size.width - gap * (count - 1)) / count
                            bars7Day.forEachIndexed { idx, pt ->
                                val x = idx * (barW + gap)
                                drawRoundRect(
                                    color = trackColor,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barW, size.height),
                                    cornerRadius = CornerRadius(8f, 8f)
                                )
                                if (pt.totalForegroundMillis > 0L) {
                                    val h = ((pt.totalForegroundMillis.toFloat() / maxVal) * size.height).coerceAtLeast(6f)
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(x, size.height - h),
                                        size = Size(barW, h),
                                        cornerRadius = CornerRadius(8f, 8f)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            bars7Day.forEach { pt ->
                                val lbl = LocalDate.ofEpochDay(pt.epochDay)
                                    .dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                                Text(lbl, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                // One-tap presets: Strict 15m, Medium 30m, Light 1h
                Text("Quick presets", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        15 to "Strict 15m",
                        30 to "Medium 30m",
                        60 to "Light 1h"
                    ).forEach { (mins, baseLabel) ->
                        val allowed = maxAllowed == null || mins <= maxAllowed
                        val label = if (mins == suggestedPreset) "$baseLabel · Suggested" else baseLabel
                        FilterChip(
                            selected = selectedDailyMin == mins,
                            enabled = allowed,
                            onClick = { selectedDailyMin = mins },
                            label = { Text(label) }
                        )
                    }
                }

                // Circular drag dial + -5/+5 + tap-to-type
                CircularDragDial(
                    minutes = selectedDailyMin,
                    maxAllowedMinutes = maxAllowed,
                    lockedHint = lockedHint,
                    onMinutesChange = { selectedDailyMin = it }
                )

                // Phase 2: Auto Reduce + Limit History Graph
                AutoReduceSection(
                    currentLimitMinutes = selectedDailyMin,
                    config = autoReduceConfig,
                    todayEpochDay = todayEpochDay,
                    history = limitHistory,
                    onConfigChange = { autoReduceConfig = it }
                )

                // Collapsed "More options"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showMoreOptions = !showMoreOptions },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("More options", style = MaterialTheme.typography.titleMedium)
                    Icon(
                        imageVector = if (showMoreOptions) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (showMoreOptions) "Collapse" else "Expand"
                    )
                }

                AnimatedVisibility(visible = showMoreOptions) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = openLimit,
                            onValueChange = { openLimit = it.filter(Char::isDigit) },
                            label = { Text("Daily open limit") },
                            placeholder = { Text("Off") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = sessionMin,
                                onValueChange = { sessionMin = it.filter(Char::isDigit) },
                                label = { Text("Session (min)") },
                                placeholder = { Text("Off") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = cooldownMin,
                                onValueChange = { cooldownMin = it.filter(Char::isDigit) },
                                label = { Text("Cooldown (min)") },
                                placeholder = { Text("Off") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Bedtime block", style = MaterialTheme.typography.bodyLarge)
                            Switch(checked = bedtime, onCheckedChange = { bedtime = it })
                        }

                        OutlinedTextField(
                            value = domains,
                            onValueChange = { domains = it },
                            label = { Text("Websites") },
                            placeholder = { Text("Off (e.g. instagram.com, x.com)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val hasAnyRule = selectedDailyMin != null ||
                            openLimit.toIntOrNull() != null ||
                            sessionMin.toIntOrNull() != null ||
                            bedtime ||
                            domains.isNotBlank()
                        onSave(
                            AppRuleEntity(
                                packageName = packageName,
                                appLabel = appLabel,
                                dailyLimitMinutes = selectedDailyMin,
                                dailyOpenLimit = openLimit.toIntOrNull(),
                                sessionLimitMinutes = sessionMin.toIntOrNull(),
                                sessionCooldownMinutes = cooldownMin.toIntOrNull(),
                                bedtimeEnabled = bedtime,
                                blockedDomainsCsv = domains.trim(),
                                isEnabled = hasAnyRule,
                                autoReduceEnabled = autoReduceConfig.enabled,
                                autoReduceStepMinutes = autoReduceConfig.stepMinutes,
                                autoReduceFrequency = autoReduceConfig.frequency.name,
                                autoReduceMinMinutes = autoReduceConfig.minMinutes,
                                autoReduceNextEpochDay = autoReduceConfig.nextEpochDay,
                                autoReduceNotifiedEpochDay = autoReduceConfig.notifiedEpochDay
                            )
                        )
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text("Save")
                }

                if (existing != null && existing.isEnabled) {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            onSave(
                                existing.copy(
                                    dailyLimitMinutes = null,
                                    dailyOpenLimit = null,
                                    sessionLimitMinutes = null,
                                    sessionCooldownMinutes = null,
                                    bedtimeEnabled = false,
                                    blockedDomainsCsv = "",
                                    isEnabled = false,
                                    autoReduceEnabled = false,
                                    autoReduceNextEpochDay = null
                                )
                            )
                        },
                        enabled = isSettingsDay,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (isSettingsDay) "Remove limit (applies tomorrow)"
                            else "Remove limit (opens $settingsDayName)"
                        )
                    }
                }

                // TEMPORARY (debug builds only): remove app immediately during testing.
                // Tracked in CLEANUP_LIST.md to remove after final build.
                if (BuildConfig.DEBUG && onTempRemove != null && (existing?.isEnabled == true || isInGroup)) {
                    androidx.compose.material3.TextButton(
                        onClick = onTempRemove,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Remove app now (TEMP)",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
