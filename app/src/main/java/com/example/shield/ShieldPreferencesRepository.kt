package com.example.shield

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.todayIsoDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.aspectShieldPrefs: DataStore<Preferences> by preferencesDataStore(
    name = "aspect_shield_local_prefs"
)

/**
 * Strictly on-device storage for Mindful Friction, Blocking & Limits,
 * Intentional Alternatives, and Local Usage/Intention counters.
 * Zero records from this store are ever uploaded to the cloud.
 */
class ShieldPreferencesRepository(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val PAUSE_ENABLED = booleanPreferencesKey("pause_enabled")
        val PAUSE_DURATION_SEC = intPreferencesKey("pause_duration_sec")
        val PAUSE_TYPE_ID = stringPreferencesKey("pause_type_id")
        val BLOCK_PALETTE_ID = stringPreferencesKey("block_palette_id")
        val BLOCK_ICON_KEY = stringPreferencesKey("block_icon_key")
        val BLOCK_HEADLINE = stringPreferencesKey("block_headline")
        val SHOW_GOAL_BADGE = booleanPreferencesKey("show_goal_countdown_badge")
        val ESCALATING_FRICTION = booleanPreferencesKey("escalating_friction_enabled")
        val HOLD_TO_CONTINUE = booleanPreferencesKey("hold_to_continue_enabled")
        val AUTO_CONTEXT_STYLING = booleanPreferencesKey("auto_context_styling_enabled")
        val FLOATING_REALITY_PILL = booleanPreferencesKey("floating_reality_pill_enabled")
        val PER_APP_STYLES_JSON = stringPreferencesKey("per_app_styles_json")
        val FOCUS_PROFILES_JSON = stringPreferencesKey("focus_profiles_json")
        val ACTIVE_FOCUS_PROFILE_ID = stringPreferencesKey("active_focus_profile_id")

        val ALLOWED_SESSION_MIN = intPreferencesKey("allowed_session_min")
        val RANDOMIZED_PAUSE = booleanPreferencesKey("randomized_pause_mode")
        val INTENTIONS_ENABLED = booleanPreferencesKey("intentions_enabled")
        val PERIODIC_REMINDER = booleanPreferencesKey("periodic_reminder_enabled")
        val AUTO_BLOCK_STUDY_TIMER = booleanPreferencesKey("auto_block_study_timer")
        val STRICT_STUDY_LOCK = booleanPreferencesKey("strict_study_lock_enabled")
        val STUDY_CHALLENGE_ENABLED = booleanPreferencesKey("study_challenge_enabled")
        val STUDY_CHALLENGE_SUBJECT = stringPreferencesKey("study_challenge_subject")
        val BEDTIME_LOCK_ENABLED = booleanPreferencesKey("bedtime_lock_enabled")
        val BEDTIME_START = stringPreferencesKey("bedtime_start_hhmm")
        val BEDTIME_END = stringPreferencesKey("bedtime_end_hhmm")
        val DOPAMINE_DETOUR_ENABLED = booleanPreferencesKey("dopamine_detour_enabled")
        val GUARDED_PACKAGES = stringSetPreferencesKey("guarded_app_packages")
        val GUARDED_INITIALIZED = booleanPreferencesKey("guarded_initialized")
        val OVERLAY_BG_MODE = stringPreferencesKey("overlay_bg_mode")
        val OVERLAY_BG_VERSION = longPreferencesKey("overlay_bg_version")
        val CUSTOM_INTENTIONS_JSON = stringPreferencesKey("custom_intentions_json")

        val BLOCK_YT_SHORTS = booleanPreferencesKey("block_yt_shorts")
        val BLOCK_IG_REELS = booleanPreferencesKey("block_ig_reels")
        val BLOCK_FB_REELS = booleanPreferencesKey("block_fb_reels")
        val BLOCK_SNAP_SPOTLIGHT = booleanPreferencesKey("block_snap_spotlight")
        val APP_LIMITS_JSON = stringPreferencesKey("app_limits_json")
        val BLOCKED_WEBSITES_JSON = stringPreferencesKey("blocked_websites_json")
        val BLOCKED_KEYWORDS_JSON = stringPreferencesKey("blocked_browser_keywords_json")
        val CUSTOM_SCHEDULES_JSON = stringPreferencesKey("custom_schedules_json")
        val SCHEDULE_ALERTS = booleanPreferencesKey("schedule_alerts_enabled")

        val MANUAL_FOCUS_END_MS = longPreferencesKey("manual_focus_end_ms")
        val MANUAL_FOCUS_LABEL = stringPreferencesKey("manual_focus_label")
        val MANUAL_FOCUS_PACKAGES = stringSetPreferencesKey("manual_focus_packages")

        val SHORTCUTS_JSON = stringPreferencesKey("shortcuts_json")
        val BOOKMARKS_JSON = stringPreferencesKey("bookmarks_json")

        val STATS_DATE_ISO = stringPreferencesKey("stats_date_iso")
        val PAUSES_TODAY = intPreferencesKey("pauses_today")
        val BLOCKED_TODAY = intPreferencesKey("blocked_today")
        val REELS_BLOCKED_TODAY = intPreferencesKey("reels_blocked_today")
        val WEEKLY_KEY = stringPreferencesKey("weekly_stats_key")
        val WEEKLY_BLOCKED = intPreferencesKey("weekly_blocked")
        val WEEKLY_REELS = intPreferencesKey("weekly_reels")
        val WEEKLY_PAUSES = intPreferencesKey("weekly_pauses")
        val WEEKLY_CHALLENGES = intPreferencesKey("weekly_challenges")
        val RECENT_INTENTIONS_JSON = stringPreferencesKey("recent_intentions_json")
    }

    val configFlow: Flow<ShieldConfig> = appContext.aspectShieldPrefs.data.map { prefs ->
        val today = todayIsoDate()
        val storedDate = prefs[Keys.STATS_DATE_ISO] ?: today
        val sameDay = storedDate == today
        val thisWeek = currentWeekKey()
        val sameWeek = (prefs[Keys.WEEKLY_KEY] ?: thisWeek) == thisWeek

        val guardedInitialized = prefs[Keys.GUARDED_INITIALIZED] ?: false
        val guardedPackages = if (guardedInitialized) {
            prefs[Keys.GUARDED_PACKAGES] ?: emptySet()
        } else {
            DEFAULT_DISTRACTING_PACKAGES
        }

        val websites = prefs[Keys.BLOCKED_WEBSITES_JSON]?.let { parseStringList(it) }
            ?: DEFAULT_BLOCKED_WEBSITES
        val keywords = prefs[Keys.BLOCKED_KEYWORDS_JSON]?.let { parseStringList(it) }
            ?: DEFAULT_BLOCKED_KEYWORDS
        val schedules = prefs[Keys.CUSTOM_SCHEDULES_JSON]?.let { parseSchedules(it) }
            ?: DEFAULT_BLOCKING_SCHEDULES
        val shortcuts = prefs[Keys.SHORTCUTS_JSON]?.let { parseShortcuts(it) }
            ?: DEFAULT_SHORTCUTS
        val bookmarks = prefs[Keys.BOOKMARKS_JSON]?.let { parseBookmarks(it) }
            ?: DEFAULT_BOOKMARKS
        val appLimits = prefs[Keys.APP_LIMITS_JSON]?.let { parseIntMap(it) } ?: emptyMap()
        val intentions = prefs[Keys.RECENT_INTENTIONS_JSON]?.let { parseIntentions(it) } ?: emptyList()
        val customIntentions = prefs[Keys.CUSTOM_INTENTIONS_JSON]?.let { parseStringList(it) }
            ?: DEFAULT_CUSTOM_INTENTIONS
        val perAppStyles = prefs[Keys.PER_APP_STYLES_JSON]?.let { parsePerAppStyles(it) } ?: emptyMap()
        val focusProfiles = prefs[Keys.FOCUS_PROFILES_JSON]?.let { parseFocusProfiles(it) }
            ?.takeIf { it.isNotEmpty() } ?: DEFAULT_FOCUS_PROFILES
        val activeProfileId = prefs[Keys.ACTIVE_FOCUS_PROFILE_ID]?.takeIf { it.isNotBlank() }

        ShieldConfig(
            pauseEnabled = prefs[Keys.PAUSE_ENABLED] ?: true,
            pauseDurationSeconds = (prefs[Keys.PAUSE_DURATION_SEC] ?: 10).coerceIn(5, 30),
            pauseTypeId = prefs[Keys.PAUSE_TYPE_ID] ?: PauseType.BREATHING_CURTAIN.id,
            blockPaletteId = prefs[Keys.BLOCK_PALETTE_ID] ?: "graphite",
            blockIconKey = prefs[Keys.BLOCK_ICON_KEY] ?: "rocket",
            blockHeadline = prefs[Keys.BLOCK_HEADLINE]?.takeIf { it.isNotBlank() } ?: "Let's get things done!",
            showGoalCountdownBadge = prefs[Keys.SHOW_GOAL_BADGE] ?: true,
            escalatingFrictionEnabled = prefs[Keys.ESCALATING_FRICTION] ?: true,
            holdToContinueEnabled = prefs[Keys.HOLD_TO_CONTINUE] ?: false,
            autoContextStylingEnabled = prefs[Keys.AUTO_CONTEXT_STYLING] ?: true,
            floatingRealityPillEnabled = prefs[Keys.FLOATING_REALITY_PILL] ?: true,
            perAppStyles = perAppStyles,
            allowedSessionMinutes = (prefs[Keys.ALLOWED_SESSION_MIN] ?: 5).coerceIn(1, 30),
            randomizedPauseMode = prefs[Keys.RANDOMIZED_PAUSE] ?: false,
            intentionsEnabled = prefs[Keys.INTENTIONS_ENABLED] ?: true,
            periodicReminderEnabled = prefs[Keys.PERIODIC_REMINDER] ?: true,
            autoBlockWithStudyAndTimer = prefs[Keys.AUTO_BLOCK_STUDY_TIMER] ?: true,
            strictStudyLockEnabled = prefs[Keys.STRICT_STUDY_LOCK] ?: false,
            studyChallengeEnabled = prefs[Keys.STUDY_CHALLENGE_ENABLED] ?: true,
            studyChallengeSubject = prefs[Keys.STUDY_CHALLENGE_SUBJECT] ?: "ALL",
            bedtimeLockEnabled = prefs[Keys.BEDTIME_LOCK_ENABLED] ?: true,
            bedtimeStartHHmm = prefs[Keys.BEDTIME_START] ?: "22:30",
            bedtimeEndHHmm = prefs[Keys.BEDTIME_END] ?: "06:00",
            dopamineDetourEnabled = prefs[Keys.DOPAMINE_DETOUR_ENABLED] ?: true,
            guardedAppPackages = guardedPackages,
            overlayBackgroundMode = prefs[Keys.OVERLAY_BG_MODE] ?: OverlayBackgroundStore.MODE_DEFAULT_MINT,
            customOverlayImageVersion = prefs[Keys.OVERLAY_BG_VERSION] ?: 0L,
            customIntentions = customIntentions,
            focusProfiles = focusProfiles,
            activeFocusProfileId = activeProfileId,
            blockYoutubeShorts = prefs[Keys.BLOCK_YT_SHORTS] ?: true,
            blockInstagramReels = prefs[Keys.BLOCK_IG_REELS] ?: true,
            blockFacebookReels = prefs[Keys.BLOCK_FB_REELS] ?: true,
            blockSnapchatSpotlight = prefs[Keys.BLOCK_SNAP_SPOTLIGHT] ?: true,
            appDailyLimits = appLimits,
            blockedWebsites = websites,
            blockedBrowserKeywords = keywords,
            customSchedules = schedules,
            scheduleEndingAlertsEnabled = prefs[Keys.SCHEDULE_ALERTS] ?: true,
            manualFocusSessionEndMs = prefs[Keys.MANUAL_FOCUS_END_MS] ?: 0L,
            manualFocusSessionLabel = prefs[Keys.MANUAL_FOCUS_LABEL] ?: "Focus Session",
            manualFocusSessionPackages = prefs[Keys.MANUAL_FOCUS_PACKAGES] ?: emptySet(),
            shortcuts = shortcuts,
            bookmarks = bookmarks,
            statsDateIso = today,
            pausesTriggeredToday = if (sameDay) (prefs[Keys.PAUSES_TODAY] ?: 0) else 0,
            distractionsBlockedToday = if (sameDay) (prefs[Keys.BLOCKED_TODAY] ?: 0) else 0,
            reelsBlockedToday = if (sameDay) (prefs[Keys.REELS_BLOCKED_TODAY] ?: 0) else 0,
            weeklyDistractionsBlocked = if (sameWeek) (prefs[Keys.WEEKLY_BLOCKED] ?: 0) else 0,
            weeklyReelsBlocked = if (sameWeek) (prefs[Keys.WEEKLY_REELS] ?: 0) else 0,
            weeklyPausesCompleted = if (sameWeek) (prefs[Keys.WEEKLY_PAUSES] ?: 0) else 0,
            weeklyChallengesSolved = if (sameWeek) (prefs[Keys.WEEKLY_CHALLENGES] ?: 0) else 0,
            recentIntentions = intentions
        )
    }

    suspend fun getSnapshot(): ShieldConfig = configFlow.first()

    suspend fun setPauseEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.PAUSE_ENABLED] = enabled }
    }

    suspend fun setPauseDurationSeconds(seconds: Int) {
        appContext.aspectShieldPrefs.edit { it[Keys.PAUSE_DURATION_SEC] = seconds.coerceIn(5, 30) }
    }

    suspend fun setPauseType(pauseTypeId: String) {
        appContext.aspectShieldPrefs.edit { it[Keys.PAUSE_TYPE_ID] = PauseType.fromId(pauseTypeId).id }
    }

    suspend fun setBlockPalette(paletteId: String) {
        appContext.aspectShieldPrefs.edit { it[Keys.BLOCK_PALETTE_ID] = paletteId }
    }

    suspend fun setBlockIcon(iconKey: String) {
        appContext.aspectShieldPrefs.edit { it[Keys.BLOCK_ICON_KEY] = iconKey }
    }

    suspend fun setBlockHeadline(headline: String) {
        val clean = headline.trim().take(72).ifBlank { "Let's get things done!" }
        appContext.aspectShieldPrefs.edit { it[Keys.BLOCK_HEADLINE] = clean }
    }

    suspend fun setShowGoalCountdownBadge(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.SHOW_GOAL_BADGE] = enabled }
    }

    suspend fun setEscalatingFrictionEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.ESCALATING_FRICTION] = enabled }
    }

    suspend fun setHoldToContinueEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.HOLD_TO_CONTINUE] = enabled }
    }

    suspend fun setAutoContextStylingEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.AUTO_CONTEXT_STYLING] = enabled }
    }

    suspend fun setFloatingRealityPillEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.FLOATING_REALITY_PILL] = enabled }
    }

    suspend fun savePerAppStyle(style: PerAppBlockStyle) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val map = (prefs[Keys.PER_APP_STYLES_JSON]?.let { parsePerAppStyles(it) } ?: emptyMap()).toMutableMap()
            map[style.packageName] = style
            prefs[Keys.PER_APP_STYLES_JSON] = encodePerAppStyles(map)
        }
    }

    suspend fun removePerAppStyle(packageName: String) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val map = (prefs[Keys.PER_APP_STYLES_JSON]?.let { parsePerAppStyles(it) } ?: emptyMap()).toMutableMap()
            map.remove(packageName)
            prefs[Keys.PER_APP_STYLES_JSON] = encodePerAppStyles(map)
        }
    }

    suspend fun setActiveFocusProfile(profileId: String?) {
        appContext.aspectShieldPrefs.edit { prefs ->
            if (profileId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_FOCUS_PROFILE_ID)
            } else {
                prefs[Keys.ACTIVE_FOCUS_PROFILE_ID] = profileId
            }
        }
    }

    suspend fun saveFocusProfile(profile: FocusModeProfile) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.FOCUS_PROFILES_JSON]?.let { parseFocusProfiles(it) }
                ?.takeIf { it.isNotEmpty() } ?: DEFAULT_FOCUS_PROFILES).toMutableList()
            val idx = list.indexOfFirst { it.id == profile.id }
            if (idx >= 0) list[idx] = profile else list.add(profile)
            prefs[Keys.FOCUS_PROFILES_JSON] = encodeFocusProfiles(list)
        }
    }

    suspend fun deleteFocusProfile(profileId: String) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.FOCUS_PROFILES_JSON]?.let { parseFocusProfiles(it) }
                ?.takeIf { it.isNotEmpty() } ?: DEFAULT_FOCUS_PROFILES).filterNot { it.id == profileId && !it.builtIn }
            prefs[Keys.FOCUS_PROFILES_JSON] = encodeFocusProfiles(list)
            if (prefs[Keys.ACTIVE_FOCUS_PROFILE_ID] == profileId) {
                prefs.remove(Keys.ACTIVE_FOCUS_PROFILE_ID)
            }
        }
    }

    suspend fun addBlockedKeyword(rawKeyword: String) {
        val clean = rawKeyword.trim().lowercase()
        if (clean.length < 2) return
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.BLOCKED_KEYWORDS_JSON]?.let { parseStringList(it) }
                ?: DEFAULT_BLOCKED_KEYWORDS).toMutableList()
            if (list.none { it.equals(clean, ignoreCase = true) }) {
                list.add(clean)
            }
            prefs[Keys.BLOCKED_KEYWORDS_JSON] = encodeStringList(list)
        }
    }

    suspend fun removeBlockedKeyword(keyword: String) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.BLOCKED_KEYWORDS_JSON]?.let { parseStringList(it) }
                ?: DEFAULT_BLOCKED_KEYWORDS).filterNot { it.equals(keyword, ignoreCase = true) }
            prefs[Keys.BLOCKED_KEYWORDS_JSON] = encodeStringList(list)
        }
    }

    suspend fun setAllowedSessionMinutes(minutes: Int) {
        appContext.aspectShieldPrefs.edit { it[Keys.ALLOWED_SESSION_MIN] = minutes.coerceIn(1, 30) }
    }

    suspend fun setRandomizedPauseMode(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.RANDOMIZED_PAUSE] = enabled }
    }

    suspend fun setIntentionsEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.INTENTIONS_ENABLED] = enabled }
    }

    suspend fun setPeriodicReminderEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.PERIODIC_REMINDER] = enabled }
    }

    suspend fun setAutoBlockWithStudyAndTimer(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.AUTO_BLOCK_STUDY_TIMER] = enabled }
    }

    suspend fun setStrictStudyLockEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.STRICT_STUDY_LOCK] = enabled }
    }

    suspend fun setStudyChallengeEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.STUDY_CHALLENGE_ENABLED] = enabled }
    }

    suspend fun setStudyChallengeSubject(subject: String) {
        appContext.aspectShieldPrefs.edit { it[Keys.STUDY_CHALLENGE_SUBJECT] = subject }
    }

    suspend fun setBedtimeLockEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.BEDTIME_LOCK_ENABLED] = enabled }
    }

    suspend fun setBedtimeWindow(startHHmm: String, endHHmm: String) {
        appContext.aspectShieldPrefs.edit {
            it[Keys.BEDTIME_START] = startHHmm
            it[Keys.BEDTIME_END] = endHHmm
        }
    }

    suspend fun setDopamineDetourEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.DOPAMINE_DETOUR_ENABLED] = enabled }
    }

    suspend fun toggleGuardedPackage(packageName: String) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val initialized = prefs[Keys.GUARDED_INITIALIZED] ?: false
            val current = (if (initialized) prefs[Keys.GUARDED_PACKAGES] else DEFAULT_DISTRACTING_PACKAGES)
                ?.toMutableSet() ?: mutableSetOf()
            if (packageName in current) current.remove(packageName) else current.add(packageName)
            prefs[Keys.GUARDED_INITIALIZED] = true
            prefs[Keys.GUARDED_PACKAGES] = current
        }
    }

    suspend fun setOverlayBackgroundMode(mode: String, bumpVersion: Boolean = false) {
        appContext.aspectShieldPrefs.edit { prefs ->
            prefs[Keys.OVERLAY_BG_MODE] = mode
            if (bumpVersion) {
                prefs[Keys.OVERLAY_BG_VERSION] = System.currentTimeMillis()
            }
        }
    }

    suspend fun addCustomIntention(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.CUSTOM_INTENTIONS_JSON]?.let { parseStringList(it) }
                ?: DEFAULT_CUSTOM_INTENTIONS).toMutableList()
            if (list.none { it.equals(clean, ignoreCase = true) }) {
                list.add(clean)
            }
            prefs[Keys.CUSTOM_INTENTIONS_JSON] = encodeStringList(list)
        }
    }

    suspend fun removeCustomIntention(text: String) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.CUSTOM_INTENTIONS_JSON]?.let { parseStringList(it) }
                ?: DEFAULT_CUSTOM_INTENTIONS).filterNot { it == text }
            prefs[Keys.CUSTOM_INTENTIONS_JSON] = encodeStringList(list)
        }
    }

    suspend fun setShortsBlocking(
        youtubeShorts: Boolean? = null,
        instagramReels: Boolean? = null,
        facebookReels: Boolean? = null,
        snapchatSpotlight: Boolean? = null
    ) {
        appContext.aspectShieldPrefs.edit { prefs ->
            youtubeShorts?.let { prefs[Keys.BLOCK_YT_SHORTS] = it }
            instagramReels?.let { prefs[Keys.BLOCK_IG_REELS] = it }
            facebookReels?.let { prefs[Keys.BLOCK_FB_REELS] = it }
            snapchatSpotlight?.let { prefs[Keys.BLOCK_SNAP_SPOTLIGHT] = it }
        }
    }

    suspend fun setAppDailyLimit(packageName: String, limitMinutes: Int?) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val map = (prefs[Keys.APP_LIMITS_JSON]?.let { parseIntMap(it) } ?: emptyMap()).toMutableMap()
            if (limitMinutes == null || limitMinutes <= 0) {
                map.remove(packageName)
            } else {
                map[packageName] = limitMinutes.coerceIn(1, 600)
            }
            prefs[Keys.APP_LIMITS_JSON] = encodeIntMap(map)
        }
    }

    suspend fun addBlockedWebsite(rawDomain: String) {
        val clean = normalizeWebsiteRule(rawDomain)
        if (clean.isBlank()) return
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.BLOCKED_WEBSITES_JSON]?.let { parseStringList(it) }
                ?: DEFAULT_BLOCKED_WEBSITES).toMutableList()
            if (list.none { it.equals(clean, ignoreCase = true) }) {
                list.add(clean)
            }
            prefs[Keys.BLOCKED_WEBSITES_JSON] = encodeStringList(list)
        }
    }

    suspend fun removeBlockedWebsite(domain: String) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.BLOCKED_WEBSITES_JSON]?.let { parseStringList(it) }
                ?: DEFAULT_BLOCKED_WEBSITES).filterNot { it.equals(domain, ignoreCase = true) }
            prefs[Keys.BLOCKED_WEBSITES_JSON] = encodeStringList(list)
        }
    }

    suspend fun saveCustomSchedule(schedule: CustomBlockingSchedule) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.CUSTOM_SCHEDULES_JSON]?.let { parseSchedules(it) }
                ?: DEFAULT_BLOCKING_SCHEDULES).toMutableList()
            val idx = list.indexOfFirst { it.id == schedule.id }
            if (idx >= 0) list[idx] = schedule else list.add(schedule)
            prefs[Keys.CUSTOM_SCHEDULES_JSON] = encodeSchedules(list)
        }
    }

    suspend fun deleteCustomSchedule(scheduleId: String) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.CUSTOM_SCHEDULES_JSON]?.let { parseSchedules(it) }
                ?: DEFAULT_BLOCKING_SCHEDULES).filterNot { it.id == scheduleId }
            prefs[Keys.CUSTOM_SCHEDULES_JSON] = encodeSchedules(list)
        }
    }

    suspend fun setScheduleEndingAlertsEnabled(enabled: Boolean) {
        appContext.aspectShieldPrefs.edit { it[Keys.SCHEDULE_ALERTS] = enabled }
    }

    suspend fun startManualFocusSession(durationMinutes: Int, label: String, packages: Set<String>) {
        val endMs = System.currentTimeMillis() + durationMinutes.coerceIn(5, 360) * 60_000L
        appContext.aspectShieldPrefs.edit { prefs ->
            prefs[Keys.MANUAL_FOCUS_END_MS] = endMs
            prefs[Keys.MANUAL_FOCUS_LABEL] = label.trim().ifBlank { "Focus Session" }
            prefs[Keys.MANUAL_FOCUS_PACKAGES] = packages
        }
    }

    suspend fun stopManualFocusSession() {
        appContext.aspectShieldPrefs.edit { prefs ->
            prefs[Keys.MANUAL_FOCUS_END_MS] = 0L
        }
    }

    suspend fun addShortcut(title: String, packageName: String?, url: String?) {
        val cleanTitle = title.trim().ifBlank { return }
        val item = ShortcutItem(
            id = "sc_${UUID.randomUUID().toString().take(8)}",
            title = cleanTitle,
            packageName = packageName?.takeIf { it.isNotBlank() },
            url = url?.trim()?.takeIf { it.isNotBlank() }?.let { ensureHttpsUrl(it) }
        )
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.SHORTCUTS_JSON]?.let { parseShortcuts(it) }
                ?: DEFAULT_SHORTCUTS).toMutableList()
            list.add(item)
            prefs[Keys.SHORTCUTS_JSON] = encodeShortcuts(list)
        }
    }

    suspend fun removeShortcut(id: String) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.SHORTCUTS_JSON]?.let { parseShortcuts(it) }
                ?: DEFAULT_SHORTCUTS).filterNot { it.id == id }
            prefs[Keys.SHORTCUTS_JSON] = encodeShortcuts(list)
        }
    }

    suspend fun addBookmark(title: String, url: String, category: String) {
        val cleanTitle = title.trim().ifBlank { return }
        val cleanUrl = url.trim().ifBlank { return }
        val item = BookmarkItem(
            id = "bm_${UUID.randomUUID().toString().take(8)}",
            title = cleanTitle,
            url = ensureHttpsUrl(cleanUrl),
            category = category.trim().ifBlank { "Study" }
        )
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.BOOKMARKS_JSON]?.let { parseBookmarks(it) }
                ?: DEFAULT_BOOKMARKS).toMutableList()
            list.add(0, item)
            prefs[Keys.BOOKMARKS_JSON] = encodeBookmarks(list)
        }
    }

    suspend fun removeBookmark(id: String) {
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.BOOKMARKS_JSON]?.let { parseBookmarks(it) }
                ?: DEFAULT_BOOKMARKS).filterNot { it.id == id }
            prefs[Keys.BOOKMARKS_JSON] = encodeBookmarks(list)
        }
    }

    suspend fun recordPauseTriggered() {
        incrementTodayAndWeeklyCounter(Keys.PAUSES_TODAY, Keys.WEEKLY_PAUSES)
    }

    suspend fun recordDistractionBlocked() {
        incrementTodayAndWeeklyCounter(Keys.BLOCKED_TODAY, Keys.WEEKLY_BLOCKED)
    }

    suspend fun recordReelOrShortBlocked() {
        incrementTodayAndWeeklyCounter(Keys.REELS_BLOCKED_TODAY, Keys.WEEKLY_REELS)
    }

    suspend fun recordChallengeSolved() {
        val thisWeek = currentWeekKey()
        appContext.aspectShieldPrefs.edit { prefs ->
            if (prefs[Keys.WEEKLY_KEY] != thisWeek) {
                prefs[Keys.WEEKLY_KEY] = thisWeek
                prefs[Keys.WEEKLY_BLOCKED] = 0
                prefs[Keys.WEEKLY_REELS] = 0
                prefs[Keys.WEEKLY_PAUSES] = 0
                prefs[Keys.WEEKLY_CHALLENGES] = 0
            }
            prefs[Keys.WEEKLY_CHALLENGES] = (prefs[Keys.WEEKLY_CHALLENGES] ?: 0) + 1
        }
    }

    suspend fun recordIntention(appName: String, packageName: String, purpose: String, allowedMinutes: Int) {
        val cleanPurpose = purpose.trim().ifBlank { "Mindful check-in" }
        val entry = IntentionEntry(
            id = UUID.randomUUID().toString().take(8),
            appName = appName,
            packageName = packageName,
            purpose = cleanPurpose,
            allowedMinutes = allowedMinutes,
            timestampMs = System.currentTimeMillis()
        )
        appContext.aspectShieldPrefs.edit { prefs ->
            val list = (prefs[Keys.RECENT_INTENTIONS_JSON]?.let { parseIntentions(it) }
                ?: emptyList()).toMutableList()
            list.add(0, entry)
            prefs[Keys.RECENT_INTENTIONS_JSON] = encodeIntentions(list.take(25))
        }
    }

    suspend fun clearLocalHistory() {
        appContext.aspectShieldPrefs.edit { prefs ->
            prefs[Keys.STATS_DATE_ISO] = todayIsoDate()
            prefs[Keys.PAUSES_TODAY] = 0
            prefs[Keys.BLOCKED_TODAY] = 0
            prefs[Keys.REELS_BLOCKED_TODAY] = 0
            prefs[Keys.WEEKLY_KEY] = currentWeekKey()
            prefs[Keys.WEEKLY_BLOCKED] = 0
            prefs[Keys.WEEKLY_REELS] = 0
            prefs[Keys.WEEKLY_PAUSES] = 0
            prefs[Keys.WEEKLY_CHALLENGES] = 0
            prefs[Keys.RECENT_INTENTIONS_JSON] = "[]"
        }
    }

    private suspend fun incrementTodayAndWeeklyCounter(
        todayKey: Preferences.Key<Int>,
        weeklyKey: Preferences.Key<Int>
    ) {
        val today = todayIsoDate()
        val thisWeek = currentWeekKey()
        appContext.aspectShieldPrefs.edit { prefs ->
            if (prefs[Keys.STATS_DATE_ISO] != today) {
                prefs[Keys.STATS_DATE_ISO] = today
                prefs[Keys.PAUSES_TODAY] = 0
                prefs[Keys.BLOCKED_TODAY] = 0
                prefs[Keys.REELS_BLOCKED_TODAY] = 0
            }
            if (prefs[Keys.WEEKLY_KEY] != thisWeek) {
                prefs[Keys.WEEKLY_KEY] = thisWeek
                prefs[Keys.WEEKLY_BLOCKED] = 0
                prefs[Keys.WEEKLY_REELS] = 0
                prefs[Keys.WEEKLY_PAUSES] = 0
                prefs[Keys.WEEKLY_CHALLENGES] = 0
            }
            prefs[todayKey] = (prefs[todayKey] ?: 0) + 1
            prefs[weeklyKey] = (prefs[weeklyKey] ?: 0) + 1
        }
    }

    private fun parseStringList(json: String): List<String> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    private fun encodeStringList(list: List<String>): String =
        JSONArray().apply { list.forEach { put(it) } }.toString()

    private fun parseIntMap(json: String): Map<String, Int> = runCatching {
        val obj = JSONObject(json)
        val result = mutableMapOf<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optInt(k, 0)
            if (v > 0) result[k] = v
        }
        result
    }.getOrDefault(emptyMap())

    private fun encodeIntMap(map: Map<String, Int>): String =
        JSONObject().apply { map.forEach { (k, v) -> put(k, v) } }.toString()

    private fun parseSchedules(json: String): List<CustomBlockingSchedule> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { idx ->
            val o = arr.getJSONObject(idx)
            val daysArr = o.optJSONArray("days")
            val days = if (daysArr != null) {
                (0 until daysArr.length()).map { daysArr.optInt(it) }.toSet()
            } else {
                setOf(1, 2, 3, 4, 5, 6, 7)
            }
            val pkgArr = o.optJSONArray("packages")
            val pkgs = if (pkgArr != null) {
                (0 until pkgArr.length()).map { pkgArr.optString(it) }.filter { it.isNotBlank() }.toSet()
            } else {
                emptySet()
            }
            CustomBlockingSchedule(
                id = o.optString("id", "sched_$idx"),
                name = o.optString("name", "Schedule"),
                startTime = o.optString("start", "09:00"),
                endTime = o.optString("end", "12:00"),
                daysOfWeek = days,
                packages = pkgs,
                enabled = o.optBoolean("enabled", true)
            )
        }
    }.getOrDefault(emptyList())

    private fun encodeSchedules(list: List<CustomBlockingSchedule>): String {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("start", s.startTime)
                put("end", s.endTime)
                put("days", JSONArray().apply { s.daysOfWeek.forEach { put(it) } })
                put("packages", JSONArray().apply { s.packages.forEach { put(it) } })
                put("enabled", s.enabled)
            })
        }
        return arr.toString()
    }

    private fun parseShortcuts(json: String): List<ShortcutItem> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { idx ->
            val o = arr.getJSONObject(idx)
            ShortcutItem(
                id = o.optString("id", "sc_$idx"),
                title = o.optString("title", "Shortcut"),
                packageName = o.optString("pkg").takeIf { it.isNotBlank() },
                url = o.optString("url").takeIf { it.isNotBlank() }
            )
        }
    }.getOrDefault(emptyList())

    private fun encodeShortcuts(list: List<ShortcutItem>): String {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("title", s.title)
                put("pkg", s.packageName ?: "")
                put("url", s.url ?: "")
            })
        }
        return arr.toString()
    }

    private fun parseBookmarks(json: String): List<BookmarkItem> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { idx ->
            val o = arr.getJSONObject(idx)
            BookmarkItem(
                id = o.optString("id", "bm_$idx"),
                title = o.optString("title", "Bookmark"),
                url = o.optString("url", ""),
                category = o.optString("category", "Study")
            )
        }.filter { it.url.isNotBlank() }
    }.getOrDefault(emptyList())

    private fun encodeBookmarks(list: List<BookmarkItem>): String {
        val arr = JSONArray()
        list.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("title", b.title)
                put("url", b.url)
                put("category", b.category)
            })
        }
        return arr.toString()
    }

    private fun parseIntentions(json: String): List<IntentionEntry> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { idx ->
            val o = arr.getJSONObject(idx)
            IntentionEntry(
                id = o.optString("id", "int_$idx"),
                appName = o.optString("appName", "App"),
                packageName = o.optString("pkg", ""),
                purpose = o.optString("purpose", ""),
                allowedMinutes = o.optInt("allowedMin", 5),
                timestampMs = o.optLong("ts", 0L)
            )
        }
    }.getOrDefault(emptyList())

    private fun encodeIntentions(list: List<IntentionEntry>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("appName", item.appName)
                put("pkg", item.packageName)
                put("purpose", item.purpose)
                put("allowedMin", item.allowedMinutes)
                put("ts", item.timestampMs)
            })
        }
        return arr.toString()
    }

    private fun parsePerAppStyles(json: String): Map<String, PerAppBlockStyle> = runCatching {
        val arr = JSONArray(json)
        val map = mutableMapOf<String, PerAppBlockStyle>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val pkg = o.optString("pkg").takeIf { it.isNotBlank() } ?: continue
            map[pkg] = PerAppBlockStyle(
                packageName = pkg,
                headline = o.optString("headline", ""),
                paletteId = o.optString("paletteId", ""),
                iconKey = o.optString("iconKey", ""),
                pauseTypeId = o.optString("pauseTypeId", "")
            )
        }
        map
    }.getOrDefault(emptyMap())

    private fun encodePerAppStyles(map: Map<String, PerAppBlockStyle>): String {
        val arr = JSONArray()
        map.values.forEach { item ->
            arr.put(JSONObject().apply {
                put("pkg", item.packageName)
                put("headline", item.headline)
                put("paletteId", item.paletteId)
                put("iconKey", item.iconKey)
                put("pauseTypeId", item.pauseTypeId)
            })
        }
        return arr.toString()
    }

    private fun parseFocusProfiles(json: String): List<FocusModeProfile> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { idx ->
            val o = arr.getJSONObject(idx)
            val blockedArr = o.optJSONArray("blocked")
            val blocked = if (blockedArr != null) {
                (0 until blockedArr.length()).map { blockedArr.optString(it) }.filter { it.isNotBlank() }.toSet()
            } else {
                DEFAULT_DISTRACTING_PACKAGES
            }
            val allowedArr = o.optJSONArray("allowed")
            val allowed = if (allowedArr != null) {
                (0 until allowedArr.length()).map { allowedArr.optString(it) }.filter { it.isNotBlank() }.toSet()
            } else {
                emptySet()
            }
            FocusModeProfile(
                id = o.optString("id", "prof_$idx"),
                name = o.optString("name", "Focus Profile"),
                description = o.optString("desc", ""),
                blockedPackages = blocked,
                allowedStudyPackages = allowed,
                pauseDurationSec = o.optInt("pauseSec", 10).coerceIn(5, 30),
                strictnessId = o.optString("strictness", ProfileStrictness.STANDARD.id),
                autoScheduleEnabled = o.optBoolean("autoSched", false),
                startHHmm = o.optString("start", "16:00"),
                endHHmm = o.optString("end", "18:00"),
                builtIn = o.optBoolean("builtIn", false)
            )
        }
    }.getOrDefault(emptyList())

    private fun encodeFocusProfiles(list: List<FocusModeProfile>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("desc", p.description)
                put("blocked", JSONArray().apply { p.blockedPackages.forEach { put(it) } })
                put("allowed", JSONArray().apply { p.allowedStudyPackages.forEach { put(it) } })
                put("pauseSec", p.pauseDurationSec)
                put("strictness", p.strictnessId)
                put("autoSched", p.autoScheduleEnabled)
                put("start", p.startHHmm)
                put("end", p.endHHmm)
                put("builtIn", p.builtIn)
            })
        }
        return arr.toString()
    }
}
