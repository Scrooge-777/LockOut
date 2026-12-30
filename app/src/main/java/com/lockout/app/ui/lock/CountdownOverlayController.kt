package com.lockout.app.ui.lock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.lockout.app.data.prefs.AppPrefs
import com.lockout.app.ui.components.areAnimationsRemoved
import com.lockout.app.ui.theme.themeSpecFor

/**
 * Displays a 30-second countdown pill with an animated draining ring that
 * shifts lime -> amber -> red, pulses once per second, and vibrates lightly
 * during the final 5 seconds.
 */
class CountdownOverlayController(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefs = AppPrefs(context)
    private var containerView: LinearLayout? = null
    private var ringView: OverlayRingView? = null
    private var labelView: TextView? = null
    private var lastSecond = -1

    fun showOrUpdate(appLabel: String, secondsLeft: Int) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            if (containerView == null) {
                val created = buildOverlay()
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = 96
                }
                runCatching {
                    windowManager.addView(created, params)
                    containerView = created
                }
            }

            val spec = themeSpecFor(prefs.themePreset)
            containerView?.background = GradientDrawable().apply {
                val cardCol = spec.darkCard.toArgb()
                val argb = (0xEE shl 24) or (cardCol and 0x00FFFFFF)
                setColor(argb)
                cornerRadius = 48 * context.resources.displayMetrics.density
                setStroke((1 * context.resources.displayMetrics.density).toInt(), spec.darkBorder.toArgb())
            }
            ringView?.updateTheme(spec.darkPrimaryArgb.toInt(), spec.darkTrack.toArgb())
            labelView?.setTextColor(spec.darkText.toArgb())
            val progress = (secondsLeft / 30f).coerceIn(0f, 1f)
            ringView?.updateProgress(progress)
            labelView?.text = "$appLabel locks in ${secondsLeft}s"

            if (secondsLeft != lastSecond) {
                lastSecond = secondsLeft
                val view = containerView
                if (view != null && !areAnimationsRemoved(context)) {
                    view.animate().cancel()
                    view.scaleX = 1.06f
                    view.scaleY = 1.06f
                    view.animate().scaleX(1f).scaleY(1f).setDuration(220L).start()
                }
                if (secondsLeft in 1..5) {
                    vibrateLightly()
                }
            }
        }
    }

    fun dismiss() {
        lastSecond = -1
        mainHandler.post {
            val v = containerView ?: return@post
            runCatching { windowManager.removeView(v) }
            containerView = null
            ringView = null
            labelView = null
        }
    }

    private fun buildOverlay(): LinearLayout {
        val density = context.resources.displayMetrics.density
        val ring = OverlayRingView(context).also { ringView = it }
        val text = TextView(context).apply {
            setTextColor(Color.parseColor("#F4F5FF"))
            textSize = 14f
            setPadding((10 * density).toInt(), 0, 0, 0)
        }.also { labelView = it }

        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = (16 * density).toInt()
            val padV = (10 * density).toInt()
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE15172A"))
                cornerRadius = 48 * density
                setStroke((1 * density).toInt(), Color.parseColor("#2A2D47"))
            }
            val ringPx = (24 * density).toInt()
            addView(ring, LinearLayout.LayoutParams(ringPx, ringPx))
            addView(text)
        }
    }

    private fun vibrateLightly() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                mgr.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(45L, 80))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(45L)
            }
        }
    }

    private class OverlayRingView(context: Context) : View(context) {
        private var progress = 1f
        private val rect = RectF()
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#2A2D47")
        }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#C8FF4D")
        }

        private var primaryColor = Color.parseColor("#C8FF4D")

        fun updateTheme(primaryArgb: Int, trackArgb: Int) {
            primaryColor = primaryArgb
            trackPaint.color = trackArgb
        }

        fun updateProgress(value: Float) {
            progress = value.coerceIn(0f, 1f)
            arcPaint.color = when {
                progress > 0.5f -> primaryColor
                progress > 0.2f -> Color.parseColor("#FFC65C")
                else -> Color.parseColor("#FF6B7A")
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val stroke = width * 0.16f
            trackPaint.strokeWidth = stroke
            arcPaint.strokeWidth = stroke
            val half = stroke / 2f
            rect.set(half, half, width - half, height - half)
            canvas.drawArc(rect, 0f, 360f, false, trackPaint)
            canvas.drawArc(rect, -90f, 360f * progress, false, arcPaint)
        }
    }
}
