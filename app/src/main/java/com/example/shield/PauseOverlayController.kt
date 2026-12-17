package com.example.shield

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.example.R
import com.example.data.SavedFlashcard
import java.util.Locale

/**
 * Manages the full-screen Mindful Friction overlay powered by Block Screen Studio:
 *  - Prefers TYPE_ACCESSIBILITY_OVERLAY inside AccessibilityService, falling back cleanly
 *    to TYPE_APPLICATION_OVERLAY if needed.
 *  - Supports 4 Pause Types (Breathing Curtain, Breathing + Haptic Pulse, Calm Countdown & Quote,
 *    Quick Recall Flashcard), Dual-Tone Palettes, Custom Icons/Headlines, Random Appearance,
 *    Per-App Block Screens, Auto Night/Study Styling, Escalating Friction, Live Goal Countdown Badge,
 *    and Hold-to-Continue (3s) friction.
 */
class PauseOverlayController(
    private val hostContext: Context,
    private val useAccessibilityOverlay: Boolean = false
) {
    private val appContext = hostContext.applicationContext
    private val windowManager = hostContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayView: View? = null
    private var activeAnimator: AnimatorSet? = null
    private var holdAnimator: ObjectAnimator? = null
    private var countdownRunnable: Runnable? = null
    private var challengeAdvanceRunnable: Runnable? = null

    @Volatile
    var isShowing: Boolean = false
        private set

    private data class ResolvedBlockPresentation(
        val palette: BlockScreenPalette,
        val iconSymbol: String,
        val headline: String,
        val pauseType: PauseType,
        val pauseDurationSec: Int,
        val forceChallenge: Boolean,
        val noticeBadge: String?
    )

    @SuppressLint("ClickableViewAccessibility")
    fun show(
        targetPackage: String,
        targetAppName: String,
        todayUsedMinutes: Int,
        config: ShieldConfig,
        preloadedBackground: Bitmap?,
        isPreview: Boolean = false,
        goalBadgeText: String? = null,
        dailyOpenCount: Int = 1,
        savedFlashcards: List<SavedFlashcard> = emptyList(),
        activeProfile: FocusModeProfile? = null,
        isStudyContext: Boolean = false,
        isBedtimeContext: Boolean = false,
        isLowDopamineMode: Boolean = false,
        lectureGuardTopic: String? = null,
        onLectureContinue10m: (() -> Unit)? = null,
        onCloseApp: () -> Unit,
        onGrantAccess: (intention: String, durationMinutes: Int) -> Unit,
        onChallengeSolved: () -> Unit = {},
        onDetourSelected: (destination: String) -> Unit = {}
    ): Boolean {
        if (isShowing) return true

        val canUseA11yOverlay = useAccessibilityOverlay
        val canUseAppOverlay = UsageStatsHelper.canDrawOverlays(appContext)
        if (!canUseA11yOverlay && !canUseAppOverlay) return false

        val presentation = resolvePresentation(
            targetPackage = targetPackage,
            config = config,
            dailyOpenCount = dailyOpenCount,
            activeProfile = activeProfile,
            isStudyContext = isStudyContext,
            isBedtimeContext = isBedtimeContext,
            isLowDopamineMode = isLowDopamineMode
        )

        val themedContext = ContextThemeWrapper(hostContext, R.style.Theme_MyApplication)
        val view = LayoutInflater.from(themedContext).inflate(R.layout.overlay_pause_layout, null)

        val preferredType = when {
            canUseA11yOverlay -> WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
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

        // 1. Background Layer
        val bgImageView = view.findViewById<ImageView>(R.id.iv_overlay_background)
        val scrimView = view.findViewById<View>(R.id.view_overlay_scrim)
        val rootView = view.findViewById<View>(R.id.overlay_root)

        val paletteCardColor = presentation.palette.cardBgHex.toInt()
        val paletteAccentColor = presentation.palette.accentHex.toInt()
        val paletteTitleColor = presentation.palette.titleHex.toInt()
        val paletteBtnBgColor = presentation.palette.buttonBgHex.toInt()
        val paletteBtnTextColor = presentation.palette.buttonTextHex.toInt()

        val safeBg = preloadedBackground?.takeIf { !it.isRecycled }
        val usePhotoBg = safeBg != null &&
            config.overlayBackgroundMode != OverlayBackgroundStore.MODE_DEFAULT_MINT &&
            !isBedtimeContext &&
            !isLowDopamineMode
        if (usePhotoBg && safeBg != null) {
            bgImageView.setImageBitmap(safeBg)
            bgImageView.visibility = View.VISIBLE
            scrimView.setBackgroundColor(Color.parseColor("#8C020617"))
        } else {
            bgImageView.visibility = View.GONE
            rootView.setBackgroundColor(
                when {
                    isLowDopamineMode -> Color.parseColor("#0B0805")
                    presentation.palette.darkSurface -> Color.parseColor("#04060D")
                    else -> Color.parseColor("#090B10")
                }
            )
            scrimView.setBackgroundColor(Color.TRANSPARENT)
        }

        // Step containers & views
        val step1Container = view.findViewById<View>(R.id.step1_container)
        val breathingCurtain = view.findViewById<View>(R.id.view_breathing_curtain)
        val tvBreathingBadge = view.findViewById<TextView>(R.id.tv_breathing_badge)
        val tvEscalationNotice = view.findViewById<TextView>(R.id.tv_escalation_notice)
        val tvBreathingIcon = view.findViewById<TextView>(R.id.tv_breathing_icon)
        val tvBreathingStatus = view.findViewById<TextView>(R.id.tv_breathing_status)
        val tvBreathingSub = view.findViewById<TextView>(R.id.tv_breathing_sub)
        val tvBreathingTimer = view.findViewById<TextView>(R.id.tv_breathing_timer)
        val llRecallCard = view.findViewById<LinearLayout>(R.id.ll_recall_pause_card)
        val tvRecallSubject = view.findViewById<TextView>(R.id.tv_recall_subject)
        val tvRecallQuestion = view.findViewById<TextView>(R.id.tv_recall_question)
        val tvRecallAnswer = view.findViewById<TextView>(R.id.tv_recall_answer)
        val btnRecallReveal = view.findViewById<Button>(R.id.btn_recall_reveal)

        val step2Container = view.findViewById<View>(R.id.step2_container)
        val llStep2Card = view.findViewById<LinearLayout>(R.id.ll_step2_card)
        val tvStep2GoalBadge = view.findViewById<TextView>(R.id.tv_step2_goal_badge)
        val tvStep2Icon = view.findViewById<TextView>(R.id.tv_step2_icon)
        val tvStep2AppName = view.findViewById<TextView>(R.id.tv_step2_app_name)
        val tvStep2Heading = view.findViewById<TextView>(R.id.tv_step2_heading)
        val tvStep2Usage = view.findViewById<TextView>(R.id.tv_step2_usage)
        val btnCloseApp = view.findViewById<Button>(R.id.btn_close_app)
        val btnContinueApp = view.findViewById<Button>(R.id.btn_continue_app)
        val pbHoldContinue = view.findViewById<ProgressBar>(R.id.pb_hold_continue)

        val stepChallengeContainer = view.findViewById<View>(R.id.step_challenge_container)
        val tvChallengeBadge = view.findViewById<TextView>(R.id.tv_challenge_badge)
        val tvChallengeChapter = view.findViewById<TextView>(R.id.tv_challenge_chapter)
        val tvChallengeQuestion = view.findViewById<TextView>(R.id.tv_challenge_question)
        val tvChallengeFeedback = view.findViewById<TextView>(R.id.tv_challenge_feedback)
        val challengeOptionBtns = listOf(
            view.findViewById<Button>(R.id.btn_challenge_opt_0),
            view.findViewById<Button>(R.id.btn_challenge_opt_1),
            view.findViewById<Button>(R.id.btn_challenge_opt_2),
            view.findViewById<Button>(R.id.btn_challenge_opt_3)
        )
        val btnChallengeClose = view.findViewById<Button>(R.id.btn_challenge_close_app)

        val step3Container = view.findViewById<View>(R.id.step3_container)
        val llIntentionsList = view.findViewById<LinearLayout>(R.id.ll_intentions_list)
        val btnStep3Close = view.findViewById<Button>(R.id.btn_step3_close_app)

        val step4Container = view.findViewById<View>(R.id.step4_container)
        val tvStep4Summary = view.findViewById<TextView>(R.id.tv_step4_intention_summary)
        val btnStep4Close = view.findViewById<Button>(R.id.btn_step4_close_app)

        val stepDetourContainer = view.findViewById<View>(R.id.step_detour_container)
        val btnDetourTimer = view.findViewById<Button>(R.id.btn_detour_timer)
        val btnDetourScratch = view.findViewById<Button>(R.id.btn_detour_scratch)
        val btnDetourBookmarks = view.findViewById<Button>(R.id.btn_detour_bookmarks)
        val btnDetourHome = view.findViewById<Button>(R.id.btn_detour_home)

        // Apply Block Screen Studio Dual-Tone Styling to Step 1 & Step 2
        val dp = appContext.resources.displayMetrics.density
        tvBreathingIcon.text = presentation.iconSymbol
        tvBreathingBadge.text = activeProfile?.name?.uppercase(Locale.US) ?: "ASPECT SHIELD PAUSE"
        if (!presentation.noticeBadge.isNullOrBlank()) {
            tvEscalationNotice.text = presentation.noticeBadge
            tvEscalationNotice.visibility = View.VISIBLE
        } else {
            tvEscalationNotice.visibility = View.GONE
        }

        // Dynamic rounded dual-tone card for Step 2 (matching Block Screen Studio live preview!)
        llStep2Card.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28f * dp
            setColor(
                if (usePhotoBg) {
                    Color.argb(232, Color.red(paletteCardColor), Color.green(paletteCardColor), Color.blue(paletteCardColor))
                } else {
                    paletteCardColor
                }
            )
            setStroke((1.5f * dp).toInt(), withAlpha(paletteAccentColor, 0x55))
        }
        tvStep2Icon.text = presentation.iconSymbol
        tvStep2Icon.setTextColor(paletteTitleColor)
        tvStep2AppName.text = targetAppName.uppercase(Locale.getDefault())
        tvStep2AppName.setTextColor(paletteAccentColor)
        tvStep2Heading.text = presentation.headline
        tvStep2Heading.setTextColor(paletteTitleColor)

        if (config.showGoalCountdownBadge && !goalBadgeText.isNullOrBlank()) {
            tvStep2GoalBadge.text = goalBadgeText
            tvStep2GoalBadge.setTextColor(paletteTitleColor)
            tvStep2GoalBadge.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f * dp
                setColor(withAlpha(paletteAccentColor, 0x26))
                setStroke((1f * dp).toInt(), withAlpha(paletteAccentColor, 0x66))
            }
            tvStep2GoalBadge.visibility = View.VISIBLE
        } else {
            tvStep2GoalBadge.visibility = View.GONE
        }

        tvStep2Usage.setTextColor(paletteTitleColor)
        tvStep2Usage.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * dp
            setColor(withAlpha(paletteTitleColor, 0x16))
        }

        btnCloseApp.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18f * dp
            setColor(paletteBtnBgColor)
        }
        btnCloseApp.setTextColor(paletteBtnTextColor)

        btnContinueApp.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18f * dp
            setColor(withAlpha(paletteTitleColor, 0x14))
            setStroke((1f * dp).toInt(), withAlpha(paletteTitleColor, 0x44))
        }
        btnContinueApp.setTextColor(paletteTitleColor)
        pbHoldContinue.progressTintList = ColorStateList.valueOf(paletteAccentColor)

        var selectedIntention = "Mindful check-in"
        val customIntentions = config.customIntentions
        val mustSolveChallenge = config.studyChallengeEnabled ||
            presentation.forceChallenge ||
            activeProfile?.strictness() == ProfileStrictness.CHALLENGE

        fun hideAllSteps() {
            step1Container.visibility = View.GONE
            step2Container.visibility = View.GONE
            stepChallengeContainer.visibility = View.GONE
            step3Container.visibility = View.GONE
            step4Container.visibility = View.GONE
            stepDetourContainer.visibility = View.GONE
        }

        fun advanceToIntentionOrTimer() {
            hideAllSteps()
            if (config.intentionsEnabled && customIntentions.isNotEmpty()) {
                step3Container.visibility = View.VISIBLE
            } else {
                step4Container.visibility = View.VISIBLE
            }
        }

        val handleDirectClose: () -> Unit = {
            dismiss()
            onCloseApp()
        }

        val handleCloseWithOptionalDetour: () -> Unit = {
            if (config.dopamineDetourEnabled && stepDetourContainer.visibility != View.VISIBLE) {
                hideAllSteps()
                stepDetourContainer.visibility = View.VISIBLE
            } else {
                handleDirectClose()
            }
        }

        // Consume KEYCODE_BACK so Back gestures cannot bypass or break the overlay
        rootView.isFocusable = true
        rootView.isFocusableInTouchMode = true
        rootView.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) {
                    if (isPreview) {
                        handleDirectClose()
                    } else if (step1Container.visibility != View.VISIBLE) {
                        handleDirectClose()
                    }
                }
                true
            } else {
                false
            }
        }

        // Step 2 usage label & continue text
        val usageLabel = if (UsageStatsHelper.hasUsageStatsPermission(appContext)) {
            val openSuffix = if (dailyOpenCount > 1) " \u2022 Open #$dailyOpenCount" else ""
            "Today: ${formatMinutesReadable(todayUsedMinutes)}$openSuffix"
        } else if (isPreview) {
            "Today: 17m \u2022 Open #$dailyOpenCount (preview)"
        } else if (dailyOpenCount > 1) {
            "Open #$dailyOpenCount today"
        } else {
            "Enable Usage Access to track daily time"
        }
        val isLectureCheckIn = !lectureGuardTopic.isNullOrBlank()
        if (isLectureCheckIn) {
            tvStep2Icon.text = "\uD83C\uDF93"
            tvStep2AppName.text = "YOUTUBE LECTURE GUARD \u2022 10M CHECK-IN"
            tvStep2Heading.text = "Still studying \"$lectureGuardTopic\", or did Shorts grab you?"
            tvStep2Usage.text = "Quick focus check \u2022 Keep Shorts off & stay on your lecture"
            btnCloseApp.text = "Shorts grabbed me \u2014 Close YouTube"
            btnContinueApp.text = "Still on my lecture (+10 min)"
        } else {
            tvStep2Usage.text = usageLabel

            val baseContinueLabel = if (mustSolveChallenge) {
                "Continue (Solve 1 CBSE 10th Question)"
            } else {
                "Continue in app"
            }
            btnContinueApp.text = if (config.holdToContinueEnabled) {
                "Hold 3s \u2022 $baseContinueLabel"
            } else {
                baseContinueLabel
            }
        }

        btnCloseApp.setOnClickListener {
            if (isLectureCheckIn) handleDirectClose() else handleCloseWithOptionalDetour()
        }
        btnChallengeClose.setOnClickListener { handleCloseWithOptionalDetour() }
        btnStep3Close.setOnClickListener { handleCloseWithOptionalDetour() }
        btnStep4Close.setOnClickListener { handleCloseWithOptionalDetour() }

        // Dopamine Detour buttons
        btnDetourTimer.setOnClickListener {
            dismiss()
            onDetourSelected(DETOUR_TIMER)
        }
        btnDetourScratch.setOnClickListener {
            dismiss()
            onDetourSelected(DETOUR_SCRATCH)
        }
        btnDetourBookmarks.setOnClickListener {
            dismiss()
            onDetourSelected(DETOUR_BOOKMARKS)
        }
        btnDetourHome.setOnClickListener { handleDirectClose() }

        // CBSE Class 10 (2026-27) Study Challenge loader
        var currentQuestion: CbseChallengeQuestion? = null
        fun bindChallengeQuestion(excludeId: String? = null) {
            val q = CbseClass10ChallengeBank.pickQuestion(config.studyChallengeSubject, excludeId)
            currentQuestion = q
            tvChallengeBadge.text = "CBSE CLASS 10 (2026\u201327) \u2022 ${q.subject.uppercase(Locale.US)}"
            tvChallengeChapter.text = "Chapter: ${q.chapter}"
            tvChallengeQuestion.text = q.question
            tvChallengeFeedback.visibility = View.GONE

            challengeOptionBtns.forEachIndexed { idx, btn ->
                val optionText = q.options.getOrNull(idx)
                if (optionText != null) {
                    btn.visibility = View.VISIBLE
                    btn.isEnabled = true
                    btn.text = optionText
                    btn.setTextColor(Color.WHITE)
                    btn.setOnClickListener {
                        challengeOptionBtns.forEach { it.isEnabled = false }
                        if (idx == q.correctIndex) {
                            tvChallengeFeedback.setTextColor(Color.parseColor("#34D399"))
                            tvChallengeFeedback.text = "Correct! ${q.explanation}"
                            tvChallengeFeedback.visibility = View.VISIBLE
                            onChallengeSolved()
                            val advance = Runnable {
                                if (isShowing && overlayView != null) {
                                    advanceToIntentionOrTimer()
                                }
                            }
                            challengeAdvanceRunnable = advance
                            mainHandler.postDelayed(advance, 1_050L)
                        } else {
                            tvChallengeFeedback.setTextColor(Color.parseColor("#FBBF24"))
                            tvChallengeFeedback.text = "Not quite \u2014 Answer: ${q.options[q.correctIndex]}. Loading next CBSE question..."
                            tvChallengeFeedback.visibility = View.VISIBLE
                            val reload = Runnable {
                                if (isShowing && overlayView != null) {
                                    bindChallengeQuestion(excludeId = currentQuestion?.id)
                                }
                            }
                            challengeAdvanceRunnable = reload
                            mainHandler.postDelayed(reload, 1_450L)
                        }
                    }
                } else {
                    btn.visibility = View.GONE
                }
            }
        }

        val proceedContinueAction: () -> Unit = {
            if (mustSolveChallenge) {
                hideAllSteps()
                bindChallengeQuestion()
                stepChallengeContainer.visibility = View.VISIBLE
            } else {
                advanceToIntentionOrTimer()
            }
        }

        if (isLectureCheckIn) {
            pbHoldContinue.visibility = View.GONE
            btnContinueApp.setOnTouchListener(null)
            btnContinueApp.setOnClickListener {
                dismiss()
                onLectureContinue10m?.invoke()
            }
        } else if (config.holdToContinueEnabled) {
            pbHoldContinue.visibility = View.VISIBLE
            pbHoldContinue.progress = 0
            btnContinueApp.setOnClickListener(null)
            btnContinueApp.setOnTouchListener { _, motionEvent ->
                when (motionEvent.action) {
                    MotionEvent.ACTION_DOWN -> {
                        holdAnimator?.cancel()
                        pbHoldContinue.progress = 0
                        var completed = false
                        val anim = ObjectAnimator.ofInt(pbHoldContinue, "progress", 0, 100).apply {
                            duration = 3_000L
                            interpolator = LinearInterpolator()
                            addListener(object : AnimatorListenerAdapter() {
                                override fun onAnimationCancel(animation: Animator) {
                                    completed = false
                                }

                                override fun onAnimationEnd(animation: Animator) {
                                    if (completed && isShowing && overlayView != null) {
                                        pulseHaptic(45L)
                                        proceedContinueAction()
                                    }
                                }
                            })
                        }
                        completed = true
                        holdAnimator = anim
                        anim.start()
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (pbHoldContinue.progress < 100) {
                            holdAnimator?.cancel()
                            pbHoldContinue.progress = 0
                        }
                        true
                    }
                    else -> false
                }
            }
        } else {
            pbHoldContinue.visibility = View.GONE
            btnContinueApp.setOnTouchListener(null)
            btnContinueApp.setOnClickListener { proceedContinueAction() }
        }

        // Populate Step 3 custom intentions buttons
        llIntentionsList.removeAllViews()
        val marginPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 10f, appContext.resources.displayMetrics
        ).toInt()
        val btnHeightPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 50f, appContext.resources.displayMetrics
        ).toInt()

        val step3Items = customIntentions.ifEmpty { listOf("Continue") }
        step3Items.forEach { intentionText ->
            val btn = Button(themedContext).apply {
                text = intentionText
                isAllCaps = false
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setBackgroundResource(R.drawable.bg_overlay_secondary_btn)
                stateListAnimator = null
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    btnHeightPx
                ).apply { bottomMargin = marginPx }
                setOnClickListener {
                    selectedIntention = intentionText
                    tvStep4Summary.text = "Intention: \"$intentionText\""
                    step3Container.visibility = View.GONE
                    step4Container.visibility = View.VISIBLE
                }
            }
            llIntentionsList.addView(btn)
        }

        // Step 4 time-limit buttons (1, 5, 10, 15, 30 min)
        val timeButtons = listOf(
            R.id.btn_time_1 to 1,
            R.id.btn_time_5 to 5,
            R.id.btn_time_10 to 10,
            R.id.btn_time_15 to 15,
            R.id.btn_time_30 to 30
        )
        timeButtons.forEach { (id, minutes) ->
            view.findViewById<Button>(id).setOnClickListener {
                dismiss()
                onGrantAccess(selectedIntention, minutes)
            }
        }

        // Attach to WindowManager
        var attached = runCatching {
            windowManager.addView(view, buildParams(preferredType))
            true
        }.getOrDefault(false)

        if (!attached && canUseA11yOverlay && canUseAppOverlay) {
            val fallbackType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            attached = runCatching {
                windowManager.addView(view, buildParams(fallbackType))
                true
            }.getOrDefault(false)
        }

        if (!attached) return false

        overlayView = view
        isShowing = true

        if (isLectureCheckIn) {
            hideAllSteps()
            step2Container.visibility = View.VISIBLE
            view.post {
                if (isShowing && overlayView != null) {
                    rootView.requestFocus()
                }
            }
            return true
        }

        // Launch Step 1 according to the resolved PauseType
        val totalSeconds = presentation.pauseDurationSec.coerceIn(5, 30)
        val halfDurationMs = (totalSeconds * 1_000L) / 2L
        val exhaleSwitchSec = totalSeconds / 2

        // Setup Quick Recall card if QUICK_RECALL pause type is selected
        if (presentation.pauseType == PauseType.QUICK_RECALL) {
            llRecallCard.visibility = View.VISIBLE
            tvRecallAnswer.visibility = View.GONE
            btnRecallReveal.visibility = View.VISIBLE
            val card = savedFlashcards.randomOrNull()
            if (card != null) {
                tvRecallSubject.text = "WEAK-TOPIC FLASHCARD \u2022 ${card.subject.uppercase(Locale.US)}"
                tvRecallQuestion.text = card.question
                tvRecallAnswer.text = card.answer
            } else {
                val q = CbseClass10ChallengeBank.pickQuestion(config.studyChallengeSubject)
                tvRecallSubject.text = "CBSE CLASS 10 \u2022 ${q.subject.uppercase(Locale.US)}"
                tvRecallQuestion.text = q.question
                tvRecallAnswer.text = "${q.options[q.correctIndex]} \u2014 ${q.explanation}"
            }
            btnRecallReveal.setOnClickListener {
                tvRecallAnswer.visibility = View.VISIBLE
                btnRecallReveal.visibility = View.GONE
            }
        } else {
            llRecallCard.visibility = View.GONE
        }

        view.post {
            if (!isShowing || overlayView == null) return@post
            rootView.requestFocus()

            val screenHeight = view.height.toFloat().takeIf { it > 0f }
                ?: appContext.resources.displayMetrics.heightPixels.toFloat()

            val randomQuote = RANDOMIZED_PAUSE_PALETTES.random().quote
            tvBreathingTimer.text = "${totalSeconds}s"

            when (presentation.pauseType) {
                PauseType.CALM_COUNTDOWN -> {
                    breathingCurtain.translationY = 0f
                    breathingCurtain.alpha = 0.86f
                    tvBreathingStatus.text = "Pause & Reflect"
                    tvBreathingSub.text = "\"$randomQuote\""
                }
                PauseType.QUICK_RECALL -> {
                    breathingCurtain.translationY = 0f
                    breathingCurtain.alpha = 0.90f
                    tvBreathingStatus.text = "Quick Recall Pause"
                    tvBreathingSub.text = "Test your memory for ${totalSeconds}s before opening $targetAppName"
                }
                PauseType.BREATHING_HAPTIC -> {
                    breathingCurtain.translationY = screenHeight
                    tvBreathingStatus.text = "Breathe in..."
                    tvBreathingSub.text = "Feel the gentle haptic rhythm (${totalSeconds}s pause)"
                    pulseHaptic(40L)
                }
                PauseType.BREATHING_CURTAIN -> {
                    breathingCurtain.translationY = screenHeight
                    tvBreathingStatus.text = "Breathe in..."
                    tvBreathingSub.text = "Take a calm ${totalSeconds}-second pause before opening $targetAppName"
                }
            }

            var secondsLeft = totalSeconds
            val ticker = object : Runnable {
                override fun run() {
                    if (!isShowing || overlayView == null) return
                    secondsLeft -= 1
                    if (secondsLeft > 0) {
                        tvBreathingTimer.text = "${secondsLeft}s"
                        if (presentation.pauseType == PauseType.BREATHING_CURTAIN ||
                            presentation.pauseType == PauseType.BREATHING_HAPTIC
                        ) {
                            if (secondsLeft == exhaleSwitchSec) {
                                tvBreathingStatus.text = "Breathe out..."
                                if (presentation.pauseType == PauseType.BREATHING_HAPTIC) {
                                    pulseHaptic(60L)
                                }
                            } else if (presentation.pauseType == PauseType.BREATHING_HAPTIC && secondsLeft % 2 == 0) {
                                pulseHaptic(22L)
                            }
                        }
                        mainHandler.postDelayed(this, 1_000L)
                    } else {
                        tvBreathingTimer.text = "0s"
                        if (presentation.pauseType == PauseType.CALM_COUNTDOWN ||
                            presentation.pauseType == PauseType.QUICK_RECALL
                        ) {
                            step1Container.visibility = View.GONE
                            step2Container.visibility = View.VISIBLE
                        }
                    }
                }
            }
            countdownRunnable = ticker
            mainHandler.postDelayed(ticker, 1_000L)

            if (presentation.pauseType == PauseType.BREATHING_CURTAIN ||
                presentation.pauseType == PauseType.BREATHING_HAPTIC
            ) {
                val animUp = ObjectAnimator.ofFloat(breathingCurtain, View.TRANSLATION_Y, screenHeight, 0f).apply {
                    duration = halfDurationMs
                    interpolator = DecelerateInterpolator()
                }
                val animDown = ObjectAnimator.ofFloat(breathingCurtain, View.TRANSLATION_Y, 0f, screenHeight).apply {
                    duration = (totalSeconds * 1_000L) - halfDurationMs
                    interpolator = DecelerateInterpolator()
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationStart(animation: Animator) {
                            tvBreathingStatus.text = "Breathe out..."
                        }
                    })
                }

                val sequence = AnimatorSet().apply {
                    playSequentially(animUp, animDown)
                    addListener(object : AnimatorListenerAdapter() {
                        private var cancelled = false

                        override fun onAnimationCancel(animation: Animator) {
                            cancelled = true
                        }

                        override fun onAnimationEnd(animation: Animator) {
                            if (!cancelled && isShowing && overlayView != null) {
                                step1Container.visibility = View.GONE
                                step2Container.visibility = View.VISIBLE
                            }
                        }
                    })
                }
                activeAnimator = sequence
                sequence.start()
            }
        }

        return true
    }

    private fun resolvePresentation(
        targetPackage: String,
        config: ShieldConfig,
        dailyOpenCount: Int,
        activeProfile: FocusModeProfile?,
        isStudyContext: Boolean,
        isBedtimeContext: Boolean,
        isLowDopamineMode: Boolean = false
    ): ResolvedBlockPresentation {
        var palette = config.activeBlockPalette()
        var iconKey = config.blockIconKey
        var headline = config.blockHeadline.ifBlank { "Let's get things done!" }
        var pauseType = config.activePauseType()
        var pauseDuration = activeProfile?.pauseDurationSec ?: config.pauseDurationSeconds
        var forceChallenge = false
        var notice: String? = null

        // Random Appearance (Anti-Habituation)
        if (config.randomizedPauseMode) {
            palette = BLOCK_SCREEN_PALETTES.random()
            iconKey = BLOCK_SCREEN_ICONS.random().key
            headline = ANTI_AUTOPILOT_HEADLINES.random()
        }

        // Per-App Custom Block Screen override
        val appOverride = config.perAppStyles[targetPackage]
        if (appOverride != null) {
            if (appOverride.paletteId.isNotBlank()) {
                BLOCK_SCREEN_PALETTES.firstOrNull { it.id == appOverride.paletteId }?.let { palette = it }
            }
            if (appOverride.iconKey.isNotBlank()) {
                iconKey = appOverride.iconKey
            }
            if (appOverride.headline.isNotBlank()) {
                headline = appOverride.headline
            }
            if (appOverride.pauseTypeId.isNotBlank()) {
                pauseType = PauseType.fromId(appOverride.pauseTypeId)
            }
        }

        // Auto Night / Study Block Context Styling
        if (config.autoContextStylingEnabled) {
            when {
                isBedtimeContext -> {
                    palette = BEDTIME_DARK_PALETTE
                    iconKey = "bedtime_moon"
                    headline = "Sleep protects your memory."
                    notice = "AUTO NIGHT MODE \u2022 BEDTIME GUARD"
                }
                isStudyContext -> {
                    BLOCK_SCREEN_PALETTES.firstOrNull { it.id == "sky_navy" }?.let { palette = it }
                    if (appOverride?.headline.isNullOrBlank()) {
                        headline = "Study block active \u2014 stay locked in!"
                    }
                    notice = "AUTO STUDY MODE \u2022 SCHEDULED STUDY"
                }
            }
        }

        // Escalating Friction Mode (Gets stricter each open today)
        if (config.escalatingFrictionEnabled) {
            when {
                dailyOpenCount >= 5 -> {
                    BLOCK_SCREEN_PALETTES.firstOrNull { it.id == "coral_crimson" }?.let { palette = it }
                    pauseDuration = maxOf(pauseDuration, 25)
                    forceChallenge = true
                    notice = "ESCALATING FRICTION \u2022 OPEN #$dailyOpenCount (STRICT GATE)"
                }
                dailyOpenCount >= 3 -> {
                    BLOCK_SCREEN_PALETTES.firstOrNull { it.id == "coral_crimson" }?.let { palette = it }
                    pauseDuration = maxOf(pauseDuration, 15)
                    notice = "ESCALATING FRICTION \u2022 OPEN #$dailyOpenCount TODAY"
                }
            }
        }

        // Low-Dopamine Bedtime / No-Screen Hour Amber Dimmer override
        if (isLowDopamineMode) {
            palette = LOW_DOPAMINE_AMBER_PALETTE
            notice = notice?.let { "$it \u2022 AMBER DIMMER" } ?: "LOW-DOPAMINE AMBER DIMMER ACTIVE"
        }

        val symbol = when (iconKey) {
            "bedtime_moon" -> "\uD83C\uDF19"
            else -> BLOCK_SCREEN_ICONS.firstOrNull { it.key == iconKey }?.symbol ?: "\uD83D\uDE80"
        }

        return ResolvedBlockPresentation(
            palette = palette,
            iconSymbol = symbol,
            headline = headline,
            pauseType = pauseType,
            pauseDurationSec = pauseDuration.coerceIn(5, 30),
            forceChallenge = forceChallenge,
            noticeBadge = notice
        )
    }

    private fun pulseHaptic(durationMs: Long) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun dismiss() {
        countdownRunnable?.let { mainHandler.removeCallbacks(it) }
        countdownRunnable = null
        challengeAdvanceRunnable?.let { mainHandler.removeCallbacks(it) }
        challengeAdvanceRunnable = null

        holdAnimator?.cancel()
        holdAnimator = null

        activeAnimator?.let { anim ->
            anim.removeAllListeners()
            anim.cancel()
        }
        activeAnimator = null

        val view = overlayView
        overlayView = null
        isShowing = false

        if (view != null) {
            runCatching {
                view.findViewById<ImageView>(R.id.iv_overlay_background)?.setImageDrawable(null)
            }
            runCatching {
                windowManager.removeViewImmediate(view)
            }
        }
    }

    companion object {
        const val DETOUR_TIMER = "TIMER"
        const val DETOUR_SCRATCH = "SCRATCH"
        const val DETOUR_BOOKMARKS = "SHIELD_SHORTCUTS"

        private val BEDTIME_DARK_PALETTE = BlockScreenPalette(
            id = "bedtime_oled",
            name = "Bedtime OLED",
            cardBgHex = 0xFF0F172AL,
            accentHex = 0xFF818CF8L,
            titleHex = 0xFFF8FAFC,
            buttonBgHex = 0xFF6366F1L,
            buttonTextHex = 0xFFFFFFFFL,
            darkSurface = true
        )

        private val LOW_DOPAMINE_AMBER_PALETTE = BlockScreenPalette(
            id = "low_dopamine_amber",
            name = "Low-Dopamine Amber",
            cardBgHex = 0xFF14100AL,
            accentHex = 0xFFF59E0BL,
            titleHex = 0xFFFDE68AL,
            buttonBgHex = 0xFFD97706L,
            buttonTextHex = 0xFF14100AL,
            darkSurface = true
        )

        private var previewController: PauseOverlayController? = null

        fun launchLivePreview(
            context: Context,
            config: ShieldConfig,
            preloadedBackground: Bitmap?,
            goalBadgeText: String? = "CBSE Boards \u2022 Streak 5d (4/6)",
            savedFlashcards: List<SavedFlashcard> = emptyList(),
            onDetourSelected: (String) -> Unit = {}
        ): Boolean {
            previewController?.dismiss()
            val controller = PauseOverlayController(context, useAccessibilityOverlay = false)
            previewController = controller
            return controller.show(
                targetPackage = "com.instagram.android",
                targetAppName = "Instagram (Preview)",
                todayUsedMinutes = 17,
                config = config,
                preloadedBackground = preloadedBackground,
                isPreview = true,
                goalBadgeText = goalBadgeText,
                dailyOpenCount = 1,
                savedFlashcards = savedFlashcards,
                activeProfile = config.resolveActiveFocusProfile(),
                onCloseApp = { previewController = null },
                onGrantAccess = { _, _ -> previewController = null },
                onDetourSelected = { dest ->
                    previewController = null
                    onDetourSelected(dest)
                }
            )
        }
    }
}
