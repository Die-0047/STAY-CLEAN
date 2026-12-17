package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.core.content.FileProvider
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private val Context.studyStampDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aspect_study_stamps_prefs"
)

val STUDY_STAMP_SUBJECTS = listOf(
    "Maths",
    "Science",
    "SST",
    "English",
    "Hindi",
    "IT",
    "Revision",
    "Mock Test"
)

val STUDY_STAMP_DURATIONS = listOf(15, 25, 45, 50, 60, 90)

enum class StampPhotoFilter(val id: String, val label: String) {
    ORIGINAL("original", "Original"),
    WARM_FILM("warm_film", "Warm Film"),
    SEPIA_JOURNAL("sepia_journal", "Sepia Journal"),
    CRISP_BW("crisp_bw", "Crisp B&W");

    companion object {
        fun fromId(id: String?): StampPhotoFilter =
            entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

enum class StampInkColor(val id: String, val label: String, val colorHex: Long) {
    CRIMSON("crimson", "Crimson", 0xFFB91C1C),
    TEAL("teal", "Teal", 0xFF0F766E),
    GOLD_FOIL("gold_foil", "Gold Foil", 0xFFB45309),
    ROYAL_INDIGO("royal_indigo", "Royal Blue", 0xFF3730A3);

    companion object {
        fun fromId(id: String?): StampInkColor =
            entries.firstOrNull { it.id == id } ?: CRIMSON
    }
}

enum class ReflectionMood(
    val id: String,
    val label: String,
    val emoji: String,
    val colorHex: Long
) {
    PROUD("proud", "Proud", "\uD83C\uDF1F", 0xFFF59E0B),
    FOCUSED("focused", "Focused", "\uD83C\uDFAF", 0xFF06B6D4),
    ENERGIZED("energized", "Energized", "\u26A1", 0xFF10B981),
    CALM("calm", "Calm", "\uD83C\uDF3F", 0xFF8B5CF6),
    TIRED("tired", "Tired", "\uD83C\uDF19", 0xFF64748B);

    companion object {
        fun fromId(id: String?): ReflectionMood =
            entries.firstOrNull { it.id == id } ?: FOCUSED
    }
}

fun subjectAccentHex(subject: String): Long = when (subject.trim().lowercase()) {
    "maths" -> 0xFF06B6D4      // Cyan
    "science" -> 0xFF10B981    // Emerald
    "sst" -> 0xFFF59E0B        // Amber
    "english" -> 0xFFF43F5E    // Rose
    "hindi" -> 0xFFF97316      // Orange
    "it" -> 0xFF8B5CF6         // Violet
    "mock test" -> 0xFF4F46E5  // Indigo
    else -> 0xFF0D9488         // Teal (Revision / other)
}

val SUBJECT_CHAPTER_SUGGESTIONS: Map<String, List<String>> = mapOf(
    "Maths" to listOf("Trigonometry", "Triangles", "Quadratics", "Surface Areas", "Statistics"),
    "Science" to listOf("Electricity", "Light & Optics", "Carbon Compounds", "Life Processes", "Heredity"),
    "SST" to listOf("Nationalism", "Federalism", "Resources", "Money & Credit", "Print Culture"),
    "English" to listOf("First Flight", "Footprints", "Grammar", "Formal Letter"),
    "Hindi" to listOf("Kshitij", "Kritika", "Vyakaran", "Lekhan"),
    "IT" to listOf("SQL & DBMS", "Spreadsheets", "Digital Docs", "Networking"),
    "Revision" to listOf("PYQs", "Formula Sheet", "Weak Topics", "NCERT Back Qs"),
    "Mock Test" to listOf("Sample Paper", "Section C/D", "Timed 3-Hr", "Error Review")
)

/**
 * Strictly local on-device Study Stamp metadata.
 * Desk photos remain inside app-private filesDir/study_stamps/ and are never uploaded.
 */
data class StudyStamp(
    val id: String = "st_${UUID.randomUUID().toString().replace("-", "").take(10)}",
    val dateIso: String = todayIsoDate(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val durationMinutes: Int = 50,
    val subject: String = "Revision",
    val chapterTag: String = "",
    val note: String = "",
    val photoFileName: String = "",
    val photoFilterId: String = StampPhotoFilter.ORIGINAL.id,
    val inkColorId: String = StampInkColor.CRIMSON.id
) {
    fun photoFilter(): StampPhotoFilter = StampPhotoFilter.fromId(photoFilterId)
    fun inkColor(): StampInkColor = StampInkColor.fromId(inkColorId)
}

/**
 * Strictly local on-device 30-second evening reflection tucked into each day's Stamp Book page.
 */
data class DailyReflection(
    val dateIso: String = todayIsoDate(),
    val moodId: String = ReflectionMood.FOCUSED.id,
    val winText: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun mood(): ReflectionMood = ReflectionMood.fromId(moodId)
}

object StudyStampPhotoStore {
    private const val STAMPS_DIR = "study_stamps"
    private const val THUMBS_DIR = "study_stamp_thumbs"
    private const val CAPTURE_CACHE_DIR = "stamp_captures"
    private const val MAX_STORED_EDGE_PX = 800
    private const val THUMB_MAX_EDGE_PX = 280
    private const val THUMB_JPEG_QUALITY = 72

    private val maxCacheKb: Int = (Runtime.getRuntime().maxMemory() / 1024L / 16L)
        .toInt()
        .coerceIn(4096, 12288)

    private val bitmapCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    // Limit concurrent off-thread JPEG decodes so rapid grid scrolling never spikes RAM or stalls UI
    private val decodeSemaphore = Semaphore(permits = 3)

    fun getCachedStampBitmap(fileName: String, maxDim: Int = 540): Bitmap? {
        if (fileName.isBlank()) return null
        val key = cacheKeyFor(fileName, maxDim)
        val cached = bitmapCache.get(key) ?: return null
        return if (!cached.isRecycled) cached else null
    }

    suspend fun loadStampBitmapAsync(context: Context, fileName: String, maxDim: Int = 540): Bitmap? {
        if (fileName.isBlank()) return null
        getCachedStampBitmap(fileName, maxDim)?.let { return it }
        return decodeSemaphore.withPermit {
            getCachedStampBitmap(fileName, maxDim)?.let { return@withPermit it }
            withContext(Dispatchers.IO) {
                loadStampBitmap(context, fileName, maxDim)
            }
        }
    }

    private fun cacheKeyFor(fileName: String, maxDim: Int): String {
        val bucket = if (maxDim <= THUMB_MAX_EDGE_PX) THUMB_MAX_EDGE_PX else maxDim
        return "${fileName}_$bucket"
    }

    private fun stampsDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, STAMPS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun thumbsDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, THUMBS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun captureCacheDir(context: Context): File {
        val dir = File(context.applicationContext.cacheDir, CAPTURE_CACHE_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createTempCaptureUri(context: Context): Uri? {
        return runCatching {
            val file = File(
                captureCacheDir(context),
                "capture_${System.currentTimeMillis()}.jpg"
            )
            val authority = "${context.applicationContext.packageName}.fileprovider"
            FileProvider.getUriForFile(context.applicationContext, authority, file)
        }.getOrNull()
    }

    private fun computeSampleSize(outWidth: Int, outHeight: Int, targetEdge: Int): Int {
        var sampleSize = 1
        while ((outWidth / sampleSize) > targetEdge * 2 ||
            (outHeight / sampleSize) > targetEdge * 2 ||
            (outWidth / (sampleSize * 2) >= targetEdge &&
                outHeight / (sampleSize * 2) >= targetEdge)
        ) {
            sampleSize *= 2
        }
        return sampleSize.coerceAtLeast(1)
    }

    /**
     * Generates and saves a compact ~15 KB 280px JPEG thumbnail for fast LazyVerticalGrid scrolling.
     */
    private fun writeCompressedThumbnail(context: Context, sourceBitmap: Bitmap, fileName: String): Bitmap? {
        return runCatching {
            val maxSide = maxOf(sourceBitmap.width, sourceBitmap.height)
            val thumbBitmap = if (maxSide > THUMB_MAX_EDGE_PX) {
                val scale = THUMB_MAX_EDGE_PX.toFloat() / maxSide.toFloat()
                val targetW = (sourceBitmap.width * scale).toInt().coerceAtLeast(1)
                val targetH = (sourceBitmap.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(sourceBitmap, targetW, targetH, true)
            } else {
                sourceBitmap.copy(Bitmap.Config.RGB_565, false) ?: sourceBitmap
            }

            val thumbFile = File(thumbsDir(context), fileName)
            FileOutputStream(thumbFile).use { out ->
                thumbBitmap.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, out)
            }
            thumbBitmap
        }.getOrNull()
    }

    /**
     * Decodes a fast, low-memory, EXIF-oriented preview bitmap for the stamp editor.
     */
    fun loadPreviewBitmap(context: Context, sourceUri: Uri, maxDim: Int = 540): Bitmap? {
        return runCatching {
            val appCtx = context.applicationContext
            val resolver = appCtx.contentResolver

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val sampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return null

            val rotationDeg = readExifRotation(appCtx, sourceUri)
            val maxSide = maxOf(decoded.width, decoded.height)
            val scale = if (maxSide > maxDim) maxDim.toFloat() / maxSide.toFloat() else 1f
            if (rotationDeg != 0f || scale < 0.99f) {
                val matrix = Matrix().apply {
                    if (scale < 0.99f) postScale(scale, scale)
                    if (rotationDeg != 0f) postRotate(rotationDeg)
                }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
        }.getOrNull()
    }

    /**
     * Reads the picked or captured desk photo URI, applies EXIF orientation and
     * single-pass downscaling to <= 800px in RGB_565, writes both the full stamp photo
     * and a compressed 280px disk thumbnail, and warms the in-memory thumbnail LruCache.
     */
    fun saveStampPhotoFromUri(context: Context, sourceUri: Uri, stampId: String): String? {
        return runCatching {
            val appCtx = context.applicationContext
            val resolver = appCtx.contentResolver

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            val sampleSize = computeSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_STORED_EDGE_PX)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return null

            val rotationDeg = readExifRotation(appCtx, sourceUri)
            val maxSide = maxOf(decoded.width, decoded.height)
            val scale = if (maxSide > MAX_STORED_EDGE_PX) {
                MAX_STORED_EDGE_PX.toFloat() / maxSide.toFloat()
            } else {
                1f
            }

            val finalBitmap = if (rotationDeg != 0f || scale < 0.99f) {
                val matrix = Matrix().apply {
                    if (scale < 0.99f) postScale(scale, scale)
                    if (rotationDeg != 0f) postRotate(rotationDeg)
                }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val fileName = "${stampId}.jpg"
            val destFile = File(stampsDir(appCtx), fileName)
            FileOutputStream(destFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }

            // Write compressed 280px disk thumbnail & warm in-memory LruCache immediately
            val thumbBitmap = writeCompressedThumbnail(appCtx, finalBitmap, fileName)
            if (thumbBitmap != null && thumbBitmap !== finalBitmap) {
                bitmapCache.put(cacheKeyFor(fileName, THUMB_MAX_EDGE_PX), thumbBitmap)
            }

            finalBitmap.recycle()

            // Clean up any stale temp camera captures
            cleanupTempCaptures(appCtx)
            fileName
        }.getOrNull()
    }

    fun loadStampBitmap(context: Context, fileName: String, maxDim: Int = 540): Bitmap? {
        if (fileName.isBlank()) return null
        val cacheKey = cacheKeyFor(fileName, maxDim)
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val appCtx = context.applicationContext

        // Fast path for grid/calendar thumbnails: read tiny compressed disk thumbnail first
        if (maxDim <= THUMB_MAX_EDGE_PX) {
            val thumbFile = File(thumbsDir(appCtx), fileName)
            if (thumbFile.exists()) {
                val thumbOpts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val fromThumb = runCatching {
                    BitmapFactory.decodeFile(thumbFile.absolutePath, thumbOpts)
                }.getOrNull()
                if (fromThumb != null) {
                    bitmapCache.put(cacheKey, fromThumb)
                    return fromThumb
                }
            }

            // Lazy migration for older stamps: downsample full image once & persist disk thumbnail
            val origFile = File(stampsDir(appCtx), fileName)
            if (!origFile.exists()) return null
            return runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(origFile.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                val sample = computeSampleSize(bounds.outWidth, bounds.outHeight, THUMB_MAX_EDGE_PX)
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val decoded = BitmapFactory.decodeFile(origFile.absolutePath, opts) ?: return null
                val compressedThumb = writeCompressedThumbnail(appCtx, decoded, fileName)
                val result = if (compressedThumb != null && compressedThumb !== decoded) {
                    decoded.recycle()
                    compressedThumb
                } else {
                    decoded
                }
                bitmapCache.put(cacheKey, result)
                result
            }.getOrNull()
        }

        val file = File(stampsDir(appCtx), fileName)
        if (!file.exists()) return null

        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val sample = computeSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.also { bmp ->
                bitmapCache.put(cacheKey, bmp)
            }
        }.getOrNull()
    }

    fun deleteStampPhoto(context: Context, fileName: String) {
        if (fileName.isBlank()) return
        runCatching {
            File(stampsDir(context), fileName).delete()
            File(thumbsDir(context), fileName).delete()
            val prefix = "${fileName}_"
            bitmapCache.snapshot().keys.forEach { key ->
                if (key.startsWith(prefix)) {
                    bitmapCache.remove(key)
                }
            }
        }
    }

    private fun readExifRotation(context: Context, uri: Uri): Float {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return 0f
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
    }

    private fun cleanupTempCaptures(context: Context) {
        runCatching {
            val cutoff = System.currentTimeMillis() - 10 * 60 * 1000L
            captureCacheDir(context).listFiles()?.forEach { file ->
                if (file.lastModified() < cutoff) file.delete()
            }
        }
    }
}

class StudyStampRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore = appContext.studyStampDataStore

    companion object {
        private val KEY_STAMPS_JSON = stringPreferencesKey("study_stamps_json")
        private val KEY_PINNED_STICKERS_JSON = stringPreferencesKey("pinned_stamp_stickers_json")
        private val KEY_REFLECTIONS_JSON = stringPreferencesKey("daily_reflections_json")
        private const val MAX_PINNED_STICKERS = 3
    }

    val stampsFlow: Flow<List<StudyStamp>> = dataStore.data.map { prefs ->
        decodeStamps(prefs[KEY_STAMPS_JSON])
            .sortedByDescending { it.createdAtMs }
    }

    val pinnedStickerIdsFlow: Flow<List<String>> = dataStore.data.map { prefs ->
        decodeStringList(prefs[KEY_PINNED_STICKERS_JSON])
    }

    val reflectionsFlow: Flow<Map<String, DailyReflection>> = dataStore.data.map { prefs ->
        decodeReflections(prefs[KEY_REFLECTIONS_JSON])
    }

    suspend fun saveReflection(reflection: DailyReflection) {
        dataStore.edit { prefs ->
            val current = decodeReflections(prefs[KEY_REFLECTIONS_JSON]).toMutableMap()
            current[reflection.dateIso] = reflection
            prefs[KEY_REFLECTIONS_JSON] = encodeReflections(current)
        }
    }

    suspend fun deleteReflection(dateIso: String) {
        dataStore.edit { prefs ->
            val current = decodeReflections(prefs[KEY_REFLECTIONS_JSON]).toMutableMap()
            current.remove(dateIso)
            prefs[KEY_REFLECTIONS_JSON] = encodeReflections(current)
        }
    }

    suspend fun togglePinnedSticker(badgeId: String): Boolean {
        var nowPinned = false
        dataStore.edit { prefs ->
            val current = decodeStringList(prefs[KEY_PINNED_STICKERS_JSON]).toMutableList()
            if (badgeId in current) {
                current.remove(badgeId)
                nowPinned = false
            } else {
                if (current.size >= MAX_PINNED_STICKERS) {
                    current.removeAt(0)
                }
                current.add(badgeId)
                nowPinned = true
            }
            prefs[KEY_PINNED_STICKERS_JSON] = encodeStringList(current)
        }
        return nowPinned
    }

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStringList(list: List<String>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr.toString()
    }

    suspend fun addStamp(stamp: StudyStamp) {
        dataStore.edit { prefs ->
            val current = decodeStamps(prefs[KEY_STAMPS_JSON]).toMutableList()
            current.add(0, stamp)
            prefs[KEY_STAMPS_JSON] = encodeStamps(current)
        }
    }

    suspend fun deleteStamp(stampId: String) {
        var removedFileName: String? = null
        dataStore.edit { prefs ->
            val current = decodeStamps(prefs[KEY_STAMPS_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.id == stampId }
            if (idx >= 0) {
                removedFileName = current[idx].photoFileName
                current.removeAt(idx)
                prefs[KEY_STAMPS_JSON] = encodeStamps(current)
            }
        }
        removedFileName?.let { StudyStampPhotoStore.deleteStampPhoto(appContext, it) }
    }

    private fun decodeStamps(raw: String?): List<StudyStamp> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val dateIso = obj.optString("dateIso")
                    if (id.isNotBlank() && dateIso.isNotBlank()) {
                        add(
                            StudyStamp(
                                id = id,
                                dateIso = dateIso,
                                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                                durationMinutes = obj.optInt("durationMinutes", 25).coerceIn(1, 600),
                                subject = obj.optString("subject", "Revision").ifBlank { "Revision" },
                                chapterTag = obj.optString("chapterTag", "").take(48),
                                note = obj.optString("note", "").take(100),
                                photoFileName = obj.optString("photoFileName", ""),
                                photoFilterId = obj.optString("photoFilterId", StampPhotoFilter.ORIGINAL.id),
                                inkColorId = obj.optString("inkColorId", StampInkColor.CRIMSON.id)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStamps(list: List<StudyStamp>): String {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("dateIso", s.dateIso)
                    put("createdAtMs", s.createdAtMs)
                    put("durationMinutes", s.durationMinutes)
                    put("subject", s.subject)
                    put("chapterTag", s.chapterTag)
                    put("note", s.note)
                    put("photoFileName", s.photoFileName)
                    put("photoFilterId", s.photoFilterId)
                    put("inkColorId", s.inkColorId)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeReflections(raw: String?): Map<String, DailyReflection> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val dateIso = obj.optString("dateIso")
                    if (dateIso.isNotBlank()) {
                        put(
                            dateIso,
                            DailyReflection(
                                dateIso = dateIso,
                                moodId = obj.optString("moodId", ReflectionMood.FOCUSED.id),
                                winText = obj.optString("winText", "").take(140),
                                updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeReflections(map: Map<String, DailyReflection>): String {
        val arr = JSONArray()
        map.values.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("dateIso", r.dateIso)
                    put("moodId", r.moodId)
                    put("winText", r.winText)
                    put("updatedAtMs", r.updatedAtMs)
                }
            )
        }
        return arr.toString()
    }
}
