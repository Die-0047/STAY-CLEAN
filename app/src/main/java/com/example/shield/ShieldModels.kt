package com.example.shield

import com.example.data.parseMinutes
import com.example.data.todayIsoDate
import java.util.Calendar
import java.util.Locale

enum class ShieldSubTab(val label: String) {
    FRICTION("Pause Gate"),
    BLOCKING("Iron Wall"),
    SHORTCUTS("Safe Portals"),
    USAGE("Screen Audit")
}

enum class InterventionMode {
    PAUSE_EXERCISE,
    REMINDER_NUDGE,
    FOCUS_BLOCK,
    LIMIT_REACHED,
    WEBSITE_BLOCK,
    SCHEDULE_BLOCK,
    WHITELIST_BLOCK,
    TAMPER_GUARD,
    TIME_WASTE_15M,
    TIME_WASTE_20M,
    ADULT_ACCOUNTABILITY_CALL
}

enum class PauseType(val id: String, val label: String, val subtitle: String) {
    BREATHING_CURTAIN(
        id = "breathing_curtain",
        label = "Breathing Curtain",
        subtitle = "Slow upward & downward curtain (inhale / exhale)"
    ),
    BREATHING_HAPTIC(
        id = "breathing_haptic",
        label = "Breathing + Haptic Pulse",
        subtitle = "Gentle vibration waves synced to your breath rhythm"
    ),
    CALM_COUNTDOWN(
        id = "calm_countdown",
        label = "Calm Countdown & Quote",
        subtitle = "Minimalist timer paired with a rotating discipline quote"
    ),
    QUICK_RECALL(
        id = "quick_recall",
        label = "Quick Recall Flashcard",
        subtitle = "Review a Weak-Topic or CBSE Class 10 flashcard during the pause"
    );

    companion object {
        fun fromId(raw: String?): PauseType =
            entries.firstOrNull { it.id == raw } ?: BREATHING_CURTAIN
    }
}

data class BlockScreenPalette(
    val id: String,
    val name: String,
    val cardBgHex: Long,
    val accentHex: Long,
    val titleHex: Long,
    val buttonBgHex: Long,
    val buttonTextHex: Long,
    val darkSurface: Boolean = false
)

val BLOCK_SCREEN_PALETTES = listOf(
    BlockScreenPalette(
        id = "mono_light",
        name = "Pure Minimal",
        cardBgHex = 0xFFF4F4F5L,
        accentHex = 0xFF18181BL,
        titleHex = 0xFF09090BL,
        buttonBgHex = 0xFF09090BL,
        buttonTextHex = 0xFFFFFFFFL
    ),
    BlockScreenPalette(
        id = "graphite",
        name = "Graphite",
        cardBgHex = 0xFF8E9096L,
        accentHex = 0xFF111318L,
        titleHex = 0xFF0B0D12L,
        buttonBgHex = 0xFF0B0D12L,
        buttonTextHex = 0xFFFFFFFFL
    ),
    BlockScreenPalette(
        id = "warm_sand",
        name = "Warm Sand",
        cardBgHex = 0xFFD2C7B0L,
        accentHex = 0xFF5A5243L,
        titleHex = 0xFF2B261EL,
        buttonBgHex = 0xFF2B261EL,
        buttonTextHex = 0xFFFDFBF7L
    ),
    BlockScreenPalette(
        id = "coral_crimson",
        name = "Coral Alert",
        cardBgHex = 0xFFE8A29EL,
        accentHex = 0xFF991B1BL,
        titleHex = 0xFF450A0AL,
        buttonBgHex = 0xFF7F1D1DL,
        buttonTextHex = 0xFFFFFFFFL
    ),
    BlockScreenPalette(
        id = "mint_teal",
        name = "Mint Calm",
        cardBgHex = 0xFFA8E6CFL,
        accentHex = 0xFF047857L,
        titleHex = 0xFF064E3BL,
        buttonBgHex = 0xFF064E3BL,
        buttonTextHex = 0xFFFFFFFFL
    ),
    BlockScreenPalette(
        id = "sky_navy",
        name = "Sky Focus",
        cardBgHex = 0xFF9EC5E8L,
        accentHex = 0xFF0C4A6EL,
        titleHex = 0xFF082F49L,
        buttonBgHex = 0xFF082F49L,
        buttonTextHex = 0xFFFFFFFFL
    ),
    BlockScreenPalette(
        id = "lavender_violet",
        name = "Lavender Zen",
        cardBgHex = 0xFFC8B0E8L,
        accentHex = 0xFF5B21B6L,
        titleHex = 0xFF2E1065L,
        buttonBgHex = 0xFF3B0764L,
        buttonTextHex = 0xFFFFFFFFL
    )
)

data class BlockScreenIconOption(
    val key: String,
    val label: String,
    val symbol: String
)

val BLOCK_SCREEN_ICONS = listOf(
    BlockScreenIconOption("meditation", "Calm", "\uD83E\uDDD8"),
    BlockScreenIconOption("growth", "Growth", "\uD83D\uDCC8"),
    BlockScreenIconOption("rocket", "Rocket", "\uD83D\uDE80"),
    BlockScreenIconOption("leaf", "Focus", "\uD83C\uDF3F"),
    BlockScreenIconOption("infinity", "Flow", "\u221E"),
    BlockScreenIconOption("heart", "Mindful", "\u2665"),
    BlockScreenIconOption("shield", "Guard", "\uD83D\uDEAB")
)

val ANTI_AUTOPILOT_HEADLINES = listOf(
    "Let's get things done!",
    "Don't get distracted easily!",
    "Future you is watching right now.",
    "5 seconds of discipline > 30 minutes of regret.",
    "Protect your attention like your board score depends on it.",
    "Autopilot steals hours. Choose deliberately."
)

data class PerAppBlockStyle(
    val packageName: String,
    val headline: String = "",
    val paletteId: String = "",
    val iconKey: String = "",
    val pauseTypeId: String = ""
)

enum class ProfileStrictness(val id: String, val label: String) {
    STANDARD("standard", "Mindful Pause"),
    CHALLENGE("challenge", "CBSE Challenge Gate"),
    STRICT_LOCK("strict_lock", "Strict Zero-Bypass");

    companion object {
        fun fromId(raw: String?): ProfileStrictness =
            entries.firstOrNull { it.id == raw } ?: STANDARD
    }
}

val DEFAULT_DISTRACTING_PACKAGES = setOf(
    "com.instagram.android",
    "com.google.android.youtube",
    "com.zhiliaoapp.musically",
    "com.ss.android.ugc.trill",
    "com.facebook.katana",
    "com.snapchat.android",
    "com.reddit.frontpage",
    "com.twitter.android",
    "com.x.android"
)

val DEFAULT_WHITELISTED_STUDY_PACKAGES = setOf(
    "com.google.android.calculator",
    "com.android.calculator2",
    "com.sec.android.app.popupcalculator",
    "com.google.android.keep",
    "com.google.android.apps.docs",
    "com.google.android.deskclock",
    "com.android.deskclock",
    "com.sec.android.app.clockpackage"
)

data class FocusModeProfile(
    val id: String,
    val name: String,
    val description: String,
    val blockedPackages: Set<String> = DEFAULT_DISTRACTING_PACKAGES,
    val allowedStudyPackages: Set<String> = emptySet(),
    val pauseDurationSec: Int = 10,
    val strictnessId: String = ProfileStrictness.STANDARD.id,
    val autoScheduleEnabled: Boolean = false,
    val startHHmm: String = "16:00",
    val endHHmm: String = "18:00",
    val builtIn: Boolean = false
) {
    fun strictness(): ProfileStrictness = ProfileStrictness.fromId(strictnessId)
}

val DEFAULT_FOCUS_PROFILES = listOf(
    FocusModeProfile(
        id = "prof_study",
        name = "Study Mode",
        description = "Blocks social & gaming apps with 10s mindful pause + CBSE Challenge.",
        blockedPackages = DEFAULT_DISTRACTING_PACKAGES,
        allowedStudyPackages = setOf("com.google.android.calculator"),
        pauseDurationSec = 10,
        strictnessId = ProfileStrictness.CHALLENGE.id,
        autoScheduleEnabled = false,
        startHHmm = "16:00",
        endHHmm = "18:00",
        builtIn = true
    ),
    FocusModeProfile(
        id = "prof_exam_crunch",
        name = "Board Exam Crunch",
        description = "Strict zero-bypass lock on all distractions during deep NCERT/PYQ sprints.",
        blockedPackages = DEFAULT_DISTRACTING_PACKAGES,
        allowedStudyPackages = emptySet(),
        pauseDurationSec = 15,
        strictnessId = ProfileStrictness.STRICT_LOCK.id,
        autoScheduleEnabled = false,
        startHHmm = "19:00",
        endHHmm = "21:30",
        builtIn = true
    ),
    FocusModeProfile(
        id = "prof_morning",
        name = "Morning Routine",
        description = "Protects your first 2 hours after waking from doomscrolling.",
        blockedPackages = DEFAULT_DISTRACTING_PACKAGES,
        allowedStudyPackages = emptySet(),
        pauseDurationSec = 10,
        strictnessId = ProfileStrictness.STANDARD.id,
        autoScheduleEnabled = false,
        startHHmm = "06:00",
        endHHmm = "08:00",
        builtIn = true
    ),
    FocusModeProfile(
        id = "prof_sleep",
        name = "Sleep Wind-Down",
        description = "Ultra-dark strict guard to protect your Sleep Before 11 PM streak.",
        blockedPackages = DEFAULT_DISTRACTING_PACKAGES,
        allowedStudyPackages = emptySet(),
        pauseDurationSec = 20,
        strictnessId = ProfileStrictness.STRICT_LOCK.id,
        autoScheduleEnabled = false,
        startHHmm = "22:30",
        endHHmm = "06:00",
        builtIn = true
    )
)

data class CustomBlockingSchedule(
    val id: String,
    val name: String,
    val startTime: String, // "HH:mm"
    val endTime: String,   // "HH:mm"
    val daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7), // Calendar.SUNDAY (1) .. SATURDAY (7)
    val packages: Set<String> = emptySet(),
    val enabled: Boolean = true
)

data class ShortcutItem(
    val id: String,
    val title: String,
    val packageName: String? = null,
    val url: String? = null
)

data class BookmarkItem(
    val id: String,
    val title: String,
    val url: String,
    val category: String = "Study"
)

data class IntentionEntry(
    val id: String,
    val appName: String,
    val packageName: String,
    val purpose: String,
    val allowedMinutes: Int,
    val timestampMs: Long
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

data class AppUsageSummary(
    val packageName: String,
    val appName: String,
    val usedMinutesToday: Int,
    val limitMinutes: Int? = null
)

data class SilencedNotificationEntry(
    val packageName: String,
    val appName: String,
    val count: Int,
    val lastTimestampMs: Long
)

data class ShieldPermissionStatus(
    val overlayEnabled: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val notificationListenerEnabled: Boolean = false,
    val cameraGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val vpnConsentGranted: Boolean = false,
    val dnsSafeSearchVpnRunning: Boolean = false
)

data class ShieldConfig(
    // Mindful Friction & Block Screen Studio
    val pauseEnabled: Boolean = true,
    val pauseDurationSeconds: Int = 10,
    val pauseTypeId: String = PauseType.BREATHING_CURTAIN.id,
    val blockPaletteId: String = "graphite",
    val blockIconKey: String = "rocket",
    val blockHeadline: String = "Let's get things done!",
    val showGoalCountdownBadge: Boolean = true,
    val escalatingFrictionEnabled: Boolean = true,
    val holdToContinueEnabled: Boolean = false,
    val autoContextStylingEnabled: Boolean = true,
    val floatingRealityPillEnabled: Boolean = true,
    val perAppStyles: Map<String, PerAppBlockStyle> = emptyMap(),

    val allowedSessionMinutes: Int = 5,
    val randomizedPauseMode: Boolean = false,
    val intentionsEnabled: Boolean = true,
    val periodicReminderEnabled: Boolean = true,
    val autoBlockWithStudyAndTimer: Boolean = true,
    val strictStudyLockEnabled: Boolean = false,
    val studyChallengeEnabled: Boolean = true,
    val studyChallengeSubject: String = "ALL",
    val bedtimeLockEnabled: Boolean = true,
    val bedtimeStartHHmm: String = "22:30",
    val bedtimeEndHHmm: String = "06:00",
    val dopamineDetourEnabled: Boolean = true,
    val guardedAppPackages: Set<String> = DEFAULT_DISTRACTING_PACKAGES,
    val overlayBackgroundMode: String = OverlayBackgroundStore.MODE_DEFAULT_MINT,
    val customOverlayImageVersion: Long = 0L,
    val customIntentions: List<String> = DEFAULT_CUSTOM_INTENTIONS,

    // Focus Mode Profiles
    val focusProfiles: List<FocusModeProfile> = DEFAULT_FOCUS_PROFILES,
    val activeFocusProfileId: String? = null,

    // Blocking & Limits
    val blockYoutubeShorts: Boolean = true,
    val blockInstagramReels: Boolean = true,
    val blockFacebookReels: Boolean = true,
    val blockSnapchatSpotlight: Boolean = true,
    val appDailyLimits: Map<String, Int> = emptyMap(),
    val blockedWebsites: List<String> = DEFAULT_BLOCKED_WEBSITES,
    val blockedBrowserKeywords: List<String> = DEFAULT_BLOCKED_KEYWORDS,
    val permanentAdultBlockEnabled: Boolean = false,
    val permanentBlockedWebsites: Set<String> = emptySet(),
    val permanentBlockedKeywords: Set<String> = emptySet(),
    val masterAppDisabled: Boolean = false,
    val masterOffReason: String = "",
    val masterOffTimestampMs: Long = 0L,
    val customSchedules: List<CustomBlockingSchedule> = DEFAULT_BLOCKING_SCHEDULES,
    val scheduleEndingAlertsEnabled: Boolean = true,

    // Manual Focus Session
    val manualFocusSessionEndMs: Long = 0L,
    val manualFocusSessionLabel: String = "Focus Session",
    val manualFocusSessionPackages: Set<String> = emptySet(),

    // Intentional Alternatives
    val shortcuts: List<ShortcutItem> = DEFAULT_SHORTCUTS,
    val bookmarks: List<BookmarkItem> = DEFAULT_BOOKMARKS,

    // Shield 2.0: Whitelist-Only Sanctuary, Settings Tamper Guard, Split-Screen Guard & Notification Silencer
    val whitelistOnlyEnabled: Boolean = false,
    val whitelistAutoWithFocus: Boolean = false,
    val whitelistedAppPackages: Set<String> = DEFAULT_WHITELISTED_STUDY_PACKAGES,
    val settingsTamperGuardEnabled: Boolean = true,
    val splitScreenGuardEnabled: Boolean = true,
    val silenceNotificationsDuringFocus: Boolean = true,
    val silencedNotificationsToday: Int = 0,
    val silencedDigest: List<SilencedNotificationEntry> = emptyList(),

    // Local-Only On-Device Counters & Log
    val statsDateIso: String = todayIsoDate(),
    val pausesTriggeredToday: Int = 0,
    val distractionsBlockedToday: Int = 0,
    val reelsBlockedToday: Int = 0,
    val weeklyDistractionsBlocked: Int = 0,
    val weeklyReelsBlocked: Int = 0,
    val weeklyPausesCompleted: Int = 0,
    val weeklyChallengesSolved: Int = 0,
    val recentIntentions: List<IntentionEntry> = emptyList()
) {
    fun isManualFocusActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        manualFocusSessionEndMs > nowMs

    fun isWhitelistActiveNow(
        sync: ShieldSyncSnapshot,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (whitelistOnlyEnabled) return true
        if (whitelistAutoWithFocus && (isManualFocusActive(nowMs) || sync.isAutoBlockEngaged(nowMs))) {
            return true
        }
        return false
    }

    fun isTamperProtectionArmed(
        sync: ShieldSyncSnapshot,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!settingsTamperGuardEnabled) return false
        val profileStrict = resolveActiveFocusProfile()?.strictness() == ProfileStrictness.STRICT_LOCK
        return strictStudyLockEnabled ||
            isManualFocusActive(nowMs) ||
            isWhitelistActiveNow(sync, nowMs) ||
            profileStrict ||
            (autoBlockWithStudyAndTimer && sync.isAutoBlockEngaged(nowMs)) ||
            isBedtimeLockActiveNow(this)
    }

    fun isNotificationSilencingActiveNow(
        sync: ShieldSyncSnapshot,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!silenceNotificationsDuringFocus) return false
        val profileStrict = resolveActiveFocusProfile()?.strictness() == ProfileStrictness.STRICT_LOCK
        return isManualFocusActive(nowMs) ||
            isWhitelistActiveNow(sync, nowMs) ||
            profileStrict ||
            (autoBlockWithStudyAndTimer && sync.isAutoBlockEngaged(nowMs)) ||
            isBedtimeLockActiveNow(this)
    }

    fun estimatedWeeklyMinutesSaved(): Int =
        (weeklyDistractionsBlocked * 8) + (weeklyReelsBlocked * 4) + (weeklyChallengesSolved * 3)

    fun activeBlockPalette(): BlockScreenPalette =
        BLOCK_SCREEN_PALETTES.firstOrNull { it.id == blockPaletteId } ?: BLOCK_SCREEN_PALETTES[1]

    fun activePauseType(): PauseType = PauseType.fromId(pauseTypeId)

    fun resolveActiveFocusProfile(now: Calendar = Calendar.getInstance()): FocusModeProfile? {
        if (!activeFocusProfileId.isNullOrBlank()) {
            focusProfiles.firstOrNull { it.id == activeFocusProfileId }?.let { return it }
        }
        return focusProfiles.firstOrNull { it.autoScheduleEnabled && isProfileTimeWindowActive(it, now) }
    }
}

fun isProfileTimeWindowActive(
    profile: FocusModeProfile,
    now: Calendar = Calendar.getInstance()
): Boolean {
    val nowMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    val startMin = parseMinutes(profile.startHHmm)
    val endMin = parseMinutes(profile.endHHmm)
    return if (startMin <= endMin) {
        nowMins in startMin until endMin
    } else {
        nowMins >= startMin || nowMins < endMin
    }
}

data class RandomizedPausePalette(
    val name: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val quote: String,
    val iconKey: String
)

val RANDOMIZED_PAUSE_PALETTES = listOf(
    RandomizedPausePalette(
        name = "Cyan Focus",
        primaryHex = 0xFF22D3EE,
        secondaryHex = 0xFF0284C7,
        quote = "Take one slow breath. Does this tap move you closer to your goal?",
        iconKey = "spa"
    ),
    RandomizedPausePalette(
        name = "Amber Dawn",
        primaryHex = 0xFFFBBF24,
        secondaryHex = 0xFFD97706,
        quote = "Autopilot steals hours. Deliberate choice builds momentum.",
        iconKey = "bolt"
    ),
    RandomizedPausePalette(
        name = "Emerald Calm",
        primaryHex = 0xFF34D399,
        secondaryHex = 0xFF059669,
        quote = "You already have everything you need to finish today's targets.",
        iconKey = "eco"
    ),
    RandomizedPausePalette(
        name = "Rose Resolve",
        primaryHex = 0xFFFB7185,
        secondaryHex = 0xFFE11D48,
        quote = "Five seconds of discipline beats thirty minutes of regret.",
        iconKey = "shield"
    ),
    RandomizedPausePalette(
        name = "Cosmic Violet",
        primaryHex = 0xFFA78BFA,
        secondaryHex = 0xFF7C3AED,
        quote = "Protect your attention like your exam score depends on it.",
        iconKey = "auto_awesome"
    )
)

val DEFAULT_BLOCKED_WEBSITES = listOf(
    "instagram.com",
    "youtube.com/shorts",
    "reddit.com",
    "x.com"
)

val DEFAULT_BLOCKED_KEYWORDS = listOf(
    "reels",
    "shorts",
    "memes"
)

val DEFAULT_BLOCKING_SCHEDULES = listOf(
    CustomBlockingSchedule(
        id = "sched_night_winddown",
        name = "Late-Night Sleep Guard",
        startTime = "22:30",
        endTime = "06:30",
        daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7),
        packages = DEFAULT_DISTRACTING_PACKAGES,
        enabled = false
    )
)

val DEFAULT_SHORTCUTS = listOf(
    ShortcutItem(
        id = "sc_ncert",
        title = "NCERT Textbooks",
        url = "https://ncert.nic.in/textbook.php"
    ),
    ShortcutItem(
        id = "sc_khan",
        title = "Khan Academy",
        url = "https://www.khanacademy.org/"
    )
)

val DEFAULT_BOOKMARKS = listOf(
    BookmarkItem(
        id = "bm_ncert",
        title = "NCERT Official Textbooks & PDFs",
        url = "https://ncert.nic.in/textbook.php",
        category = "Study"
    ),
    BookmarkItem(
        id = "bm_khan",
        title = "Khan Academy Science & Math",
        url = "https://www.khanacademy.org/",
        category = "Revision"
    ),
    BookmarkItem(
        id = "bm_wikipedia",
        title = "Wikipedia Reference Hub",
        url = "https://en.wikipedia.org/",
        category = "Reference"
    ),
    BookmarkItem(
        id = "bm_desmos",
        title = "Desmos Graphing Calculator",
        url = "https://www.desmos.com/calculator",
        category = "Tools"
    )
)

val DEFAULT_CUSTOM_INTENTIONS = listOf(
    "Reply to an important message",
    "Look up a study topic",
    "Check class or exam update",
    "Intentional 5-minute break"
)

val QUICK_INTENTION_CHIPS = DEFAULT_CUSTOM_INTENTIONS

fun normalizeWebsiteRule(raw: String): String {
    return raw.trim()
        .lowercase(Locale.US)
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .trimEnd('/')
}

fun matchesWebsiteRule(observedUrl: String, rule: String): Boolean {
    val cleanRule = normalizeWebsiteRule(rule)
    if (cleanRule.isBlank()) return false
    val cleanObserved = normalizeWebsiteRule(observedUrl)
    if (cleanObserved.isBlank()) return false

    return if (cleanRule.contains("/")) {
        cleanObserved == cleanRule ||
            cleanObserved.startsWith("$cleanRule/") ||
            cleanObserved.startsWith("$cleanRule?") ||
            cleanObserved.contains(cleanRule)
    } else {
        val observedHost = cleanObserved.substringBefore("/").substringBefore("?").substringBefore(":")
        observedHost == cleanRule || observedHost.endsWith(".$cleanRule")
    }
}

fun matchesBrowserKeyword(observedText: String, keyword: String): Boolean {
    val cleanKw = keyword.trim().lowercase(Locale.US)
    if (cleanKw.length < 2) return false
    val cleanText = observedText.trim().lowercase(Locale.US)
    if (cleanText.isBlank()) return false
    return cleanText.contains(cleanKw)
}

val ADULT_TRIGGER_INPUTS = setOf(
    "adult", "adults", "adult content", "adult sites", "18+", "nsfw", "porn", "xxx"
)

val ADULT_BLOCK_DOMAINS = listOf(
    "pornhub.com",
    "xvideos.com",
    "xnxx.com",
    "xhamster.com",
    "redtube.com",
    "youporn.com",
    "spankbang.com",
    "eporner.com",
    "txxx.com",
    "tube8.com",
    "brazzers.com",
    "onlyfans.com",
    "chaturbate.com",
    "stripchat.com",
    "bongacams.com",
    "cam4.com",
    "livejasmin.com",
    "rule34.xxx",
    "nhentai.net",
    "hanime.tv",
    "hentaihaven.xxx",
    "erome.com",
    "fapello.com",
    "beeg.com",
    "tnaflix.com",
    "drtuber.com",
    "ixxx.com",
    "hqporner.com",
    "sxyprn.com",
    "porntrex.com",
    "missav.com"
)

val ADULT_BLOCK_KEYWORDS = listOf(
    "porn",
    "porno",
    "pornhub",
    "xvideos",
    "xnxx",
    "xhamster",
    "redtube",
    "youporn",
    "hentai",
    "rule34",
    "onlyfans",
    "chaturbate",
    "stripchat",
    "nsfw",
    "xxx",
    "brazzers",
    "spankbang",
    "eporner",
    "nhentai",
    "sex video",
    "adult video",
    "adult site",
    "nude pics",
    "18+ video"
)

fun matchesAdultContent(observedText: String): String? {
    val clean = observedText.trim().lowercase(Locale.US)
    if (clean.isBlank()) return null
    val matchedDomain = ADULT_BLOCK_DOMAINS.firstOrNull { domain ->
        matchesWebsiteRule(clean, domain) || clean.contains(domain)
    }
    if (matchedDomain != null) return "Adult Site ($matchedDomain)"
    val matchedKw = ADULT_BLOCK_KEYWORDS.firstOrNull { kw ->
        clean.contains(kw)
    }
    if (matchedKw != null) return "Adult Content Shield"
    return null
}

fun isAdultTriggerTerm(rawInput: String): Boolean {
    val clean = rawInput.trim().lowercase(Locale.US)
    return clean in ADULT_TRIGGER_INPUTS || clean.contains("adult") || clean.contains("porn") || clean == "xxx" || clean == "nsfw"
}

fun isScheduleActiveNow(
    schedule: CustomBlockingSchedule,
    now: Calendar = Calendar.getInstance()
): Boolean {
    if (!schedule.enabled) return false
    val dayOfWeek = now.get(Calendar.DAY_OF_WEEK)
    if (schedule.daysOfWeek.isNotEmpty() && dayOfWeek !in schedule.daysOfWeek) return false

    val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    val startMin = parseMinutes(schedule.startTime)
    val endMin = parseMinutes(schedule.endTime)

    return if (startMin <= endMin) {
        nowMinutes in startMin until endMin
    } else {
        nowMinutes >= startMin || nowMinutes < endMin
    }
}

fun minutesUntilScheduleEnds(
    schedule: CustomBlockingSchedule,
    now: Calendar = Calendar.getInstance()
): Int? {
    if (!isScheduleActiveNow(schedule, now)) return null
    val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    val endMin = parseMinutes(schedule.endTime)
    return if (endMin >= nowMinutes) {
        endMin - nowMinutes
    } else {
        (24 * 60 - nowMinutes) + endMin
    }
}

fun formatMinutesReadable(minutes: Int): String {
    val safe = minutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

fun ensureHttpsUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    return when {
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.startsWith("http://", ignoreCase = true) -> trimmed
        else -> "https://$trimmed"
    }
}

fun isBedtimeLockActiveNow(
    config: ShieldConfig,
    now: Calendar = Calendar.getInstance()
): Boolean {
    if (!config.bedtimeLockEnabled) return false
    val nowMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    val startMin = parseMinutes(config.bedtimeStartHHmm)
    val endMin = parseMinutes(config.bedtimeEndHHmm)
    return if (startMin <= endMin) {
        nowMins in startMin until endMin
    } else {
        nowMins >= startMin || nowMins < endMin
    }
}

fun currentWeekKey(now: Calendar = Calendar.getInstance()): String =
    "${now.get(Calendar.YEAR)}-W${now.get(Calendar.WEEK_OF_YEAR)}"
