package com.lockout.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lockout.app.data.prefs.CardBorderStyle
import com.lockout.app.ui.theme.LocalLockOutAppearance

data class RingSegment(
    val value: Float,
    val color: Color
)

/**
 * Shared themed card surface respecting the active Theme Studio corner roundness and border style.
 */
@Composable
fun Modifier.v2Card(cornerRadius: Dp = 22.dp): Modifier {
    val appearance = LocalLockOutAppearance.current
    val scaledCorner = (cornerRadius.value * (appearance.cornerStyle.dpValue / 22f)).coerceIn(8f, 32f).dp
    val shape = RoundedCornerShape(scaledCorner)
    val base = this
        .clip(shape)
        .background(MaterialTheme.colorScheme.surface)
    return when (appearance.borderStyle) {
        CardBorderStyle.FLAT -> base
        CardBorderStyle.GLOW -> base.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), shape)
        CardBorderStyle.HAIRLINE -> base.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    }
}

/**
 * Shared v2.0 segmented pill toggle (e.g. "Apps | Groups" and "Day | Week").
 */
@Composable
fun V2SegmentedPill(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(height - 6.dp)
                    .clip(shape)
                    .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun QuietRingChart(
    segments: List<RingSegment>,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 16.dp,
    centerContent: @Composable () -> Unit
) {
    val emptyTrackColor = MaterialTheme.colorScheme.surfaceVariant
    var played by remember { mutableStateOf(false) }
    LaunchedEffect(segments) { played = true }
    val sweepProgress by animateFloatAsState(
        targetValue = if (played) 1f else 0f,
        animationSpec = tween(durationMillis = 550),
        label = "ringSweep"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val total = segments.sumOf { it.value.toDouble() }.toFloat()
            val strokePx = strokeWidth.toPx()
            val diameter = size.minDimension - strokePx
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            if (total <= 0f) {
                drawArc(
                    color = emptyTrackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx)
                )
                return@Canvas
            }

            val nonZeroCount = segments.count { it.value > 0f }
            val gapDegrees = if (nonZeroCount > 1) 12f else 0f
            var startAngle = -90f + gapDegrees / 2f
            for (seg in segments) {
                if (seg.value <= 0f) continue
                val rawSweep = (seg.value / total) * 360f * sweepProgress
                val sweep = (rawSweep - gapDegrees).coerceAtLeast(3f)
                drawArc(
                    color = seg.color,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                startAngle += rawSweep
            }
        }
        centerContent()
    }
}

private object AppIconCache {
    private val cache = android.util.LruCache<String, ImageBitmap>(80)

    fun get(packageName: String): ImageBitmap? = cache.get(packageName)
    fun put(packageName: String, bitmap: ImageBitmap) {
        cache.put(packageName, bitmap)
    }
}

@Composable
fun AppIconImage(
    packageName: String,
    contentDescription: String?,
    size: Dp = 38.dp,
    cornerRadius: Dp = 11.dp
) {
    val context = LocalContext.current
    val bitmap: ImageBitmap? = remember(packageName) {
        AppIconCache.get(packageName) ?: runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawableToBitmap(drawable).asImageBitmap().also { AppIconCache.put(packageName, it) }
        }.getOrNull()
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
        )
    }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap
    }
    val width = drawable.intrinsicWidth.coerceAtLeast(64)
    val height = drawable.intrinsicHeight.coerceAtLeast(64)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
}

/**
 * Theme-consistent switch that keeps both ON and OFF states unmistakable even when disabled
 * (Material 3 dark defaults make disabled-checked switches nearly pitch black).
 */
@Composable
fun LockOutSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            disabledCheckedThumbColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            disabledCheckedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
            disabledUncheckedThumbColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
            disabledUncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            disabledUncheckedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )
    )
}

fun formatDayCount(days: Int): String = if (days == 1) "1 day" else "$days days"

fun formatQuietDuration(millis: Long): String {
    val totalMinutes = millis / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        else -> "${minutes}m"
    }
}
