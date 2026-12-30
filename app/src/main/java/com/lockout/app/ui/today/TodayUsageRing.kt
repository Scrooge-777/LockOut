package com.lockout.app.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.domain.AppUsageSnapshot
import com.lockout.app.domain.RingAppInput
import com.lockout.app.domain.TodayUsageRingMath
import com.lockout.app.ui.components.areAnimationsRemoved
import com.lockout.app.ui.components.formatQuietDuration
import com.lockout.app.ui.components.v2Card
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Upgraded TodayUsageRing card built strictly to spec:
 * - Top 4 apps (>= 3%) + Other (#565A7A)
 * - Round caps with exact cap-compensated 4° visible gaps (zero overlap)
 * - Minimum 6° segment, single app renders full 360° with no gap, zero usage renders empty grey ring
 * - Tap segment or 2-column legend item to inspect app time + name + %; tap again to return to total
 * - Selected segment animates thicker while others dim; 700ms sweep-in on open; respects reduce-motion
 */
@Composable
fun TodayUsageRingCard(
    apps: List<AppUsageSnapshot>,
    totalForegroundMillis: Long,
    yesterdaySameTimeMillis: Long?,
    onOpenBreakdown: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val noAnim = remember(context) { areAnimationsRemoved(context) }
    val appearance = com.lockout.app.ui.theme.LocalLockOutAppearance.current

    val rawSegments = remember(apps) {
        TodayUsageRingMath.buildSegments(
            apps.map { RingAppInput(key = it.packageName, label = it.appLabel, usageMillis = it.foregroundMillis) }
        )
    }
    val segments = remember(rawSegments, appearance.ringPalette) {
        rawSegments.mapIndexed { idx, seg ->
            if (!seg.isOther && idx < appearance.ringPalette.size) {
                val col = appearance.ringPalette[idx]
                seg.copy(colorArgb = ((col.value shr 32).toLong() and 0xFFFFFFFFL))
            } else seg
        }
    }

    var selectedKey by remember(segments) { mutableStateOf<String?>(null) }
    val selectedSegment = segments.firstOrNull { it.key == selectedKey }

    var playedOpenAnim by remember { mutableStateOf(noAnim) }
    LaunchedEffect(Unit) { playedOpenAnim = true }
    val sweepFraction by animateFloatAsState(
        targetValue = if (playedOpenAnim) 1f else 0f,
        animationSpec = if (noAnim) tween(0) else tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "todayRingSweep"
    )

    val emptyTrackColor = MaterialTheme.colorScheme.surfaceVariant
    val lessColor = MaterialTheme.colorScheme.primary
    val orangeColor = com.lockout.app.ui.theme.ElectricAmber

    Column(
        modifier = modifier
            .fillMaxWidth()
            .v2Card(24.dp)
            .then(if (onOpenBreakdown != null) Modifier.clickable(onClickLabel = "Open screen time breakdown", onClick = onOpenBreakdown) else Modifier)
            .padding(horizontal = 14.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Precompute animated thickness & alpha for every segment
        val strokeWidths = segments.map { seg ->
            val target = if (seg.key == selectedKey) 20.dp else 14.dp
            animateDpAsState(
                targetValue = target,
                animationSpec = if (noAnim) tween(0) else tween(220, easing = FastOutSlowInEasing),
                label = "segStroke_${seg.key}"
            ).value
        }
        val alphas = segments.map { seg ->
            val target = if (selectedKey == null || seg.key == selectedKey) 1f else 0.30f
            animateFloatAsState(
                targetValue = target,
                animationSpec = if (noAnim) tween(0) else tween(220, easing = FastOutSlowInEasing),
                label = "segAlpha_${seg.key}"
            ).value
        }

        val ringSize = 184.dp

        Box(
            modifier = Modifier
                .size(ringSize)
                .pointerInput(segments) {
                    detectTapGestures { offset ->
                        if (segments.isEmpty()) return@detectTapGestures
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = hypot(dx, dy)
                        if (dist < size.width * 0.27f) {
                            // Center tap clears selection first, or opens Breakdown when already on total
                            if (selectedKey != null) {
                                selectedKey = null
                            } else {
                                onOpenBreakdown?.invoke()
                            }
                            return@detectTapGestures
                        }
                        val baseStrokePx = 17.dp.toPx()
                        val diameter = minOf(size.width, size.height).toFloat() - 22.dp.toPx()
                        val arcs = TodayUsageRingMath.computeArcs(
                            segments = segments,
                            diameterPx = diameter,
                            strokeWidthPx = baseStrokePx
                        )
                        val hitIdx = TodayUsageRingMath.hitTestSegment(dx, dy, arcs)
                        if (hitIdx != null) {
                            val hitKey = segments[hitIdx].key
                            selectedKey = if (selectedKey == hitKey) null else hitKey
                        } else if (selectedKey == null) {
                            onOpenBreakdown?.invoke()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val maxStrokeReserve = 22.dp.toPx()
                val diameter = size.minDimension - maxStrokeReserve
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)

                if (segments.isEmpty() || totalForegroundMillis <= 0L) {
                    drawArc(
                        color = emptyTrackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 14.dp.toPx())
                    )
                    return@Canvas
                }

                // Compute gap geometry using selected (20dp) + neighbor (14dp) combined half-caps = 17dp
                // so even a thickened selected cap leaves >= 4° visible gap and never overlaps.
                val baseStrokePx = 17.dp.toPx()
                val arcs = TodayUsageRingMath.computeArcs(
                    segments = segments,
                    diameterPx = diameter,
                    strokeWidthPx = baseStrokePx
                )

                // Subtle dark track behind arcs
                drawArc(
                    color = emptyTrackColor.copy(alpha = 0.45f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 14.dp.toPx())
                )

                arcs.forEachIndexed { idx, arc ->
                    val segColor = Color(arc.segment.colorArgb).copy(alpha = alphas[idx])
                    val strokePx = strokeWidths[idx].toPx()
                    val animatedSweep = arc.sweepAngleDeg * sweepFraction
                    if (animatedSweep > 0.5f) {
                        drawArc(
                            color = segColor,
                            startAngle = arc.startAngleDeg,
                            sweepAngle = animatedSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(
                                width = strokePx,
                                cap = if (segments.size == 1) StrokeCap.Butt else StrokeCap.Round
                            )
                        )
                    }
                }
            }

            // Center label: default [total screen time, today] or [app time, name · XX%]
            AnimatedContent(
                targetState = selectedSegment,
                transitionSpec = {
                    if (noAnim) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "ringCenter"
            ) { seg ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    if (seg == null) {
                        Text(
                            text = formatQuietDuration(totalForegroundMillis),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "today",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = formatQuietDuration(seg.usageMillis),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(seg.colorArgb),
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "${seg.label} · ${seg.percentage}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // 2-column legend (colour dot, app name, time) — tap toggles segment
        if (segments.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                segments.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pair.forEach { seg ->
                            val isSelected = selectedKey == seg.key
                            val isDimmed = selectedKey != null && !isSelected
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) Color(seg.colorArgb).copy(alpha = 0.14f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        selectedKey = if (selectedKey == seg.key) null else seg.key
                                    }
                                    .padding(horizontal = 5.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(seg.colorArgb).copy(alpha = if (isDimmed) 0.35f else 1f))
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = seg.label,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDimmed) 0.45f else 1f),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = formatQuietDuration(seg.usageMillis),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDimmed) 0.45f else 1f),
                                    maxLines = 1
                                )
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Comparison chip: hidden when no yesterday data
        if (yesterdaySameTimeMillis != null && yesterdaySameTimeMillis > 0L) {
            val diffMs = totalForegroundMillis - yesterdaySameTimeMillis
            val isLess = diffMs <= 0L
            val chipText = when {
                abs(diffMs) < 60_000L -> "Same as this time yesterday"
                isLess -> "↓ ${formatQuietDuration(-diffMs)} vs this time yesterday"
                else -> "↑ ${formatQuietDuration(diffMs)} vs this time yesterday"
            }
            val chipColor = if (isLess) lessColor else orangeColor
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = chipText,
                    style = MaterialTheme.typography.labelMedium,
                    color = chipColor,
                    maxLines = 2,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
