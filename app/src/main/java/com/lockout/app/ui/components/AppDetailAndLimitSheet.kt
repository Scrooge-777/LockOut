package com.lockout.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.LimitHistoryEntity
import com.lockout.app.domain.AutoReduceConfig
import com.lockout.app.domain.AutoReduceFrequency
import com.lockout.app.domain.DailyBarPoint
import com.lockout.app.domain.EffectiveAppLimit
import com.lockout.app.domain.LiveTimerMath
import com.lockout.app.domain.SettingsDayPolicy
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailAndLimitSheet(
    packageName: String,
    appLabel: String,
    todayUsageMillis: Long,
    bars7Day: List<DailyBarPoint>,
    existing: AppRuleEntity?,
    effectiveLimit: EffectiveAppLimit? = null,
    todayEpochDay: Long = 0L,
    nowEpochMs: Long = System.currentTimeMillis(),
    clockZoneId: ZoneId = ZoneId.systemDefault(),
    isAppActiveNow: Boolean = false,
    limitHistory: List<LimitHistoryEntity> = emptyList(),
    isSettingsDay: Boolean = true,
    settingsDayName: String = "Sunday",
    showAutoReduceOption: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (AppRuleEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    var selectedDailyMin by remember(packageName, existing) { mutableStateOf(existing?.dailyLimitMinutes) }
    var showMoreOptions by remember(packageName, existing) { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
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

    val existingAutoReduce = remember(packageName, existing) {
        existing?.let {
            AutoReduceConfig(
                enabled = it.autoReduceEnabled,
                stepMinutes = it.autoReduceStepMinutes,
                frequency = AutoReduceFrequency.fromString(it.autoReduceFrequency),
                minMinutes = it.autoReduceMinMinutes,
                nextEpochDay = it.autoReduceNextEpochDay,
                notifiedEpochDay = it.autoReduceNotifiedEpochDay
            )
        }
    }

    val openLimitInt = openLimit.toIntOrNull()?.takeIf { it > 0 }
    val sessionMinInt = sessionMin.toIntOrNull()?.takeIf { it > 0 }
    val cooldownMinInt = cooldownMin.toIntOrNull()?.takeIf { it > 0 }

    val proposedRule = AppRuleEntity(
        packageName = packageName,
        appLabel = appLabel,
        dailyLimitMinutes = selectedDailyMin,
        dailyOpenLimit = openLimitInt,
        sessionLimitMinutes = sessionMinInt,
        sessionCooldownMinutes = cooldownMinInt,
        bedtimeEnabled = bedtime,
        blockedDomainsCsv = domains.trim(),
        isEnabled = selectedDailyMin != null ||
            openLimitInt != null ||
            sessionMinInt != null ||
            bedtime ||
            domains.isNotBlank(),
        autoReduceEnabled = autoReduceConfig.enabled,
        autoReduceStepMinutes = autoReduceConfig.stepMinutes,
        autoReduceFrequency = autoReduceConfig.frequency.name,
        autoReduceMinMinutes = autoReduceConfig.minMinutes,
        autoReduceNextEpochDay = autoReduceConfig.nextEpochDay,
        autoReduceNotifiedEpochDay = autoReduceConfig.notifiedEpochDay
    )

    val isDirty = remember(
        existing, selectedDailyMin, openLimitInt, sessionMinInt, cooldownMinInt, bedtime, domains, autoReduceConfig
    ) {
        if (existing == null) {
            selectedDailyMin != null ||
                openLimitInt != null ||
                sessionMinInt != null ||
                cooldownMinInt != null ||
                bedtime ||
                domains.isNotBlank() ||
                autoReduceConfig.enabled
        } else {
            selectedDailyMin != existing.dailyLimitMinutes ||
                openLimitInt != existing.dailyOpenLimit ||
                sessionMinInt != existing.sessionLimitMinutes ||
                cooldownMinInt != existing.sessionCooldownMinutes ||
                bedtime != existing.bedtimeEnabled ||
                domains.trim() != existing.blockedDomainsCsv.trim() ||
                autoReduceConfig.enabled != existing.autoReduceEnabled ||
                autoReduceConfig.stepMinutes != existing.autoReduceStepMinutes ||
                autoReduceConfig.frequency.name != existing.autoReduceFrequency ||
                autoReduceConfig.minMinutes != existing.autoReduceMinMinutes
        }
    }

    val isBlockedLoosening = !isSettingsDay && existing != null &&
        SettingsDayPolicy.isRuleLooser(existing, proposedRule)
    val maxAllowed = if (!isSettingsDay) existing?.dailyLimitMinutes else null
    val lockedHint = if (maxAllowed != null) "Loosening opens $settingsDayName" else null

    fun requestDismiss() {
        if (isDirty) showDiscardConfirm = true else onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = { requestDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // L06: Pinned header (icon, name, today's usage, lock state) above scrollable content
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconImage(packageName = packageName, contentDescription = appLabel, size = 44.dp, cornerRadius = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appLabel,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val lim = selectedDailyMin ?: effectiveLimit?.effectiveDailyLimitMinutes ?: existing?.dailyLimitMinutes
                    val grpSuffix = if (selectedDailyMin == null && effectiveLimit?.controllingGroupName != null) {
                        " (${effectiveLimit.controllingGroupName})"
                    } else ""
                    val infoText = buildString {
                        append("Today: ${formatQuietDuration(todayUsageMillis)}")
                        if (lim != null) {
                            val leftMs = effectiveLimit?.effectiveRemainingMillis?.takeIf { selectedDailyMin == existing?.dailyLimitMinutes }
                                ?: (lim * 60_000L - todayUsageMillis).coerceAtLeast(0L)
                            append(if (leftMs <= 0L) " · Locked$grpSuffix" else " · ${LiveTimerMath.formatHms(leftMs)} left$grpSuffix")
                        }
                    }
                    Text(
                        text = infoText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // L05: Scrollable middle body; Save button pinned cleanly below
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // One large countdown ring (L02: "paused · not in use" fits comfortably inside)
                val activeLimitMin = selectedDailyMin ?: effectiveLimit?.effectiveDailyLimitMinutes ?: existing?.dailyLimitMinutes
                val limitMs = (activeLimitMin ?: 0) * 60_000L
                val leftMs = when {
                    activeLimitMin == null || activeLimitMin <= 0 -> 0L
                    selectedDailyMin == existing?.dailyLimitMinutes && effectiveLimit?.effectiveRemainingMillis != null ->
                        effectiveLimit.effectiveRemainingMillis.coerceAtLeast(0L)
                    else -> (limitMs - todayUsageMillis).coerceAtLeast(0L)
                }
                val isLocked = activeLimitMin != null && activeLimitMin > 0 && leftMs <= 0L
                val ringProgress = when {
                    activeLimitMin == null || activeLimitMin <= 0 -> 0f
                    isLocked -> (LiveTimerMath.remainingUntilMidnightMillis(nowEpochMs, clockZoneId).toFloat() / (24f * 3_600_000f)).coerceIn(0f, 1f)
                    else -> (leftMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f)
                }
                val ringValue = when {
                    activeLimitMin == null || activeLimitMin <= 0 -> "No limit"
                    isLocked -> LiveTimerMath.formatHms(LiveTimerMath.remainingUntilMidnightMillis(nowEpochMs, clockZoneId))
                    else -> LiveTimerMath.formatHms(leftMs)
                }
                val use24h = com.lockout.app.ui.theme.LocalUse24HourClock.current
                val ringSubTop = when {
                    activeLimitMin == null || activeLimitMin <= 0 -> "Pick a limit below"
                    isLocked -> if (use24h) "until 00:00" else "until 12:00 AM"
                    isAppActiveNow -> "left · live"
                    else -> "paused"
                }
                val ringSubBottom = if (!isLocked && activeLimitMin != null && activeLimitMin > 0 && !isAppActiveNow) {
                    "not in use"
                } else null

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    DrainingTimerRing(
                        progress = ringProgress,
                        modifier = Modifier.size(172.dp),
                        strokeWidth = 13.dp
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        ) {
                            Text(
                                text = ringValue,
                                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                            Text(
                                text = ringSubTop,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                            if (ringSubBottom != null) {
                                Text(
                                    text = ringSubBottom,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (isLocked) {
                    val limitFormatted = formatQuietDuration((activeLimitMin ?: 0) * 60_000L)
                    Text(
                        text = "Over $limitFormatted limit · unlocks at midnight",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Compact time editor below ring (-5, tap to type, +5, long-press repeat)
                CompactLimitEditor(
                    minutes = selectedDailyMin,
                    maxAllowedMinutes = maxAllowed,
                    lockedHint = lockedHint,
                    onMinutesChange = { selectedDailyMin = it }
                )

                // Single-row presets: Strict 15m, Medium 30m, Light 1h
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        15 to "Strict 15m",
                        30 to "Medium 30m",
                        60 to "Light 1h"
                    ).forEach { (mins, label) ->
                        val allowed = maxAllowed == null || mins <= maxAllowed
                        val selected = selectedDailyMin == mins
                        val shape = RoundedCornerShape(50)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(shape)
                                .background(
                                    when {
                                        selected -> MaterialTheme.colorScheme.primary
                                        allowed -> MaterialTheme.colorScheme.surfaceVariant
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape
                                )
                                .clickable(enabled = allowed) { selectedDailyMin = mins },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                color = when {
                                    selected -> MaterialTheme.colorScheme.onPrimary
                                    allowed -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                }
                            )
                        }
                    }
                }

                // 7-day chart (L03: centered weekday letters under bars)
                if (bars7Day.isNotEmpty()) {
                    val barColor = MaterialTheme.colorScheme.primary
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    val maxVal = (bars7Day.maxOfOrNull { it.totalForegroundMillis } ?: 1L).coerceAtLeast(1L).toFloat()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Last 7 days", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            bars7Day.forEach { pt ->
                                val lbl = LocalDate.ofEpochDay(pt.epochDay)
                                    .dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                                Text(
                                    text = lbl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Show Auto reduce only when enabled in Settings (or if this app already has it active)
                if (showAutoReduceOption || existing?.autoReduceEnabled == true) {
                    AutoReduceSection(
                        currentLimitMinutes = selectedDailyMin,
                        config = autoReduceConfig,
                        existingConfig = existingAutoReduce,
                        isSettingsDay = isSettingsDay,
                        settingsDayName = settingsDayName,
                        todayEpochDay = todayEpochDay,
                        history = limitHistory,
                        collapsible = true,
                        onConfigChange = { autoReduceConfig = it }
                    )
                }

                // Collapsed "More options"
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
                            .heightIn(min = 44.dp)
                            .clickable { showMoreOptions = !showMoreOptions },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("More options", style = MaterialTheme.typography.titleMedium)
                        Icon(
                            imageVector = if (showMoreOptions) LockOutIcons.ExpandLess else LockOutIcons.ExpandMore,
                            contentDescription = if (showMoreOptions) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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
                                LockOutSwitch(
                                    checked = bedtime,
                                    enabled = isSettingsDay || existing?.bedtimeEnabled != true,
                                    onCheckedChange = { bedtime = it }
                                )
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
                }

                if (existing != null && existing.isEnabled) {
                    TextButton(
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
            }

            // Pinned Save footer with clean divider (never overlaps dial/content)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isBlockedLoosening) {
                    Text(
                        text = "Loosening active restrictions opens $settingsDayName.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSave(proposedRule)
                    },
                    enabled = isDirty && !isBlockedLoosening,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        when {
                            isBlockedLoosening -> "Loosening opens $settingsDayName"
                            else -> "Save"
                        }
                    )
                }
            }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("Discard changes?") },
            text = { Text("Unsaved changes for $appLabel will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardConfirm = false
                    onDismiss()
                }) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) { Text("Keep editing") }
            }
        )
    }
}
