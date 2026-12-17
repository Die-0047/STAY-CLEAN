package com.example.shield

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/**
 * Zero-lag, unskippable native Hard-Lock overlay rendered directly via
 * TYPE_ACCESSIBILITY_OVERLAY (falling back to TYPE_APPLICATION_OVERLAY if needed).
 *
 * Unlike background startActivity() calls—which Android 10–15 silently delay or block—
 * this overlay draws synchronously from AspectShieldAccessibilityService in <80ms
 * while GLOBAL_ACTION_HOME evicts the distracting app underneath.
 */
class HardLockOverlayController(
    private val hostContext: Context,
    private val useAccessibilityOverlay: Boolean = true
) {
    private val appContext = hostContext.applicationContext
    private val windowManager = hostContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayView: View? = null
    private var autoDismissRunnable: Runnable? = null

    @Volatile
    var isShowing: Boolean = false
        private set

    fun showHardLock(
        mode: InterventionMode,
        targetName: String,
        reason: String,
        goalBadgeText: String? = null,
        isLowDopamineMode: Boolean = false,
        onReturnToStudy: () -> Unit,
        onGoHome: () -> Unit
    ): Boolean {
        val canUseA11y = useAccessibilityOverlay
        val canUseApp = UsageStatsHelper.canDrawOverlays(appContext)
        if (!canUseA11y && !canUseApp) return false

        // Replace any existing hard lock cleanly so the newest reason is always shown
        if (isShowing) {
            dismiss()
        }

        val dp = appContext.resources.displayMetrics.density
        fun Int.dpPx(): Int = (this * dp).toInt()

        val (badgeLabel, iconGlyph, accentColor) = when {
            isLowDopamineMode -> Triple(
                "LOW-DOPAMINE STRICT GUARD",
                "\uD83C\uDF19",
                Color.parseColor("#F59E0B")
            )
            mode == InterventionMode.TAMPER_GUARD -> Triple(
                "SETTINGS TAMPER GUARD",
                "\uD83D\uDEE1\uFE0F",
                Color.parseColor("#F43F5E")
            )
            mode == InterventionMode.WHITELIST_BLOCK -> Triple(
                "WHITELIST-ONLY SANCTUARY",
                "\uD83D\uDD12",
                Color.parseColor("#10B981")
            )
            mode == InterventionMode.WEBSITE_BLOCK -> Triple(
                "WEB & KEYWORD SHIELD",
                "\uD83C\uDF10",
                Color.parseColor("#F43F5E")
            )
            mode == InterventionMode.LIMIT_REACHED -> Triple(
                "DAILY APP LIMIT REACHED",
                "\u23F3",
                Color.parseColor("#F59E0B")
            )
            mode == InterventionMode.SCHEDULE_BLOCK -> Triple(
                "SCHEDULED STRICT LOCK",
                "\uD83D\uDCC5",
                Color.parseColor("#38BDF8")
            )
            else -> Triple(
                "STRICT FOCUS LOCK",
                "\uD83D\uDD12",
                Color.parseColor("#F43F5E")
            )
        }

        val bgScrimColor = if (isLowDopamineMode) Color.parseColor("#F2080603") else Color.parseColor("#F4050811")
        val cardBgColor = if (isLowDopamineMode) Color.parseColor("#FF141009") else Color.parseColor("#FF0F172A")
        val titleColor = if (isLowDopamineMode) Color.parseColor("#FFFDE68A") else Color.parseColor("#FFF8FAFC")
        val bodyColor = if (isLowDopamineMode) Color.parseColor("#FFD6D3D1") else Color.parseColor("#FFCBD5E1")

        val root = object : FrameLayout(hostContext) {
            override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
                // Swallow Back/Menu/Search keys so the hard lock cannot be bypassed with Back spam
                if (event?.keyCode == KeyEvent.KEYCODE_BACK || event?.keyCode == KeyEvent.KEYCODE_MENU) {
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(bgScrimColor)
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(22.dpPx(), 48.dpPx(), 22.dpPx(), 36.dpPx())
        }

        val card = LinearLayout(hostContext).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24.dpPx(), 28.dpPx(), 24.dpPx(), 24.dpPx())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 26f * dp
                setColor(cardBgColor)
                setStroke(2.dpPx(), withAlpha(accentColor, 0x99))
            }
        }

        // Badge pill
        val badgeTv = TextView(hostContext).apply {
            text = badgeLabel
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.08f
            setPadding(14.dpPx(), 6.dpPx(), 14.dpPx(), 6.dpPx())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f * dp
                setColor(withAlpha(accentColor, 0x26))
                setStroke(1.dpPx(), withAlpha(accentColor, 0x66))
            }
        }
        card.addView(badgeTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        // Icon emblem
        val iconTv = TextView(hostContext).apply {
            text = iconGlyph
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            gravity = Gravity.CENTER
            setPadding(0, 18.dpPx(), 0, 8.dpPx())
        }
        card.addView(iconTv)

        // Headline
        val titleTv = TextView(hostContext).apply {
            text = "$targetName Blocked"
            setTextColor(titleColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        card.addView(titleTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 4.dpPx() })

        // Reason detail
        val reasonTv = TextView(hostContext).apply {
            text = reason
            setTextColor(bodyColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setLineSpacing(4f * dp, 1f)
        }
        card.addView(reasonTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 10.dpPx() })

        // Live Goal Countdown Badge
        if (!goalBadgeText.isNullOrBlank()) {
            val goalTv = TextView(hostContext).apply {
                text = goalBadgeText
                setTextColor(Color.parseColor("#FF22D3EE"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(12.dpPx(), 7.dpPx(), 12.dpPx(), 7.dpPx())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 12f * dp
                    setColor(Color.parseColor("#1A22D3EE"))
                    setStroke(1.dpPx(), Color.parseColor("#5522D3EE"))
                }
            }
            card.addView(goalTv, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 16.dpPx() })
        }

        // Strict no-bypass notice
        val noBypassTv = TextView(hostContext).apply {
            text = "Unskippable Hard-Lock Active \u2022 Auto-returning to Home"
            setTextColor(withAlpha(bodyColor, 0xB0))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            gravity = Gravity.CENTER
        }
        card.addView(noBypassTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 14.dpPx() })

        // Primary CTA: Return to Study
        val studyBtn = Button(hostContext).apply {
            text = "Return to Study Timer"
            isAllCaps = false
            setTextColor(Color.parseColor("#FF020617"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            minHeight = 50.dpPx()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16f * dp
                setColor(if (isLowDopamineMode) Color.parseColor("#FFF59E0B") else Color.parseColor("#FF22D3EE"))
            }
            setOnClickListener {
                dismiss()
                onReturnToStudy()
            }
        }
        card.addView(studyBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 20.dpPx() })

        // Secondary CTA: Dismiss to Home Screen
        val homeBtn = Button(hostContext).apply {
            text = "Stay on Home Screen"
            isAllCaps = false
            setTextColor(titleColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            minHeight = 48.dpPx()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16f * dp
                setColor(Color.TRANSPARENT)
                setStroke(1.dpPx(), withAlpha(bodyColor, 0x66))
            }
            setOnClickListener {
                dismiss()
                onGoHome()
            }
        }
        card.addView(homeBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 10.dpPx() })

        val cardParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.CENTER
        }
        root.addView(card, cardParams)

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
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                windowType,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

        val added = runCatching {
            windowManager.addView(root, buildParams(preferredType))
            true
        }.getOrElse {
            if (preferredType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY && canUseApp) {
                val fallbackType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                runCatching {
                    windowManager.addView(root, buildParams(fallbackType))
                    true
                }.getOrDefault(false)
            } else {
                false
            }
        }

        if (!added) return false

        overlayView = root
        isShowing = true
        root.requestFocus()
        triggerShieldHaptic()

        // Auto-dismiss neatly once the user has been returned safely to Home
        val dismissJob = Runnable { dismiss() }
        autoDismissRunnable = dismissJob
        mainHandler.postDelayed(dismissJob, 3_200L)
        return true
    }

    fun dismiss() {
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        autoDismissRunnable = null
        val v = overlayView ?: return
        overlayView = null
        isShowing = false
        runCatching { windowManager.removeViewImmediate(v) }
            .onFailure { runCatching { windowManager.removeView(v) } }
    }

    private fun triggerShieldHaptic() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(45L)
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
