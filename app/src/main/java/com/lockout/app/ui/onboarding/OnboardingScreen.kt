package com.lockout.app.ui.onboarding

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import com.lockout.app.ui.components.LockOutIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockout.app.domain.OemCompatibilityHelper
import com.lockout.app.domain.PermissionChecklistState
import com.lockout.app.service.LockOutDeviceAdminReceiver
import com.lockout.app.ui.theme.QuietMint
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private data class StepSpec(
    val icon: ImageVector,
    val title: String,
    val reason: String,
    val isRequired: Boolean,
    val skipImpact: String?,
    val restrictedHelp: Boolean,
    val extraHint: String? = null
)

@Composable
fun OnboardingScreen(
    permissions: PermissionChecklistState,
    selectedSettingsDay: DayOfWeek,
    onSelectSettingsDay: (DayOfWeek) -> Unit,
    onFinishOnboarding: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    val total = 7
    val notifPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) {
        onFinishOnboarding()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step > 0) {
                    IconButton(onClick = { step-- }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
                Text(
                    text = "Step ${step + 1} of $total",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.size(48.dp))
            }

            Spacer(Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { (step + 1) / total.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface
            )

            Spacer(Modifier.height(24.dp))

            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        val forward = targetState >= initialState
                        (fadeIn(tween(200)) + slideInHorizontally(tween(200)) { if (forward) it / 4 else -it / 4 })
                            .togetherWith(fadeOut(tween(150)) + slideOutHorizontally(tween(150)) { if (forward) -it / 4 else it / 4 })
                    },
                    label = "onboarding"
                ) { current ->
                if (current < 6) {
                        val spec = specFor(current)
                        val granted = isGranted(current, permissions)
                        PermissionPage(
                            spec = spec,
                            granted = granted,
                            isBatteryStep = current == 2,
                            onOpenOemAutoStart = { OemCompatibilityHelper.openAutoStartOnly(context) },
                            onOpenAppInfo = { openAppInfo(context) }
                        )
                    } else {
                        SettingsDayPage(
                            selectedDay = selectedSettingsDay,
                            onSelectDay = onSelectSettingsDay
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (step < 6) {
                val spec = specFor(step)
                val granted = isGranted(step, permissions)

                if (!spec.isRequired && !granted) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(
                            onClick = { step++ },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Do this later",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (granted) step++ else launchAction(step, context)
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (granted) QuietMint else MaterialTheme.colorScheme.primary,
                        contentColor = if (granted) androidx.compose.ui.graphics.Color(0xFF07080F) else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(if (granted) "Continue" else "Grant")
                }
            } else {
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissions.postNotificationsGranted) {
                            notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onFinishOnboarding()
                        }
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text("Finish")
                }
            }
        }
    }
}

@Composable
private fun PermissionPage(
    spec: StepSpec,
    granted: Boolean,
    isBatteryStep: Boolean = false,
    onOpenOemAutoStart: () -> Unit = {},
    onOpenAppInfo: () -> Unit
) {
    val context = LocalContext.current
    val oem = remember { OemCompatibilityHelper.profileFor() }
    var showRestricted by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
            AnimatedVisibility(visible = granted, enter = scaleIn() + fadeIn()) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Granted",
                    tint = QuietMint,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Text(text = spec.title, style = MaterialTheme.typography.headlineMedium)
        Text(
            text = spec.reason,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (isBatteryStep) {
            spec.extraHint?.let { hint ->
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (oem.requiresAutoStart || OemCompatibilityHelper.hasResolvableAutoStart(context)) {
                TextButton(
                    onClick = onOpenOemAutoStart,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Open ${oem.displayName} Autostart / Pop-up settings")
                }
            }
        }

        if (!spec.isRequired && !granted && spec.skipImpact != null) {
            Text(
                text = "Without this: ${spec.skipImpact}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (spec.restrictedHelp && !granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            TextButton(
                onClick = { showRestricted = !showRestricted },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (showRestricted) "Hide help" else "Greyed out?")
            }
            if (showRestricted) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Open App Info → 3-dot menu → Allow restricted settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onOpenAppInfo, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Open App Info")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDayPage(
    selectedDay: DayOfWeek,
    onSelectDay: (DayOfWeek) -> Unit
) {
    val days = listOf(
        DayOfWeek.MONDAY to "M",
        DayOfWeek.TUESDAY to "T",
        DayOfWeek.WEDNESDAY to "W",
        DayOfWeek.THURSDAY to "T",
        DayOfWeek.FRIDAY to "F",
        DayOfWeek.SATURDAY to "S",
        DayOfWeek.SUNDAY to "S"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = LockOutIcons.CalendarMonth,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Text("Settings day", style = MaterialTheme.typography.headlineMedium)
        Text(
            text = "Choose one day each week when you can loosen limits.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            days.forEach { (day, letter) ->
                val selected = day == selectedDay
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface
                        )
                        .clickable { onSelectDay(day) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = letter,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        val fullDay = selectedDay.getDisplayName(TextStyle.FULL, Locale.getDefault())
        Text(
            text = "You can loosen limits every $fullDay",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun specFor(step: Int): StepSpec {
    val oem = OemCompatibilityHelper.profileFor()
    return when (step) {
        0 -> StepSpec(LockOutIcons.QueryStats, "Usage Access", "Counts on-screen time without background audio.", true, null, false)
        1 -> StepSpec(LockOutIcons.Layers, "Display Over Apps", "Shows the 30-second countdown and lock screen.", false, "No countdown banner over apps.", false)
        2 -> StepSpec(
            icon = LockOutIcons.BatteryChargingFull,
            title = oem.batteryTitle,
            reason = oem.batteryReason,
            isRequired = false,
            skipImpact = "${oem.displayName} may pause background checks.",
            restrictedHelp = false,
            extraHint = oem.autoStartTip
        )
        3 -> StepSpec(LockOutIcons.AccessibilityNew, "Accessibility Guard", "Detects apps instantly, blocks sites and split-screen.", false, "Website and split-screen blocking won't work.", true)
        4 -> StepSpec(LockOutIcons.NotificationsOff, "Notification Access", "Hides notifications from locked apps.", false, "Locked apps can still show notifications.", true)
        else -> StepSpec(LockOutIcons.AdminPanelSettings, "Uninstall Protection", "Makes uninstalling harder while limits are active.", false, "LockOut can be uninstalled anytime.", false)
    }
}

private fun isGranted(step: Int, p: PermissionChecklistState): Boolean = when (step) {
    0 -> p.usageAccessGranted
    1 -> p.overlayGranted
    2 -> p.batteryUnrestricted
    3 -> p.accessibilityEnabled
    4 -> p.notificationListenerEnabled
    5 -> p.deviceAdminEnabled
    else -> true
}

private fun launchAction(step: Int, context: Context) {
    when (step) {
        0 -> context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        1 -> context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
        2 -> {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                }.onFailure { OemCompatibilityHelper.openOemBackgroundSettings(context) }
            } else {
                OemCompatibilityHelper.openOemBackgroundSettings(context)
            }
        }
        3 -> context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        4 -> context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        5 -> {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(context, LockOutDeviceAdminReceiver::class.java))
                putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Prevents uninstalling LockOut while limits are active.")
            }
            context.startActivity(intent)
        }
    }
}

private fun openAppInfo(context: Context) {
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
}
