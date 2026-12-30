package com.lockout.app.ui.lock

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.lockout.app.data.prefs.AppPrefs
import com.lockout.app.ui.theme.themeSpecFor

/**
 * Instant zero-flash full-screen accessibility shield (TYPE_ACCESSIBILITY_OVERLAY).
 * Pre-inflates in onServiceConnected() so showing it on a locked app open happens in ~1 frame (< 30ms),
 * covering the locked app immediately while LockScreenActivity initializes behind it.
 */
class InstantLockOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefs = AppPrefs(context)

    private var rootView: LinearLayout? = null
    private var titleView: TextView? = null
    private var subtitleView: TextView? = null
    private var isShowing = false
    private val autoDismissRunnable = Runnable { hideInternal() }

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.CENTER
    }

    fun warmUp() {
        mainHandler.post { ensureViewBuilt() }
    }

    fun show(appLabel: String, detail: String) {
        val applyShow: () -> Unit = {
            ensureViewBuilt()
            applyActiveTheme()
            titleView?.text = appLabel
            subtitleView?.text = detail
            mainHandler.removeCallbacks(autoDismissRunnable)
            if (!isShowing) {
                runCatching {
                    windowManager.addView(rootView, params)
                    isShowing = true
                }
            }
            // Fallback dismiss if LockScreenActivity couldn't appear within 2.5s
            mainHandler.postDelayed(autoDismissRunnable, 2_500L)
            Unit
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            applyShow()
        } else {
            mainHandler.post(applyShow)
        }
    }

    fun dismiss() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            mainHandler.removeCallbacks(autoDismissRunnable)
            hideInternal()
        } else {
            mainHandler.post {
                mainHandler.removeCallbacks(autoDismissRunnable)
                hideInternal()
            }
        }
    }

    private fun hideInternal() {
        if (!isShowing) return
        val v = rootView ?: return
        runCatching { windowManager.removeViewImmediate(v) }
            .onFailure { runCatching { windowManager.removeView(v) } }
        isShowing = false
    }

    private fun applyActiveTheme() {
        val spec = themeSpecFor(prefs.themePreset)
        titleView?.setTextColor(spec.darkPrimaryArgb.toInt())
        subtitleView?.setTextColor(spec.darkText.toArgb())
        rootView?.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                spec.lockTop.toArgb(),
                spec.lockMid.toArgb(),
                spec.lockViolet.toArgb()
            )
        )
    }

    private fun ensureViewBuilt() {
        if (rootView != null) return
        val density = context.resources.displayMetrics.density
        val title = TextView(context).apply {
            setTextColor(Color.parseColor("#C6FF3D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            gravity = Gravity.CENTER
            text = "Locked"
        }.also { titleView = it }

        val sub = TextView(context).apply {
            setTextColor(Color.parseColor("#F4F6FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            setPadding(0, (10 * density).toInt(), 0, 0)
            text = "Time limit reached"
        }.also { subtitleView = it }

        rootView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val pad = (32 * density).toInt()
            setPadding(pad, pad, pad, pad)
            addView(title)
            addView(sub)
        }
        applyActiveTheme()
    }

    fun destroy() {
        dismiss()
        mainHandler.post {
            rootView = null
            titleView = null
            subtitleView = null
        }
    }
}
