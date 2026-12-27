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
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.unit.sp
import com.lockout.app.domain.PermissionChecklistState
import com.lockout.app.service.LockOutDeviceAdminReceiver
import com.lockout.app.ui.theme.SuccessGreen
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private data class OnboardingStepSpec(
    val icon: ImageVector,
    val title: String,
    val reason: String,
    val howToSteps: List<String>,
    val isRequired: Boolean,
    val skipImpact: String?,
    val supportsRestrictedHelp: Boolean,
    val extraNote: String? = null
)

@Composable
fun OnboardingScreen(
    permissions: PermissionChecklistState,
    selectedSettingsDay: DayOfWeek,
    onSelectSettingsDay: (DayOfWeek) -> Unit,
    onRefreshPermissions: () -> Unit, // Kept for signature compatibility; auto-checked on resume
    onFinishOnboarding: () -> Unit
) {
    val context = LocalContext.current
    var currentStep by remember { mutableIntStateOf(0) }
    val totalSteps = 7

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
            // Top bar: Back + Step indicator + Progress bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (currentStep > 0) {
                    IconButton(
                        onClick = { currentStep-- },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }

                Text(
                    text = "Step ${currentStep + 1} of $totalSteps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.size(48.dp))
            }

            Spacer(Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { (currentStep + 1) / totalSteps.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(Modifier.height(16.dp))

            // Step content with fade + slide transition
            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = currentStep,
                    transitionSpec = {
                        val forward = targetState >= initialState
                        (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { if (forward) it / 4 else -it / 4 })
                            .togetherWith(fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { if (forward) -it / 4 else it / 4 })
                    },
                    label = "onboardingStep"
                ) { step ->
                    if (step < 6) {
                        val spec = stepSpecFor(step)
                        val granted = isStepGranted(step, permissions)
                        PermissionStepContent(
                            spec = spec,
                            granted = granted,
                            onOpenAppInfo = { openAppInfo(context) }
                        )
                    } else {
                        SettingsDayStepContent(
                            selectedDay = selectedSettingsDay,
                            onSelectDay = onSelectSettingsDay
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Bottom action area: Skip link (if optional & not granted) + One main full-width button
            if (currentStep < 6) {
                val spec = stepSpecFor(currentStep)
                val granted = isStepGranted(currentStep, permissions)

                if (!spec.isRequired && !granted) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(
                            onClick = { currentStep++ },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Do this later",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }

                Button(
                    onClick = {
                        if (granted) {
                            currentStep++
                        } else {
                            launchPermissionAction(currentStep, context)
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (granted) SuccessGreen else MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                ) {
                    Text(
                        text = if (granted) "Continue" else "Grant",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                Button(
                    onClick = onFinishOnboarding,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                ) {
                    Text(
                        text = "Finish",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionStepContent(
    spec: OnboardingStepSpec,
    granted: Boolean,
    onOpenAppInfo: () -> Unit
) {
    var showRestrictedHelp by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }

            AnimatedVisibility(
                visible = granted,
                enter = scaleIn(tween(250)) + fadeIn(tween(250))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Granted",
                        tint = SuccessGreen,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Enabled",
                        style = MaterialTheme.typography.titleSmall,
                        color = SuccessGreen
                    )
                }
            }
        }

        Text(
            text = spec.title,
            style = MaterialTheme.typography.headlineMedium,
            fontSize = 28.sp
        )

        Text(
            text = spec.reason,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "How to turn it on",
                    style = MaterialTheme.typography.titleSmall
                )
                spec.howToSteps.forEachIndexed { idx, line ->
                    Text(
                        text = "${idx + 1}. $line",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (spec.extraNote != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Text(
                    text = spec.extraNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        if (!spec.isRequired && !granted && spec.skipImpact != null) {
            Text(
                text = "If you do this later: ${spec.skipImpact}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (spec.supportsRestrictedHelp && !granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            TextButton(
                onClick = { showRestrictedHelp = !showRestrictedHelp },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = if (showRestrictedHelp) "Hide help" else "Greyed out?",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (showRestrictedHelp) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "On Android 13+, open App Info → tap the 3-dot menu at the top right → Allow restricted settings, then come back.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onOpenAppInfo,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Open LockOut App Info",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDayStepContent(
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CalendarMonth,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
        }

        Text(
            text = "Settings day",
            style = MaterialTheme.typography.headlineMedium,
            fontSize = 28.sp
        )

        Text(
            text = "Pick one day each week when you're allowed to loosen or remove limits.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(8.dp))

        // Seven equal round chips in one row (M T W T F S S)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            days.forEach { (day, letter) ->
                val isSelected = day == selectedDay
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable { onSelectDay(day) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = letter,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            val fullDay = selectedDay.getDisplayName(TextStyle.FULL, Locale.getDefault())
            Text(
                text = "You can loosen limits every $fullDay",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            )
        }
    }
}

private fun stepSpecFor(step: Int): OnboardingStepSpec = when (step) {
    0 -> OnboardingStepSpec(
        icon = Icons.Default.QueryStats,
        title = "Usage Access",
        reason = "Counts on-screen app time without tracking background audio.",
        howToSteps = listOf(
            "Tap Grant below.",
            "Find LockOut in the list.",
            "Turn on Allow usage tracking."
        ),
        isRequired = true,
        skipImpact = null,
        supportsRestrictedHelp = false
    )
    1 -> OnboardingStepSpec(
        icon = Icons.Default.Layers,
        title = "Display Over Apps",
        reason = "Shows the 30-second countdown and lock screen when time runs out.",
        howToSteps = listOf(
            "Tap Grant below.",
            "Find LockOut and turn on Appear on top."
        ),
        isRequired = false,
        skipImpact = "The 30-second countdown banner won't appear over running apps.",
        supportsRestrictedHelp = false
    )
    2 -> OnboardingStepSpec(
        icon = Icons.Default.BatteryChargingFull,
        title = "Unrestricted Battery",
        reason = "Stops Samsung One UI from putting LockOut to sleep.",
        howToSteps = listOf(
            "Tap Grant below.",
            "Choose Allow or set Battery to Unrestricted."
        ),
        isRequired = false,
        skipImpact = "Samsung may pause limit checks in the background.",
        supportsRestrictedHelp = false
    )
    3 -> OnboardingStepSpec(
        icon = Icons.Default.AccessibilityNew,
        title = "Accessibility Guard",
        reason = "Detects app opens instantly, blocks websites, and stops bypasses.",
        howToSteps = listOf(
            "Tap Grant below.",
            "Open Installed apps → LockOut App Guard.",
            "Turn it on and tap Allow."
        ),
        isRequired = false,
        skipImpact = "Chrome/Brave site blocking, split-screen blocking, and tamper protection won't work.",
        supportsRestrictedHelp = true
    )
    4 -> OnboardingStepSpec(
        icon = Icons.Default.NotificationsOff,
        title = "Notification Access",
        reason = "Hides notifications from locked apps until they unlock.",
        howToSteps = listOf(
            "Tap Grant below.",
            "Find LockOut Notification Hider and turn it on."
        ),
        isRequired = false,
        skipImpact = "Locked apps will still show notifications.",
        supportsRestrictedHelp = true
    )
    else -> OnboardingStepSpec(
        icon = Icons.Default.AdminPanelSettings,
        title = "Uninstall Protection",
        reason = "Blocks uninstalling LockOut while your limits are active.",
        howToSteps = listOf(
            "Tap Grant below.",
            "Tap Activate on the Device Admin prompt."
        ),
        isRequired = false,
        skipImpact = "LockOut can be uninstalled anytime to bypass limits.",
        supportsRestrictedHelp = false,
        extraNote = "Note: This makes uninstalling harder. While testing, turn it off anytime in Settings → Security → Device admin apps."
    )
}

private fun isStepGranted(step: Int, permissions: PermissionChecklistState): Boolean = when (step) {
    0 -> permissions.usageAccessGranted
    1 -> permissions.overlayGranted
    2 -> permissions.batteryUnrestricted
    3 -> permissions.accessibilityEnabled
    4 -> permissions.notificationListenerEnabled
    5 -> permissions.deviceAdminEnabled
    else -> true
}

private fun launchPermissionAction(step: Int, context: Context) {
    when (step) {
        0 -> context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        1 -> {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            context.startActivity(intent)
        }
        2 -> openBatterySettings(context)
        3 -> context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        4 -> context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        5 -> {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(
                    DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                    ComponentName(context, LockOutDeviceAdminReceiver::class.java)
                )
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Prevents uninstalling LockOut to bypass your daily limits."
                )
            }
            context.startActivity(intent)
        }
    }
}

private fun openBatterySettings(context: Context) {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }.onFailure { openAppInfo(context) }
    } else {
        openAppInfo(context)
    }
}

private fun openAppInfo(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    context.startActivity(intent)
}
