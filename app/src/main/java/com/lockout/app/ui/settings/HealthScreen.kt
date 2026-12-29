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
    val fmt = DateTimeFormatter.ofPattern("MMM d, HH:mm:ss").withZone(ZoneId.systemDefault())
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
                    Text("Live engine status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (lastHeartbeatEpochMs > 0L) {
                            "Last heartbeat: ${fmt.format(Instant.ofEpochMilli(lastHeartbeatEpochMs))} (${hbAgeSec}s ago)"
                        } else {
                            "Last heartbeat: not recorded yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hbHealthy) ElectricLime else ElectricAmber
                    )
                    Text(
                        text = if (lastLockFiredEpochMs > 0L) {
                            "Last lock fired: ${fmt.format(Instant.ofEpochMilli(lastLockFiredEpochMs))} · $lastLockFiredPkg"
                        } else {
                            "Last lock fired: none yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (isClockTampered) {
                            "Clock / timezone: altered in Settings — protected monotonic timer active"
                        } else {
                            "Clock / timezone: normal (protected)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isClockTampered) ElectricAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (isDeviceOwner) {
                            "Uninstall protection: Device Owner (strongest)"
                        } else {
                            "Uninstall protection: Standard Device Admin (weaker — can be disabled in Settings if Accessibility misses it)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDeviceOwner) ElectricLime else ElectricAmber
                    )
                }
            }

            item {
                HealthRow(
                    title = "Usage Access",
                    detail = if (permissions.usageAccessGranted) "Connected — counting UsageEvents" else "Off — limits cannot measure screen time",
                    ok = permissions.usageAccessGranted,
                    onFix = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure { onOpenOnboarding() }
                    }
                )
            }
            item {
                HealthRow(
                    title = "Accessibility (App Guard)",
                    detail = if (permissions.accessibilityEnabled) "Connected — instant lock, websites & tamper guard" else "Off — instant lock & tamper guard disabled",
                    ok = permissions.accessibilityEnabled,
                    onFix = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure { onOpenOnboarding() }
                    }
                )
            }
            item {
                HealthRow(
                    title = "Display over other apps",
                    detail = if (permissions.overlayGranted) "Allowed — 30s warning overlay works" else "Off — 30s pre-limit overlay hidden",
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
                    title = "Battery & background (${oem.displayName})",
                    detail = if (permissions.batteryUnrestricted) "Unrestricted — background monitor protected" else oem.batteryReason,
                    ok = permissions.batteryUnrestricted,
                    onFix = {
                        com.lockout.app.domain.OemCompatibilityHelper.openOemBackgroundSettings(context)
                    }
                )
            }
            if (oem.requiresAutoStart || oem.requiresBackgroundPopup || hasResolvableOemMenu) {
                item {
                    HealthRow(
                        title = "OEM Autostart & pop-up windows",
                        detail = oem.autoStartTip ?: oem.recentsLockTip,
                        ok = false,
                        actionLabel = "Configure",
                        onFix = { com.lockout.app.domain.OemCompatibilityHelper.openAutoStartOnly(context) }
                    )
                }
            }
            item {
                HealthRow(
                    title = "Post notifications (Android 13+)",
                    detail = if (permissions.postNotificationsGranted) "Allowed — 5m & 1m warnings active" else "Off — warning notifications hidden by OS",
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
                    detail = if (permissions.notificationListenerEnabled) "Allowed — hides notifications from locked apps" else "Off — locked notifications stay visible",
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
                    detail = if (permissions.deviceAdminEnabled) "Active — harder to uninstall" else "Off — anyone can uninstall normally",
                    ok = permissions.deviceAdminEnabled,
                    onFix = onOpenOnboarding
                )
            }
            item {
                HealthRow(
                    title = "Grayscale permission (optional)",
                    detail = if (hasWriteSecureSettings) "Granted via ADB" else "Not granted — only needed for Grayscale near limit",
                    ok = hasWriteSecureSettings,
                    onFix = null
                )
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
