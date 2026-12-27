package com.lockout.app.ui.lock

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/**
 * Displays a compact 30-second countdown banner over the running app when time expires mid-use.
 */
class CountdownOverlayController(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var bannerView: TextView? = null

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
        }
    }

    fun dismiss() {
        mainHandler.post {
            val v = bannerView ?: return@post
            runCatching { windowManager.removeView(v) }
            bannerView = null
        }
    }

    private fun createBanner(): TextView {
        return TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(40, 22, 40, 22)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D32F2F"))
                cornerRadius = 48f
            }
        }
    }
}
