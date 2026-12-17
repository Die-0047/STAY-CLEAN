package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.aspectDevicePrefs: DataStore<Preferences> by preferencesDataStore(
    name = "aspect_tracker_device_prefs"
)

data class CustomDailyReminder(
    val id: String,
    val title: String,
    val message: String,
    val hour24: Int,
    val minute: Int,
    val enabled: Boolean = true
) {
    fun time24h(): String = "%02d:%02d".format(hour24.coerceIn(0, 23), minute.coerceIn(0, 59))
}

data class LocalScheduleWindow(
    val startTime: String,
    val endTime: String,
    val title: String,
    val blockType: String
)

data class SavedFlashcard(
    val id: String,
    val subject: String,
    val question: String,
    val answer: String,
    val savedAtMs: Long = System.currentTimeMillis()
)

data class DevicePreferences(
    val selectedWallpaperId: String = "so_am_i",
    val wallpaperScrimAlpha: Float = 0.62f,
    val customWallpapers: List<CustomWallpaperItem> = emptyList(),
    val selectedThemeId: String = "cyber_cyan",
    val customThemes: List<CustomThemePreset> = emptyList(),
    val circadianAutoThemeEnabled: Boolean = false,
    val selectedSoundId: String = "mr_jane",
    val customSounds: List<SoundOption> = emptyList(),
    val reminder6PmEnabled: Boolean = true,
    val reminder8PmEnabled: Boolean = true,
    val keepAliveEnabled: Boolean = true,
    val autoStartOnBootEnabled: Boolean = true,
    val scheduleTransitionAlertsEnabled: Boolean = true,
    val customDailyReminders: List<CustomDailyReminder> = emptyList(),
    val cachedStudyWindows: List<LocalScheduleWindow> = emptyList(),
    val cachedAllScheduleWindows: List<LocalScheduleWindow> = emptyList(),
    val cachedCountdownTitle: String = "17 Feb",
    val cachedCountdownDateIso: String = defaultCountdownIsoDate(),
    val cachedStreakCount: Long = 0L,
    val cachedTodayCompletedHabits: Int = 0,
    val ambientSoundscapeId: String = "off",
    val ambientVolume: Float = 0.65f,
    val streakFreezeTokens: Int = 1,
    val autoUseStreakFreeze: Boolean = true,
    val lastFreezeAwardedMilestone: Long = 0L,
    val lastFreezeUsedDate: String = "",
    val savedFlashcards: List<SavedFlashcard> = emptyList(),
    val profileDisplayName: String = "",
    val profileBio: String = "",
    val profileExamTarget: String = "CBSE Class 10 Boards",
    val profileAvatarUpdatedAtMs: Long = 0L,
    val livingBackdropEnabled: Boolean = true,
    val customHabits: List<CustomHabitItem> = defaultCustomHabits(),
    val activeCustomDayPresetId: String = CustomDayPreset.EXTRA_STUDY.id,
    val cachedTodayTotalHabits: Int = 6
) {
    fun completedHabitsCount(todayIso: String = todayIsoDate()): Int =
        customHabits.count { it.isDoneToday(todayIso) }

    fun totalHabitsCount(): Int = customHabits.size.coerceAtLeast(1)

    fun activeCustomDayPreset(): CustomDayPreset =
        CustomDayPreset.fromId(activeCustomDayPresetId)

    fun allSounds(): List<SoundOption> = BUNDLED_SOUNDS + customSounds

    fun activeSound(): SoundOption =
        allSounds().firstOrNull { it.id == selectedSoundId } ?: BUNDLED_SOUNDS.first()

    fun allThemes(): List<CustomThemePreset> = BUILT_IN_THEME_PRESETS + customThemes

    fun activeTheme(): CustomThemePreset =
        allThemes().firstOrNull { it.id == selectedThemeId } ?: BUILT_IN_THEME_PRESETS.first()

    fun activeCustomWallpaper(): CustomWallpaperItem? =
        customWallpapers.firstOrNull { it.id == selectedWallpaperId }
}

class DevicePreferencesRepository(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val WALLPAPER_ID = stringPreferencesKey("selected_wallpaper_id")
        val SCRIM_ALPHA = floatPreferencesKey("wallpaper_scrim_alpha")
        val CUSTOM_WALLPAPERS_JSON = stringPreferencesKey("custom_wallpapers_json")
        val SELECTED_THEME_ID = stringPreferencesKey("selected_theme_id")
        val CUSTOM_THEMES_JSON = stringPreferencesKey("custom_themes_json")
        val CIRCADIAN_AUTO_THEME = booleanPreferencesKey("circadian_auto_theme_enabled")
        val SOUND_ID = stringPreferencesKey("selected_sound_id")
        val CUSTOM_SOUNDS = stringSetPreferencesKey("custom_sounds_set")
        val REMINDER_6PM = booleanPreferencesKey("reminder_6pm_enabled")
        val REMINDER_8PM = booleanPreferencesKey("reminder_8pm_enabled")
        val KEEP_ALIVE_ENABLED = booleanPreferencesKey("keep_alive_enabled")
        val AUTO_START_BOOT_ENABLED = booleanPreferencesKey("auto_start_boot_enabled")
        val SCHEDULE_TRANSITION_ALERTS = booleanPreferencesKey("schedule_transition_alerts_enabled")
        val CUSTOM_DAILY_REMINDERS_JSON = stringPreferencesKey("custom_daily_reminders_json")
        val CACHED_STUDY_WINDOWS_JSON = stringPreferencesKey("cached_study_windows_json")
        val CACHED_ALL_WINDOWS_JSON = stringPreferencesKey("cached_all_windows_json")
        val CACHED_COUNTDOWN_TITLE = stringPreferencesKey("cached_countdown_title")
        val CACHED_COUNTDOWN_DATE = stringPreferencesKey("cached_countdown_date")
        val CACHED_STREAK_COUNT = longPreferencesKey("cached_streak_count")
        val CACHED_TODAY_HABITS = intPreferencesKey("cached_today_completed_habits")
        val AMBIENT_SOUNDSCAPE = stringPreferencesKey("ambient_soundscape_id")
        val AMBIENT_VOLUME = floatPreferencesKey("ambient_volume")
        val STREAK_FREEZE_TOKENS = intPreferencesKey("streak_freeze_tokens")
        val AUTO_USE_STREAK_FREEZE = booleanPreferencesKey("auto_use_streak_freeze")
        val LAST_FREEZE_MILESTONE = longPreferencesKey("last_freeze_milestone")
        val LAST_FREEZE_USED_DATE = stringPreferencesKey("last_freeze_used_date")
        val SAVED_FLASHCARDS_JSON = stringPreferencesKey("saved_flashcards_json")
        val PROFILE_DISPLAY_NAME = stringPreferencesKey("profile_display_name")
        val PROFILE_BIO = stringPreferencesKey("profile_bio")
        val PROFILE_EXAM_TARGET = stringPreferencesKey("profile_exam_target")
        val PROFILE_AVATAR_UPDATED_AT = longPreferencesKey("profile_avatar_updated_at_ms")
        val LIVING_BACKDROP_ENABLED = booleanPreferencesKey("living_backdrop_enabled")
        val CUSTOM_HABITS_JSON = stringPreferencesKey("custom_habits_json")
        val ACTIVE_CUSTOM_DAY_PRESET_ID = stringPreferencesKey("active_custom_day_preset_id")
        val CACHED_TODAY_TOTAL_HABITS = intPreferencesKey("cached_today_total_habits")
    }

    val preferencesFlow: Flow<DevicePreferences> = appContext.aspectDevicePrefs.data.map { prefs ->
        val customSounds = (prefs[Keys.CUSTOM_SOUNDS] ?: emptySet())
            .mapNotNull { encoded ->
                val parts = encoded.split("\u001F")
                if (parts.size == 3) {
                    SoundOption(
                        id = parts[0],
                        title = parts[1],
                        uriString = parts[2],
                        custom = true
                    )
                } else {
                    null
                }
            }
            .sortedBy { it.title.lowercase() }

        DevicePreferences(
            selectedWallpaperId = prefs[Keys.WALLPAPER_ID] ?: "so_am_i",
            wallpaperScrimAlpha = (prefs[Keys.SCRIM_ALPHA] ?: 0.62f).coerceIn(0.35f, 0.88f),
            customWallpapers = decodeCustomWallpapers(prefs[Keys.CUSTOM_WALLPAPERS_JSON]),
            selectedThemeId = prefs[Keys.SELECTED_THEME_ID] ?: "cyber_cyan",
            customThemes = decodeCustomThemes(prefs[Keys.CUSTOM_THEMES_JSON]),
            circadianAutoThemeEnabled = prefs[Keys.CIRCADIAN_AUTO_THEME] ?: false,
            selectedSoundId = prefs[Keys.SOUND_ID] ?: "mr_jane",
            customSounds = customSounds,
            reminder6PmEnabled = prefs[Keys.REMINDER_6PM] ?: true,
            reminder8PmEnabled = prefs[Keys.REMINDER_8PM] ?: true,
            keepAliveEnabled = prefs[Keys.KEEP_ALIVE_ENABLED] ?: true,
            autoStartOnBootEnabled = prefs[Keys.AUTO_START_BOOT_ENABLED] ?: true,
            scheduleTransitionAlertsEnabled = prefs[Keys.SCHEDULE_TRANSITION_ALERTS] ?: true,
            customDailyReminders = decodeCustomReminders(prefs[Keys.CUSTOM_DAILY_REMINDERS_JSON]),
            cachedStudyWindows = decodeScheduleWindows(prefs[Keys.CACHED_STUDY_WINDOWS_JSON]),
            cachedAllScheduleWindows = decodeScheduleWindows(prefs[Keys.CACHED_ALL_WINDOWS_JSON]),
            cachedCountdownTitle = prefs[Keys.CACHED_COUNTDOWN_TITLE] ?: "17 Feb",
            cachedCountdownDateIso = prefs[Keys.CACHED_COUNTDOWN_DATE] ?: defaultCountdownIsoDate(),
            cachedStreakCount = prefs[Keys.CACHED_STREAK_COUNT] ?: 0L,
            cachedTodayCompletedHabits = (prefs[Keys.CACHED_TODAY_HABITS] ?: 0).coerceIn(0, 20),
            ambientSoundscapeId = prefs[Keys.AMBIENT_SOUNDSCAPE] ?: "off",
            ambientVolume = (prefs[Keys.AMBIENT_VOLUME] ?: 0.65f).coerceIn(0f, 1f),
            streakFreezeTokens = (prefs[Keys.STREAK_FREEZE_TOKENS] ?: 1).coerceIn(0, 3),
            autoUseStreakFreeze = prefs[Keys.AUTO_USE_STREAK_FREEZE] ?: true,
            lastFreezeAwardedMilestone = prefs[Keys.LAST_FREEZE_MILESTONE] ?: 0L,
            lastFreezeUsedDate = prefs[Keys.LAST_FREEZE_USED_DATE] ?: "",
            savedFlashcards = decodeFlashcards(prefs[Keys.SAVED_FLASHCARDS_JSON]),
            profileDisplayName = prefs[Keys.PROFILE_DISPLAY_NAME] ?: "",
            profileBio = prefs[Keys.PROFILE_BIO] ?: "",
            profileExamTarget = prefs[Keys.PROFILE_EXAM_TARGET] ?: "CBSE Class 10 Boards",
            profileAvatarUpdatedAtMs = prefs[Keys.PROFILE_AVATAR_UPDATED_AT] ?: 0L,
            livingBackdropEnabled = prefs[Keys.LIVING_BACKDROP_ENABLED] ?: true,
            customHabits = decodeCustomHabits(prefs[Keys.CUSTOM_HABITS_JSON]),
            activeCustomDayPresetId = prefs[Keys.ACTIVE_CUSTOM_DAY_PRESET_ID] ?: CustomDayPreset.EXTRA_STUDY.id,
            cachedTodayTotalHabits = (prefs[Keys.CACHED_TODAY_TOTAL_HABITS] ?: 6).coerceIn(1, 20)
        )
    }

    suspend fun getSnapshot(): DevicePreferences = preferencesFlow.first()

    suspend fun setWallpaper(wallpaperId: String) {
        appContext.aspectDevicePrefs.edit { it[Keys.WALLPAPER_ID] = wallpaperId }
    }

    suspend fun setScrimAlpha(alpha: Float) {
        appContext.aspectDevicePrefs.edit { it[Keys.SCRIM_ALPHA] = alpha.coerceIn(0.35f, 0.88f) }
    }

    suspend fun addCustomWallpaper(item: CustomWallpaperItem) {
        appContext.aspectDevicePrefs.edit { prefs ->
            val current = decodeCustomWallpapers(prefs[Keys.CUSTOM_WALLPAPERS_JSON]).toMutableList()
            current.removeAll { it.id == item.id }
            current.add(0, item)
            prefs[Keys.CUSTOM_WALLPAPERS_JSON] = encodeCustomWallpapers(current.take(12))
            prefs[Keys.WALLPAPER_ID] = item.id
        }
    }

    suspend fun removeCustomWallpaper(id: String): CustomWallpaperItem? {
        var removed: CustomWallpaperItem? = null
        appContext.aspectDevicePrefs.edit { prefs ->
            val current = decodeCustomWallpapers(prefs[Keys.CUSTOM_WALLPAPERS_JSON])
            removed = current.firstOrNull { it.id == id }
            val updated = current.filterNot { it.id == id }
            prefs[Keys.CUSTOM_WALLPAPERS_JSON] = encodeCustomWallpapers(updated)
            if (prefs[Keys.WALLPAPER_ID] == id) {
                prefs[Keys.WALLPAPER_ID] = "so_am_i"
            }
        }
        return removed
    }

    suspend fun setSelectedTheme(themeId: String) {
        appContext.aspectDevicePrefs.edit { it[Keys.SELECTED_THEME_ID] = themeId }
    }

    suspend fun setCircadianAutoThemeEnabled(enabled: Boolean) {
        appContext.aspectDevicePrefs.edit { it[Keys.CIRCADIAN_AUTO_THEME] = enabled }
    }

    suspend fun setLivingBackdropEnabled(enabled: Boolean) {
        appContext.aspectDevicePrefs.edit { it[Keys.LIVING_BACKDROP_ENABLED] = enabled }
    }

    suspend fun saveCustomTheme(theme: CustomThemePreset) {
        appContext.aspectDevicePrefs.edit { prefs ->
            val current = decodeCustomThemes(prefs[Keys.CUSTOM_THEMES_JSON]).toMutableList()
            current.removeAll { it.id == theme.id }
            current.add(0, theme.copy(custom = true))
            prefs[Keys.CUSTOM_THEMES_JSON] = encodeCustomThemes(current.take(15))
            prefs[Keys.SELECTED_THEME_ID] = theme.id
        }
    }

    suspend fun deleteCustomTheme(id: String) {
        appContext.aspectDevicePrefs.edit { prefs ->
            val updated = decodeCustomThemes(prefs[Keys.CUSTOM_THEMES_JSON]).filterNot { it.id == id }
            prefs[Keys.CUSTOM_THEMES_JSON] = encodeCustomThemes(updated)
            if (prefs[Keys.SELECTED_THEME_ID] == id) {
                prefs[Keys.SELECTED_THEME_ID] = "cyber_cyan"
            }
        }
    }

    suspend fun setSelectedSound(soundId: String) {
        appContext.aspectDevicePrefs.edit { it[Keys.SOUND_ID] = soundId }
    }

    suspend fun addCustomSound(id: String, title: String, uriString: String) {
        val safeTitle = title.replace("\u001F", " ").trim().ifEmpty { "Custom Sound" }
        val encoded = "$id\u001F$safeTitle\u001F$uriString"
        appContext.aspectDevicePrefs.edit { prefs ->
            val current = prefs[Keys.CUSTOM_SOUNDS]?.toMutableSet() ?: mutableSetOf()
            current.removeAll { it.startsWith("$id\u001F") }
            current.add(encoded)
            prefs[Keys.CUSTOM_SOUNDS] = current
            prefs[Keys.SOUND_ID] = id
        }
    }

    suspend fun removeCustomSound(id: String) {
        appContext.aspectDevicePrefs.edit { prefs ->
            val current = prefs[Keys.CUSTOM_SOUNDS]?.toMutableSet() ?: mutableSetOf()
            current.removeAll { it.startsWith("$id\u001F") }
            prefs[Keys.CUSTOM_SOUNDS] = current
            if (prefs[Keys.SOUND_ID] == id) {
                prefs[Keys.SOUND_ID] = "mr_jane"
            }
        }
    }

    suspend fun setReminder6Pm(enabled: Boolean) {
        appContext.aspectDevicePrefs.edit { it[Keys.REMINDER_6PM] = enabled }
    }

    suspend fun setReminder8Pm(enabled: Boolean) {
        appContext.aspectDevicePrefs.edit { it[Keys.REMINDER_8PM] = enabled }
    }

    suspend fun setKeepAliveEnabled(enabled: Boolean) {
        appContext.aspectDevicePrefs.edit { it[Keys.KEEP_ALIVE_ENABLED] = enabled }
    }

    suspend fun setAutoStartOnBootEnabled(enabled: Boolean) {
        appContext.aspectDevicePrefs.edit { it[Keys.AUTO_START_BOOT_ENABLED] = enabled }
    }

    suspend fun setScheduleTransitionAlertsEnabled(enabled: Boolean) {
        appContext.aspectDevicePrefs.edit { it[Keys.SCHEDULE_TRANSITION_ALERTS] = enabled }
    }

    suspend fun setAmbientSoundscape(soundscapeId: String) {
        appContext.aspectDevicePrefs.edit { it[Keys.AMBIENT_SOUNDSCAPE] = soundscapeId }
    }

    suspend fun setAmbientVolume(volume: Float) {
        appContext.aspectDevicePrefs.edit { it[Keys.AMBIENT_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setAutoUseStreakFreeze(enabled: Boolean) {
        appContext.aspectDevicePrefs.edit { it[Keys.AUTO_USE_STREAK_FREEZE] = enabled }
    }

    suspend fun consumeStreakFreezeToken(todayIso: String): Boolean {
        var consumed = false
        appContext.aspectDevicePrefs.edit { prefs ->
            val tokens = (prefs[Keys.STREAK_FREEZE_TOKENS] ?: 1).coerceIn(0, 3)
            if (tokens > 0) {
                prefs[Keys.STREAK_FREEZE_TOKENS] = tokens - 1
                prefs[Keys.LAST_FREEZE_USED_DATE] = todayIso
                consumed = true
            }
        }
        return consumed
    }

    suspend fun awardStreakFreezeIfEligible(newStreak: Long): Boolean {
        if (newStreak <= 0L || newStreak % 7L != 0L) return false
        var awarded = false
        appContext.aspectDevicePrefs.edit { prefs ->
            val lastMilestone = prefs[Keys.LAST_FREEZE_MILESTONE] ?: 0L
            val tokens = (prefs[Keys.STREAK_FREEZE_TOKENS] ?: 1).coerceIn(0, 3)
            if (newStreak > lastMilestone) {
                prefs[Keys.LAST_FREEZE_MILESTONE] = newStreak
                if (tokens < 3) {
                    prefs[Keys.STREAK_FREEZE_TOKENS] = tokens + 1
                    awarded = true
                }
            }
        }
        return awarded
    }

    suspend fun addCustomDailyReminder(
        title: String,
        message: String,
        hour24: Int,
        minute: Int
    ): CustomDailyReminder {
        val cleanTitle = title.trim().take(80).ifEmpty { "Daily Focus Check-In" }
        val cleanMsg = message.trim().take(180).ifEmpty { "Stay consistent with your Aspect Tracker plan." }
        val newReminder = CustomDailyReminder(
            id = "rem_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            title = cleanTitle,
            message = cleanMsg,
            hour24 = hour24.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            enabled = true
        )
        appContext.aspectDevicePrefs.edit { prefs ->
            val list = decodeCustomReminders(prefs[Keys.CUSTOM_DAILY_REMINDERS_JSON]).toMutableList()
            list.add(newReminder)
            prefs[Keys.CUSTOM_DAILY_REMINDERS_JSON] = encodeCustomReminders(list)
        }
        return newReminder
    }

    suspend fun toggleCustomDailyReminder(id: String, enabled: Boolean) {
        appContext.aspectDevicePrefs.edit { prefs ->
            val list = decodeCustomReminders(prefs[Keys.CUSTOM_DAILY_REMINDERS_JSON]).map { item ->
                if (item.id == id) item.copy(enabled = enabled) else item
            }
            prefs[Keys.CUSTOM_DAILY_REMINDERS_JSON] = encodeCustomReminders(list)
        }
    }

    suspend fun deleteCustomDailyReminder(id: String) {
        appContext.aspectDevicePrefs.edit { prefs ->
            val list = decodeCustomReminders(prefs[Keys.CUSTOM_DAILY_REMINDERS_JSON])
                .filterNot { it.id == id }
            prefs[Keys.CUSTOM_DAILY_REMINDERS_JSON] = encodeCustomReminders(list)
        }
    }

    suspend fun updateCachedStudyWindows(windows: List<LocalScheduleWindow>) {
        val encoded = encodeScheduleWindows(windows)
        appContext.aspectDevicePrefs.edit { prefs ->
            if (prefs[Keys.CACHED_STUDY_WINDOWS_JSON] != encoded) {
                prefs[Keys.CACHED_STUDY_WINDOWS_JSON] = encoded
            }
        }
    }

    suspend fun updateWidgetMirror(
        allWindows: List<LocalScheduleWindow>,
        countdownTitle: String,
        countdownDateIso: String,
        streakCount: Long,
        completedHabitsToday: Int = 0,
        totalHabitsToday: Int = 6
    ) {
        val encodedAll = encodeScheduleWindows(allWindows)
        appContext.aspectDevicePrefs.edit { prefs ->
            prefs[Keys.CACHED_ALL_WINDOWS_JSON] = encodedAll
            prefs[Keys.CACHED_COUNTDOWN_TITLE] = countdownTitle
            prefs[Keys.CACHED_COUNTDOWN_DATE] = countdownDateIso
            prefs[Keys.CACHED_STREAK_COUNT] = streakCount
            prefs[Keys.CACHED_TODAY_HABITS] = completedHabitsToday.coerceIn(0, 20)
            prefs[Keys.CACHED_TODAY_TOTAL_HABITS] = totalHabitsToday.coerceIn(1, 20)
        }
    }

    suspend fun setActiveCustomDayPreset(presetId: String) {
        val validId = CustomDayPreset.fromId(presetId).id
        appContext.aspectDevicePrefs.edit { prefs ->
            prefs[Keys.ACTIVE_CUSTOM_DAY_PRESET_ID] = validId
        }
    }

    suspend fun toggleCustomHabit(
        habitId: String,
        done: Boolean,
        todayIso: String = todayIsoDate()
    ): List<CustomHabitItem> {
        var updatedList: List<CustomHabitItem> = emptyList()
        appContext.aspectDevicePrefs.edit { prefs ->
            val current = decodeCustomHabits(prefs[Keys.CUSTOM_HABITS_JSON])
            updatedList = current.map { item ->
                if (item.id == habitId) {
                    item.copy(doneDateIso = if (done) todayIso else "")
                } else {
                    item
                }
            }
            prefs[Keys.CUSTOM_HABITS_JSON] = encodeCustomHabits(updatedList)
        }
        return updatedList
    }

    suspend fun markWaterHabitDoneIfPresent(todayIso: String = todayIsoDate()): List<CustomHabitItem> {
        var updatedList: List<CustomHabitItem> = emptyList()
        appContext.aspectDevicePrefs.edit { prefs ->
            val current = decodeCustomHabits(prefs[Keys.CUSTOM_HABITS_JSON])
            updatedList = current.map { item ->
                if (item.id == "hab_2" || item.label.contains("water", ignoreCase = true)) {
                    item.copy(doneDateIso = todayIso)
                } else {
                    item
                }
            }
            prefs[Keys.CUSTOM_HABITS_JSON] = encodeCustomHabits(updatedList)
        }
        return updatedList
    }

    suspend fun addCustomHabit(label: String, category: String = "Study"): CustomHabitItem? {
        val cleanLabel = label.trim().take(80)
        if (cleanLabel.isEmpty()) return null
        val cleanCat = category.trim().take(24).ifEmpty { "Study" }
        val newItem = CustomHabitItem(
            id = "hab_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            label = cleanLabel,
            category = cleanCat,
            doneDateIso = ""
        )
        appContext.aspectDevicePrefs.edit { prefs ->
            val current = decodeCustomHabits(prefs[Keys.CUSTOM_HABITS_JSON]).toMutableList()
            if (current.size < 16) {
                current.add(newItem)
                prefs[Keys.CUSTOM_HABITS_JSON] = encodeCustomHabits(current)
            }
        }
        return newItem
    }

    suspend fun updateCustomHabit(habitId: String, label: String, category: String) {
        val cleanLabel = label.trim().take(80)
        if (cleanLabel.isEmpty()) return
        val cleanCat = category.trim().take(24).ifEmpty { "Study" }
        appContext.aspectDevicePrefs.edit { prefs ->
            val updated = decodeCustomHabits(prefs[Keys.CUSTOM_HABITS_JSON]).map { item ->
                if (item.id == habitId) item.copy(label = cleanLabel, category = cleanCat) else item
            }
            prefs[Keys.CUSTOM_HABITS_JSON] = encodeCustomHabits(updated)
        }
    }

    suspend fun deleteCustomHabit(habitId: String): Boolean {
        var deleted = false
        appContext.aspectDevicePrefs.edit { prefs ->
            val current = decodeCustomHabits(prefs[Keys.CUSTOM_HABITS_JSON])
            if (current.size > 1) {
                val updated = current.filterNot { it.id == habitId }
                if (updated.size != current.size) {
                    prefs[Keys.CUSTOM_HABITS_JSON] = encodeCustomHabits(updated)
                    deleted = true
                }
            }
        }
        return deleted
    }

    suspend fun replaceAllCustomHabits(newHabits: List<CustomHabitItem>) {
        val cleaned = newHabits
            .mapNotNull { h ->
                val lbl = h.label.trim().take(80)
                if (lbl.isEmpty()) null
                else h.copy(
                    id = h.id.ifBlank { "hab_${UUID.randomUUID().toString().replace("-", "").take(10)}" },
                    label = lbl,
                    category = h.category.trim().take(24).ifEmpty { "Study" }
                )
            }
            .take(16)
        if (cleaned.isEmpty()) return
        appContext.aspectDevicePrefs.edit { prefs ->
            prefs[Keys.CUSTOM_HABITS_JSON] = encodeCustomHabits(cleaned)
        }
    }

    suspend fun resetCustomHabitsToDefault() {
        appContext.aspectDevicePrefs.edit { prefs ->
            prefs[Keys.CUSTOM_HABITS_JSON] = encodeCustomHabits(defaultCustomHabits())
        }
    }

    suspend fun clearAllCustomHabitChecks() {
        appContext.aspectDevicePrefs.edit { prefs ->
            val cleared = decodeCustomHabits(prefs[Keys.CUSTOM_HABITS_JSON]).map { it.copy(doneDateIso = "") }
            prefs[Keys.CUSTOM_HABITS_JSON] = encodeCustomHabits(cleared)
        }
    }

    suspend fun seedCustomHabitsFromCloudFlagsIfUnset(flags: List<Boolean>, todayIso: String) {
        appContext.aspectDevicePrefs.edit { prefs ->
            if (prefs[Keys.CUSTOM_HABITS_JSON].isNullOrBlank()) {
                val seeded = defaultCustomHabits().mapIndexed { idx, item ->
                    val done = flags.getOrNull(idx) == true
                    item.copy(doneDateIso = if (done) todayIso else "")
                }
                prefs[Keys.CUSTOM_HABITS_JSON] = encodeCustomHabits(seeded)
            }
        }
    }

    suspend fun saveFlashcards(cards: List<SavedFlashcard>) {
        if (cards.isEmpty()) return
        appContext.aspectDevicePrefs.edit { prefs ->
            val existing = decodeFlashcards(prefs[Keys.SAVED_FLASHCARDS_JSON]).toMutableList()
            cards.forEach { card ->
                if (existing.none { it.question.equals(card.question, ignoreCase = true) }) {
                    existing.add(0, card)
                }
            }
            prefs[Keys.SAVED_FLASHCARDS_JSON] = encodeFlashcards(existing.take(60))
        }
    }

    suspend fun deleteFlashcard(id: String) {
        appContext.aspectDevicePrefs.edit { prefs ->
            val updated = decodeFlashcards(prefs[Keys.SAVED_FLASHCARDS_JSON]).filterNot { it.id == id }
            prefs[Keys.SAVED_FLASHCARDS_JSON] = encodeFlashcards(updated)
        }
    }

    suspend fun saveUserProfile(
        displayName: String,
        bio: String,
        examTarget: String
    ) {
        appContext.aspectDevicePrefs.edit { prefs ->
            prefs[Keys.PROFILE_DISPLAY_NAME] = displayName.trim().take(40)
            prefs[Keys.PROFILE_BIO] = bio.trim().take(100)
            prefs[Keys.PROFILE_EXAM_TARGET] = examTarget.trim().take(60)
        }
    }

    suspend fun setProfileAvatarUpdatedAtMs(timestampMs: Long) {
        appContext.aspectDevicePrefs.edit { prefs ->
            prefs[Keys.PROFILE_AVATAR_UPDATED_AT] = timestampMs.coerceAtLeast(0L)
        }
    }

    private fun decodeCustomReminders(json: String?): List<CustomDailyReminder> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val title = obj.optString("title").takeIf { it.isNotBlank() } ?: continue
                    val message = obj.optString("message")
                    val hour24 = obj.optInt("hour24", 9).coerceIn(0, 23)
                    val minute = obj.optInt("minute", 0).coerceIn(0, 59)
                    val enabled = obj.optBoolean("enabled", true)
                    add(CustomDailyReminder(id, title, message, hour24, minute, enabled))
                }
            }.sortedWith(compareBy({ it.hour24 }, { it.minute }, { it.title.lowercase() }))
        }.getOrDefault(emptyList())
    }

    private fun encodeCustomReminders(list: List<CustomDailyReminder>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("message", item.message)
                    put("hour24", item.hour24)
                    put("minute", item.minute)
                    put("enabled", item.enabled)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeScheduleWindows(json: String?): List<LocalScheduleWindow> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val start = obj.optString("startTime")
                    val end = obj.optString("endTime")
                    val title = obj.optString("title")
                    val type = obj.optString("blockType")
                    if (start.isNotBlank() && end.isNotBlank()) {
                        add(LocalScheduleWindow(start, end, title, type))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeScheduleWindows(windows: List<LocalScheduleWindow>): String {
        val arr = JSONArray()
        windows.forEach { w ->
            arr.put(
                JSONObject().apply {
                    put("startTime", w.startTime)
                    put("endTime", w.endTime)
                    put("title", w.title)
                    put("blockType", w.blockType)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeFlashcards(json: String?): List<SavedFlashcard> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val q = obj.optString("q").takeIf { it.isNotBlank() } ?: continue
                    val a = obj.optString("a")
                    val subj = obj.optString("subj", "CBSE 10th")
                    val ts = obj.optLong("ts", 0L)
                    add(SavedFlashcard(id, subj, q, a, ts))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeFlashcards(cards: List<SavedFlashcard>): String {
        val arr = JSONArray()
        cards.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("subj", c.subject)
                    put("q", c.question)
                    put("a", c.answer)
                    put("ts", c.savedAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCustomWallpapers(json: String?): List<CustomWallpaperItem> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val title = obj.optString("title", "My Wallpaper")
                    val fileName = obj.optString("fileName").takeIf { it.isNotBlank() } ?: continue
                    val ts = obj.optLong("ts", 0L)
                    add(CustomWallpaperItem(id, title, fileName, ts))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeCustomWallpapers(items: List<CustomWallpaperItem>): String {
        val arr = JSONArray()
        items.forEach { wp ->
            arr.put(
                JSONObject().apply {
                    put("id", wp.id)
                    put("title", wp.title)
                    put("fileName", wp.fileName)
                    put("ts", wp.createdAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCustomThemes(json: String?): List<CustomThemePreset> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name", "Custom Theme")
                    val primary = obj.optLong("primaryHex", 0xFF22D3EEL)
                    val secondary = obj.optLong("secondaryHex", 0xFFFBBF24L)
                    val tertiary = obj.optLong("tertiaryHex", 0xFF34D399L)
                    val alpha = obj.optDouble("cardAlpha", 0.78).toFloat().coerceIn(0.50f, 0.94f)
                    add(CustomThemePreset(id, name, primary, secondary, tertiary, alpha, custom = true))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeCustomThemes(items: List<CustomThemePreset>): String {
        val arr = JSONArray()
        items.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    put("primaryHex", t.primaryHex)
                    put("secondaryHex", t.secondaryHex)
                    put("tertiaryHex", t.tertiaryHex)
                    put("cardAlpha", t.cardAlpha.toDouble())
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCustomHabits(json: String?): List<CustomHabitItem> {
        if (json.isNullOrBlank()) return defaultCustomHabits()
        val parsed = runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val label = obj.optString("label").takeIf { it.isNotBlank() } ?: continue
                    val category = obj.optString("category", "Study").ifBlank { "Study" }
                    val doneDate = obj.optString("doneDateIso", "")
                    add(CustomHabitItem(id = id, label = label, category = category, doneDateIso = doneDate))
                }
            }
        }.getOrDefault(emptyList())
        return parsed.ifEmpty { defaultCustomHabits() }
    }

    private fun encodeCustomHabits(items: List<CustomHabitItem>): String {
        val arr = JSONArray()
        items.forEach { h ->
            arr.put(
                JSONObject().apply {
                    put("id", h.id)
                    put("label", h.label)
                    put("category", h.category)
                    put("doneDateIso", h.doneDateIso)
                }
            )
        }
        return arr.toString()
    }
}
