package com.example.shield

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Mid-Session Doomscroll Reality-Check Pill:
 * Displays a sleek, non-focusable floating timer chip while the user is inside an
 * unlocked distracting app (e.g., "Instagram • 4m left") with a 1-tap "Snap Back"
 * button that immediately closes the distraction and returns to the Focus Timer.
 */
class FloatingRealityPillController(
    private val hostContext: Context,
    private val useAccessibilityOverlay: Boolean = true
) {
    private val appContext = hostContext.applicationContext
    private val windowManager = hostContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var pillView: View? = null
    private var labelView: TextView? = null
    private var snapBackCallback: (() -> Unit)? = null

    @Volatile
    var isShowing: Boolean = false
        private set

    fun showOrUpdate(
        appName: String,
        remainingMinutes: Int,
        onSnapBack: () -> Unit
    ) {
        mainHandler.post {
            snapBackCallback = onSnapBack
            val shortName = appName.trim().take(14)
            val mins = remainingMinutes.coerceAtLeast(1)
            val statusText = "$shortName \u2022 ${mins}m left"

            if (isShowing && labelView != null) {
                labelView?.text = statusText
                return@post
            }

            val canUseA11y = useAccessibilityOverlay
            val canUseAppOverlay = UsageStatsHelper.canDrawOverlays(appContext)
            if (!canUseA11y && !canUseAppOverlay) return@post

            val dp = appContext.resources.displayMetrics.density
            val container = LinearLayout(hostContext).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((12 * dp).toInt(), (7 * dp).toInt(), (8 * dp).toInt(), (7 * dp).toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 999f * dp
                    setColor(Color.parseColor("#E60F172A"))
                    setStroke((1.2f * dp).toInt(), Color.parseColor("#6622D3EE"))
                }
                elevation = 8f * dp
            }

            val tvStatus = TextView(hostContext).apply {
                text = statusText
                setTextColor(Color.parseColor("#F8FAFC"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, 0, (10 * dp).toInt(), 0)
            }

            val tvSnap = TextView(hostContext).apply {
                text = "Snap Back"
                setTextColor(Color.parseColor("#020617"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding((10 * dp).toInt(), (5 * dp).toInt(), (10 * dp).toInt(), (5 * dp).toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 999f * dp
                    setColor(Color.parseColor("#22D3EE"))
                }
                setOnClickListener {
                    val cb = snapBackCallback
                    dismiss()
                    cb?.invoke()
                }
            }

            container.addView(tvStatus)
            container.addView(tvSnap)

            val preferredType = when {
                canUseA11y -> WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else -> {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
            }

            fun buildParams(windowType: Int): WindowManager.LayoutParams =
                WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    windowType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.END
                    x = (12 * dp).toInt()
                    y = (44 * dp).toInt()
                }

            var attached = runCatching {
                windowManager.addView(container, buildParams(preferredType))
                true
            }.getOrDefault(false)

            if (!attached && canUseA11y && canUseAppOverlay) {
                val fallbackType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                attached = runCatching {
                    windowManager.addView(container, buildParams(fallbackType))
                    true
                }.getOrDefault(false)
            }

            if (attached) {
                pillView = container
                labelView = tvStatus
                isShowing = true
            }
        }
    }

    fun dismiss() {
        mainHandler.post {
            val view = pillView
            pillView = null
            labelView = null
            snapBackCallback = null
            isShowing = false
            if (view != null) {
                runCatching { windowManager.removeViewImmediate(view) }
            }
        }
    }
}
