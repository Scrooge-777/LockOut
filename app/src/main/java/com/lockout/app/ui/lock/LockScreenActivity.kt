package com.lockout.app.ui.lock

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.LockOutApp
import com.lockout.app.domain.LiveTimerMath
import com.lockout.app.service.LockOutAccessibilityService
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.RollingTimeText
import com.lockout.app.ui.components.formatQuietDuration
import com.lockout.app.ui.theme.ElectricBg
import com.lockout.app.ui.theme.ElectricLime
import com.lockout.app.ui.theme.ElectricLockMid
import com.lockout.app.ui.theme.ElectricLockTop
import com.lockout.app.ui.theme.ElectricLockViolet
import com.lockout.app.ui.theme.ElectricText
import com.lockout.app.ui.theme.LockOutTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

class LockScreenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Prevent screenshots & hide content preview in Recents
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        enableEdgeToEdge()

        // Keep the lock screen locked on Back press instead of closing/exposing the locked app
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Intentionally keep locked screen visible; user can tap "Close app" to go Home
            }
        })

        val app = application as LockOutApp
        val lockedPkg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        if (lockedPkg.isNotBlank()) {
            LockOutAccessibilityService.onLockScreenShown(lockedPkg)
        }
        val appLabel = intent.getStringExtra(EXTRA_APP_LABEL).orEmpty().ifBlank { lockedPkg }
        val detail = intent.getStringExtra(EXTRA_DETAIL).orEmpty()
        val unlockInfo = intent.getStringExtra(EXTRA_UNLOCK_INFO).orEmpty()
        val todayUsageMs = intent.getLongExtra(EXTRA_USAGE_MS, 0L)
        val canUsePass = intent.getBooleanExtra(EXTRA_CAN_USE_PASS, false)
        val unlockTargetElapsedMs = intent.getLongExtra(EXTRA_UNLOCK_TARGET_ELAPSED_MS, 0L)
        val unlockWindowMs = intent.getLongExtra(EXTRA_UNLOCK_WINDOW_MS, 0L)

        fun computeSnapshot(): Pair<String, Float> {
            val elapsedNow = android.os.SystemClock.elapsedRealtime()
            if (unlockTargetElapsedMs > 0L) {
                val remMs = (unlockTargetElapsedMs - elapsedNow).coerceAtLeast(0L)
                val win = unlockWindowMs.coerceAtLeast(60_000L).toFloat()
                return LiveTimerMath.formatHms(remMs) to (remMs.toFloat() / win).coerceIn(0.05f, 1f)
            }
            val zone = app.clockGuard.pinnedZoneId()
            val nowMs = app.clockGuard.currentEpochMillis(elapsedNowMs = elapsedNow, zoneId = zone)
            val targetMs = LiveTimerMath.resolveUnlockTargetMillis(unlockInfo, nowMs, zone)
            val text = if (targetMs != null) {
                LiveTimerMath.formatHms((targetMs - nowMs).coerceAtLeast(0L))
            } else {
                unlockInfo
            }
            val prog = LiveTimerMath.unlockCountdownProgress(unlockInfo, nowMs, zone) ?: 0.72f
            return text to prog
        }

        val initialSnapshot = computeSnapshot()

        setContent {
            LockOutTheme(
                themeMode = app.prefs.themeMode,
                dynamicColor = app.prefs.useMaterialYou,
                accentColorArgb = app.prefs.accentColorArgb,
                themePreset = app.prefs.themePreset,
                cardBorderStyle = app.prefs.cardBorderStyle,
                cardCornerStyle = app.prefs.cardCornerStyle,
                use24HourClock = app.prefs.use24HourClock
            ) {
                val scope = rememberCoroutineScope()
                val appearance = com.lockout.app.ui.theme.LocalLockOutAppearance.current
                val use24h = com.lockout.app.ui.theme.LocalUse24HourClock.current
                val accent = Color(com.lockout.app.ui.theme.themeSpecFor(app.prefs.themePreset).darkPrimaryArgb)
                val accentOnText = com.lockout.app.ui.theme.contrastOn(accent)
                var passUsed by remember { mutableStateOf(false) }
                var liveCountdownText by remember { mutableStateOf(initialSnapshot.first) }
                var targetProgress by remember { mutableStateOf(initialSnapshot.second) }
                val ringProgress by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = targetProgress,
                    animationSpec = androidx.compose.animation.core.tween(450),
                    label = "lockRingSmooth"
                )

                LaunchedEffect(unlockInfo, unlockTargetElapsedMs) {
                    while (true) {
                        val snap = computeSnapshot()
                        liveCountdownText = snap.first
                        targetProgress = snap.second
                        delay(1000L)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(appearance.lockTop, appearance.lockMid, appearance.lockBottom)
                            )
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 28.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // White-framed rounded app icon matching v2.0 lock screen
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White)
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AppIconImage(
                                packageName = lockedPkg,
                                contentDescription = appLabel,
                                size = 52.dp,
                                cornerRadius = 12.dp
                            )
                        }

                        Spacer(Modifier.height(40.dp))

                        // Glowing electric lime ring wrapping clean outlined padlock
                        Box(
                            modifier = Modifier.size(196.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val r = size.minDimension * 0.43f

                                // Soft outer radial glow
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.24f),
                                            Color.Transparent
                                        ),
                                        center = Offset(cx, cy),
                                        radius = size.minDimension * 0.54f
                                    ),
                                    center = Offset(cx, cy),
                                    radius = size.minDimension * 0.54f
                                )

                                // Dim track
                                drawCircle(
                                    color = accent.copy(alpha = 0.16f),
                                    radius = r,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 12.dp.toPx())
                                )

                                // Active accent ring
                                drawArc(
                                    color = accent,
                                    startAngle = -90f,
                                    sweepAngle = (360f * ringProgress.coerceIn(0.08f, 1f)),
                                    useCenter = false,
                                    topLeft = Offset(cx - r, cy - r),
                                    size = Size(r * 2f, r * 2f),
                                    style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                                )

                                // Outlined padlock shackle
                                val shW = size.width * 0.15f
                                drawArc(
                                    color = accent,
                                    startAngle = 180f,
                                    sweepAngle = 180f,
                                    useCenter = false,
                                    topLeft = Offset(cx - shW / 2f, cy - size.height * 0.17f),
                                    size = Size(shW, shW * 1.15f),
                                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                                )

                                // Outlined padlock body
                                val bw = size.width * 0.25f
                                val bh = size.height * 0.19f
                                val top = cy - bh * 0.22f
                                drawRoundRect(
                                    color = accent,
                                    topLeft = Offset(cx - bw / 2f, top),
                                    size = Size(bw, bh),
                                    cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
                                    style = Stroke(width = 3.5.dp.toPx())
                                )

                                // Keyhole dot
                                drawCircle(
                                    color = accent,
                                    radius = 4.5.dp.toPx(),
                                    center = Offset(cx, top + bh * 0.48f)
                                )
                            }
                        }

                        Spacer(Modifier.height(34.dp))

                        RollingTimeText(
                            text = liveCountdownText,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 46.sp,
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = ElectricText
                        )

                        Spacer(Modifier.height(6.dp))

                        val formattedUnlock = LiveTimerMath.formatUnlockDisplay(unlockInfo, use24h)
                        val unlockSubLabel = when {
                            unlockInfo.contains("midnight", ignoreCase = true) -> formattedUnlock
                            detail.isNotBlank() -> "$detail · $formattedUnlock"
                            else -> formattedUnlock
                        }
                        Text(
                            text = unlockSubLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f),
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold)) {
                                    append(appLabel)
                                }
                                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.72f))) {
                                    append(" · ${formatQuietDuration(todayUsageMs)} today")
                                }
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )

                        val tasks = androidx.compose.runtime.produceState(initialValue = emptyList<com.lockout.app.data.db.ReplacementTaskEntity>()) {
                            value = app.database.replacementTaskDao().getAll()
                        }.value
                        if (tasks.isNotEmpty()) {
                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = "Do this instead",
                                style = MaterialTheme.typography.labelLarge,
                                color = accent
                            )
                            Spacer(Modifier.height(6.dp))
                            tasks.take(3).forEach { task ->
                                Text(
                                    text = "• ${task.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.80f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(Modifier.height(28.dp))

                        Button(
                            onClick = { goHome() },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = accentOnText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                        ) {
                            Text("Close app", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }

                        if (canUsePass && !passUsed) {
                            Spacer(Modifier.height(12.dp))
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        if (app.engine.grant15MinutePass(lockedPkg)) {
                                            passUsed = true
                                            finish()
                                        }
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = "Use 15-min pass",
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        LockOutAccessibilityService.dismissInstantOverlay()
        val lockedPkg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        if (lockedPkg.isNotBlank()) {
            LockOutAccessibilityService.onLockScreenShown(lockedPkg)
        }
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    companion object {
        private const val EXTRA_PACKAGE_NAME = "pkg"
        private const val EXTRA_APP_LABEL = "label"
        private const val EXTRA_DETAIL = "detail"
        private const val EXTRA_UNLOCK_INFO = "unlock_info"
        private const val EXTRA_USAGE_MS = "usage_ms"
        private const val EXTRA_CAN_USE_PASS = "can_pass"
        private const val EXTRA_BLOCKED_URL = "blocked_url"
        private const val EXTRA_UNLOCK_TARGET_ELAPSED_MS = "unlock_target_elapsed"
        private const val EXTRA_UNLOCK_WINDOW_MS = "unlock_window"

        fun launch(
            context: Context,
            packageName: String,
            appLabel: String,
            detail: String,
            unlockInfo: String,
            todayUsageMillis: Long,
            canUsePass: Boolean,
            blockedUrl: String? = null,
            unlockTargetElapsedMs: Long = 0L,
            unlockWindowMs: Long = 0L
        ) {
            val intent = Intent(context, LockScreenActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                putExtra(EXTRA_PACKAGE_NAME, packageName)
                putExtra(EXTRA_APP_LABEL, appLabel)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_UNLOCK_INFO, unlockInfo)
                putExtra(EXTRA_USAGE_MS, todayUsageMillis)
                putExtra(EXTRA_CAN_USE_PASS, canUsePass)
                putExtra(EXTRA_UNLOCK_TARGET_ELAPSED_MS, unlockTargetElapsedMs)
                putExtra(EXTRA_UNLOCK_WINDOW_MS, unlockWindowMs)
                if (blockedUrl != null) putExtra(EXTRA_BLOCKED_URL, blockedUrl)
            }
            context.startActivity(intent)
        }
    }
}
