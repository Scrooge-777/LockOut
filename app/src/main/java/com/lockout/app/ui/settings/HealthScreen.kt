package com.lockout.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lockout.app.domain.PermissionChecklistState
import com.lockout.app.ui.components.v2Card
import com.lockout.app.ui.theme.ElectricAmber
import com.lockout.app.ui.theme.ElectricLime
import com.lockout.app.ui.theme.ElectricLocked
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthScreen(
    permissions: PermissionChecklistState,
    lastHeartbeatElapsedMs: Long = 0L,
    lastHeartbeatEpochMs: Long,
    lastLockFiredEpochMs: Long,
    lastLockFiredPkg: String,
    isClockTampered: Boolean = false,
    isDeviceOwner: Boolean,
    hasWriteSecureSettings: Boolean,
    onOpenOnboarding: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val oem = com.lockout.app.domain.OemCompatibilityHelper.profileFor()
    val hasResolvableOemMenu = com.lockout.app.domain.OemCompatibilityHelper.hasResolvableAutoStart(context)
    val nowElapsedMs = android.os.SystemClock.elapsedRealtime()
    val use24h = com.lockout.app.ui.theme.LocalUse24HourClock.current
    val zoneId = ZoneId.systemDefault()
    val hbAgeSec = if (lastHeartbeatElapsedMs > 0L && nowElapsedMs >= lastHeartbeatElapsedMs) {
        (nowElapsedMs - lastHeartbeatElapsedMs) / 1000L
    } else -1L
    val hbHealthy = hbAgeSec in 0L..15L

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Protection health", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) },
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
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Live status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (lastHeartbeatEpochMs > 0L) {
                            "Monitor: Active (${hbAgeSec}s ago)"
                        } else {
                            "Monitor: Waiting"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hbHealthy) MaterialTheme.colorScheme.primary else ElectricAmber
                    )
                    Text(
                        text = if (lastLockFiredEpochMs > 0L) {
                            "Last lock: $lastLockFiredPkg · ${com.lockout.app.domain.LiveTimerMath.formatDateAndClock(lastLockFiredEpochMs, zoneId, use24h, includeSeconds = true)}"
                        } else {
                            "Last lock: None yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isClockTampered) {
                        Text(
                            text = "Clock changed · protected timer active",
                            style = MaterialTheme.typography.bodySmall,
                            color = ElectricAmber
                        )
                    }
                    Text(
                        text = if (isDeviceOwner) {
                            "Protection: Device Owner"
                        } else {
                            "Protection: Standard Admin (can be bypassed in Safe Mode)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDeviceOwner) ElectricLime else ElectricAmber
                    )
                }
            }

            item {
                HealthRow(
                    title = "Usage Access",
                    detail = if (permissions.usageAccessGranted) "Connected" else "Off · needed to count screen time",
                    ok = permissions.usageAccessGranted,
                    onFix = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure { onOpenOnboarding() }
                    }
                )
            }
            item {
                HealthRow(
                    title = "Accessibility Guard",
                    detail = if (permissions.accessibilityEnabled) "Connected" else "Off · instant lock & web filter disabled",
                    ok = permissions.accessibilityEnabled,
                    onFix = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure { onOpenOnboarding() }
                    }
                )
            }
            item {
                HealthRow(
                    title = "Display over apps",
                    detail = if (permissions.overlayGranted) "Allowed" else "Off · hides 30s warning",
                    ok = permissions.overlayGranted,
                    onFix = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.onFailure { onOpenOnboarding() }
                    }
                )
            }
            item {
                HealthRow(
                    title = "Battery (${oem.displayName})",
                    detail = if (permissions.batteryUnrestricted) "Unrestricted" else oem.batteryReason,
                    ok = permissions.batteryUnrestricted,
                    onFix = {
                        com.lockout.app.domain.OemCompatibilityHelper.openOemBackgroundSettings(context)
                    }
                )
            }
            if (oem.requiresAutoStart || oem.requiresBackgroundPopup || (!permissions.batteryUnrestricted && hasResolvableOemMenu)) {
                item {
                    HealthRow(
                        title = "Autostart & pop-up windows",
                        detail = oem.autoStartTip ?: oem.recentsLockTip,
                        ok = false,
                        actionLabel = "Configure",
                        onFix = { com.lockout.app.domain.OemCompatibilityHelper.openAutoStartOnly(context) }
                    )
                }
            }
            item {
                HealthRow(
                    title = "Notifications (Android 13+)",
                    detail = if (permissions.postNotificationsGranted) "Allowed" else "Off · hides 5m & 1m warnings",
                    ok = permissions.postNotificationsGranted,
                    onFix = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }
            item {
                HealthRow(
                    title = "Notification access",
                    detail = if (permissions.notificationListenerEnabled) "Allowed" else "Off · locked alerts stay visible",
                    ok = permissions.notificationListenerEnabled,
                    onFix = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure { onOpenOnboarding() }
                    }
                )
            }
            item {
                HealthRow(
                    title = "Device Admin",
                    detail = if (permissions.deviceAdminEnabled) "Active" else "Off · app can be uninstalled",
                    ok = permissions.deviceAdminEnabled,
                    onFix = onOpenOnboarding
                )
            }
            if (hasWriteSecureSettings) {
                item {
                    HealthRow(
                        title = "Grayscale permission",
                        detail = "Granted",
                        ok = true,
                        onFix = null
                    )
                }
            }
            item {
                TextButton(
                    onClick = onOpenOnboarding,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Open setup walkthrough")
                }
            }
        }
    }
}

@Composable
private fun HealthRow(
    title: String,
    detail: String,
    ok: Boolean,
    actionLabel: String = "Fix",
    onFix: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .v2Card(18.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = if (ok) ElectricLime else if (onFix == null) MaterialTheme.colorScheme.onSurfaceVariant else ElectricLocked
            )
        }
        if (!ok && onFix != null) {
            TextButton(onClick = onFix, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(actionLabel)
            }
        }
    }
}
