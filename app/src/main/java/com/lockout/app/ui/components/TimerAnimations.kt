package com.lockout.app.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.ui.theme.ElectricAmber
import com.lockout.app.ui.theme.ElectricLime
import com.lockout.app.ui.theme.ElectricLockViolet
import com.lockout.app.ui.theme.ElectricLocked

fun areAnimationsRemoved(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}

@Composable
fun DrainingTimerRing(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 14.dp,
    centerContent: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val noAnim = remember(context) { areAnimationsRemoved(context) }
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (noAnim) tween(0) else tween(350, easing = FastOutSlowInEasing),
        label = "drainingRing"
    )

    val ringColor = when {
        animatedProgress > 0.5f -> lerp(ElectricAmber, ElectricLime, (animatedProgress - 0.5f) * 2f)
        else -> lerp(ElectricLocked, ElectricAmber, animatedProgress * 2f)
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = strokeWidth.toPx()
            val diameter = size.minDimension - strokePx
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx)
            )
            if (animatedProgress > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        centerContent()
    }
}

@Composable
fun RollingTimeText(
    text: String,
    style: TextStyle = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Bold),
    color: Color = MaterialTheme.colorScheme.onBackground
) {
    val context = LocalContext.current
    val noAnim = remember(context) { areAnimationsRemoved(context) }

    if (noAnim || text.length > 12) {
        Text(text = text, style = style, color = color)
    } else {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            text.forEachIndexed { idx, ch ->
                androidx.compose.runtime.key(idx) {
                    AnimatedContent(
                        targetState = ch,
                        transitionSpec = {
                            (slideInVertically(tween(150)) { it / 2 } + fadeIn(tween(150)))
                                .togetherWith(slideOutVertically(tween(150)) { -it / 2 } + fadeOut(tween(150)))
                        },
                        label = "digit_$idx"
                    ) { digit ->
                        Text(text = digit.toString(), style = style, color = color)
                    }
                }
            }
        }
    }
}

/**
 * Electric Lock Screen animation: gently pulsing circle behind a lime (#C8FF4D) padlock
 * whose shackle snaps shut, respecting "Remove animations".
 */
@Composable
fun ClosingLockAnimation(
    modifier: Modifier = Modifier.size(140.dp),
    lockColor: Color = ElectricLime,
    cutoutColor: Color = ElectricLockViolet,
    onAnimationFinished: () -> Unit = {}
) {
    val context = LocalContext.current
    val noAnim = remember(context) { areAnimationsRemoved(context) }
    var startSnap by remember { mutableStateOf(noAnim) }

    LaunchedEffect(Unit) { startSnap = true }

    val shackleDrop by animateFloatAsState(
        targetValue = if (startSnap) 1f else 0f,
        animationSpec = if (noAnim) tween(0) else tween(380, delayMillis = 150, easing = FastOutSlowInEasing),
        finishedListener = { onAnimationFinished() },
        label = "shackleDrop"
    )

    val pulseTransition = rememberInfiniteTransition(label = "lockPulse")
    val pulseScale by if (noAnim) {
        remember { mutableStateOf(1f) }
    } else {
        pulseTransition.animateFloat(
            initialValue = 0.92f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseCircle"
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Gently pulsing background circle
        drawCircle(
            color = lockColor.copy(alpha = 0.16f),
            radius = (w * 0.45f) * pulseScale,
            center = Offset(w / 2f, h / 2f)
        )

        // Padlock shackle snapping down into body
        val shackleLift = (1f - shackleDrop) * (h * 0.10f)
        val shackleLeft = w * 0.36f
        val shackleW = w * 0.28f
        val shackleTop = h * 0.26f - shackleLift
        drawArc(
            color = lockColor,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(shackleLeft, shackleTop),
            size = Size(shackleW, shackleW),
            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
        )

        // Padlock body
        val bodyW = w * 0.44f
        val bodyH = h * 0.34f
        val bodyLeft = (w - bodyW) / 2f
        val bodyTop = h * 0.43f
        drawRoundRect(
            color = lockColor,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
        )

        // Keyhole cutout
        val cx = w / 2f
        val cy = bodyTop + bodyH * 0.42f
        drawCircle(
            color = cutoutColor,
            radius = 4.dp.toPx(),
            center = Offset(cx, cy)
        )
        drawRoundRect(
            color = cutoutColor,
            topLeft = Offset(cx - 2.dp.toPx(), cy),
            size = Size(4.dp.toPx(), 9.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
    }
}
