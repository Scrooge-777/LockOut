package com.lockout.app.ui.lock

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import com.lockout.app.ui.components.areAnimationsRemoved

/**
 * Displays a 30-second countdown pill that pulses once per second and vibrates
 * lightly during the final 5 seconds.
 */
class CountdownOverlayController(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var bannerView: TextView? = null
    private var lastSecond = -1

    fun showOrUpdate(appLabel: String, secondsLeft: Int) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            val view = bannerView ?: createBanner().also { created ->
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
                    bannerView = created
                }
            }
            view.text = "$appLabel locks in ${secondsLeft}s"

            if (secondsLeft != lastSecond) {
                lastSecond = secondsLeft
                if (!areAnimationsRemoved(context)) {
                    view.animate().cancel()
                    view.scaleX = 1.07f
                    view.scaleY = 1.07f
                    view.animate().scaleX(1f).scaleY(1f).setDuration(240L).start()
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
            val v = bannerView ?: return@post
            runCatching { windowManager.removeView(v) }
            bannerView = null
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

    private fun createBanner(): TextView {
        return TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(44, 24, 44, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF6B6B"))
                cornerRadius = 56f
            }
        }
    }
}
