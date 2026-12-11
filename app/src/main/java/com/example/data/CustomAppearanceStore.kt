package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class CustomWallpaperItem(
    val id: String,
    val title: String,
    val fileName: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class CustomThemePreset(
    val id: String,
    val name: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val tertiaryHex: Long = 0xFF34D399L,
    val cardAlpha: Float = 0.78f,
    val custom: Boolean = false
)

val BUILT_IN_THEME_PRESETS: List<CustomThemePreset> = listOf(
    CustomThemePreset(
        id = "cyber_cyan",
        name = "Command Cyan",
        primaryHex = 0xFF22D3EEL,
        secondaryHex = 0xFFFBBF24L,
        tertiaryHex = 0xFF34D399L,
        cardAlpha = 0.78f,
        custom = false
    ),
    CustomThemePreset(
        id = "emerald_focus",
        name = "Forest Focus",
        primaryHex = 0xFF10B981L,
        secondaryHex = 0xFF38BDF8L,
        tertiaryHex = 0xFFFBBF24L,
        cardAlpha = 0.78f,
        custom = false
    ),
    CustomThemePreset(
        id = "amber_sunset",
        name = "Solar Gold",
        primaryHex = 0xFFF59E0BL,
        secondaryHex = 0xFFFB7185L,
        tertiaryHex = 0xFF34D399L,
        cardAlpha = 0.80f,
        custom = false
    ),
    CustomThemePreset(
        id = "crimson_drive",
        name = "Crimson Drive",
        primaryHex = 0xFFFB7185L,
        secondaryHex = 0xFFFBBF24L,
        tertiaryHex = 0xFF38BDF8L,
        cardAlpha = 0.80f,
        custom = false
    ),
    CustomThemePreset(
        id = "royal_indigo",
        name = "Electric Violet",
        primaryHex = 0xFFA78BFAL,
        secondaryHex = 0xFF22D3EEL,
        tertiaryHex = 0xFF34D399L,
        cardAlpha = 0.78f,
        custom = false
    )
)

/**
 * Manages user-uploaded app wallpapers in private internal storage (`filesDir/custom_wallpapers`)
 * with EXIF rotation correction, safe downsampling, in-memory caching, and dominant palette extraction.
 */
object CustomWallpaperStore {
    private const val DIR_NAME = "custom_wallpapers"
    private const val MAX_WIDTH = 1440
    private const val MAX_HEIGHT = 2560

    private val cacheLock = Any()
    private val bitmapCache = LinkedHashMap<String, Bitmap>(6, 0.75f, true)

    private fun dir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    fun getFile(context: Context, fileName: String): File =
        File(dir(context), fileName)

    fun saveFromUri(context: Context, uri: Uri): CustomWallpaperItem? {
        val appCtx = context.applicationContext
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appCtx.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > MAX_WIDTH * 2 ||
                (bounds.outHeight / sampleSize) > MAX_HEIGHT * 2
            ) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = appCtx.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null

            val rotationDeg = appCtx.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f

            val maxSide = maxOf(decoded.width, decoded.height)
            val targetMax = maxOf(MAX_WIDTH, MAX_HEIGHT)
            val scale = if (maxSide > targetMax) targetMax.toFloat() / maxSide.toFloat() else 1f

            val upright = if (rotationDeg != 0f || scale < 1f) {
                val matrix = Matrix().apply {
                    if (scale < 1f) postScale(scale, scale)
                    if (rotationDeg != 0f) postRotate(rotationDeg)
                }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val id = "cwp_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            val fileName = "$id.jpg"
            val outFile = getFile(appCtx, fileName)
            FileOutputStream(outFile).use { fos ->
                upright.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }

            synchronized(cacheLock) {
                bitmapCache[fileName] = upright
                while (bitmapCache.size > 4) {
                    val oldestKey = bitmapCache.entries.firstOrNull()?.key ?: break
                    bitmapCache.remove(oldestKey)
                }
            }

            val title = resolveFileName(appCtx, uri).take(28).ifBlank { "My Wallpaper" }
            CustomWallpaperItem(
                id = id,
                title = title,
                fileName = fileName,
                createdAtMs = System.currentTimeMillis()
            )
        }.getOrNull()
    }

    fun loadBitmap(context: Context, fileName: String): Bitmap? {
        synchronized(cacheLock) {
            val cached = bitmapCache[fileName]
            if (cached != null && !cached.isRecycled) return cached
        }
        val file = getFile(context, fileName)
        if (!file.exists() || file.length() <= 0L) return null
        val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        synchronized(cacheLock) {
            bitmapCache[fileName] = decoded
            while (bitmapCache.size > 4) {
                val oldestKey = bitmapCache.entries.firstOrNull()?.key ?: break
                bitmapCache.remove(oldestKey)
            }
        }
        return decoded
    }

    fun loadThumbnail(context: Context, fileName: String, reqWidth: Int = 260, reqHeight: Int = 380): Bitmap? {
        val file = getFile(context, fileName)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var inSample = 1
            while ((bounds.outWidth / inSample) > reqWidth * 2 &&
                (bounds.outHeight / inSample) > reqHeight * 2
            ) {
                inSample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = inSample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun deleteFile(context: Context, fileName: String) {
        synchronized(cacheLock) {
            bitmapCache.remove(fileName)
        }
        runCatching { getFile(context, fileName).delete() }
    }

    /**
     * Samples vibrant primary & secondary accent colors from a custom wallpaper photo
     * so the user can generate a matching theme in 1 tap.
     */
    fun extractMatchingTheme(context: Context, item: CustomWallpaperItem): CustomThemePreset? {
        val thumb = loadThumbnail(context, item.fileName, reqWidth = 96, reqHeight = 96) ?: return null
        val hsv = FloatArray(3)
        val hueBuckets = IntArray(12)
        val hueBestSat = FloatArray(12)
        val hueBestColor = IntArray(12)

        for (y in 0 until thumb.height step 2) {
            for (x in 0 until thumb.width step 2) {
                val pixel = thumb.getPixel(x, y)
                AndroidColor.colorToHSV(pixel, hsv)
                val sat = hsv[1]
                val value = hsv[2]
                if (sat >= 0.28f && value in 0.25f..0.96f) {
                    val bucket = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                    hueBuckets[bucket]++
                    if (sat * value > hueBestSat[bucket]) {
                        hueBestSat[bucket] = sat * value
                        // Boost vibrancy slightly so UI accents stay crisp on dark/light cards
                        val boosted = floatArrayOf(
                            hsv[0],
                            hsv[1].coerceIn(0.58f, 0.90f),
                            hsv[2].coerceIn(0.75f, 0.96f)
                        )
                        hueBestColor[bucket] = AndroidColor.HSVToColor(boosted)
                    }
                }
            }
        }
        thumb.recycle()

        val sortedBuckets = (0 until 12)
            .filter { hueBuckets[it] > 0 && hueBestColor[it] != 0 }
            .sortedByDescending { hueBuckets[it] }

        val primaryInt = sortedBuckets.firstOrNull()?.let { hueBestColor[it] } ?: 0xFF22D3EE.toInt()
        val secondaryBucket = sortedBuckets.drop(1).firstOrNull { candidate ->
            val first = sortedBuckets.first()
            val diff = kotlin.math.abs(candidate - first)
            minOf(diff, 12 - diff) >= 2
        } ?: sortedBuckets.getOrNull(1)
        val secondaryInt = secondaryBucket?.let { hueBestColor[it] } ?: 0xFFFBBF24.toInt()

        return CustomThemePreset(
            id = "cth_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            name = "${item.title.take(16)} Theme",
            primaryHex = primaryInt.toLong() and 0xFFFFFFFFL,
            secondaryHex = secondaryInt.toLong() and 0xFFFFFFFFL,
            tertiaryHex = 0xFF34D399L,
            cardAlpha = 0.78f,
            custom = true
        )
    }

    /**
     * Parses an uploaded theme JSON file (`{ "name": "...", "primaryHex": "#22D3EE", "secondaryHex": "#FBBF24", "cardAlpha": 0.78 }`).
     */
    fun importThemeFromJsonUri(context: Context, uri: Uri): CustomThemePreset? {
        return runCatching {
            val text = context.applicationContext.contentResolver
                .openInputStream(uri)
                ?.bufferedReader()
                ?.use { it.readText() }
                ?.take(8192)
                ?: return null

            val obj = JSONObject(text)
            val name = obj.optString("name").trim().take(28).ifBlank { "Uploaded Theme" }
            val primary = parseHexColorToLong(obj.optString("primaryHex"))
                ?: obj.optLong("primaryHex", 0L).takeIf { it != 0L }
                ?: return null
            val secondary = parseHexColorToLong(obj.optString("secondaryHex"))
                ?: obj.optLong("secondaryHex", 0L).takeIf { it != 0L }
                ?: 0xFFFBBF24L
            val tertiary = parseHexColorToLong(obj.optString("tertiaryHex"))
                ?: obj.optLong("tertiaryHex", 0L).takeIf { it != 0L }
                ?: 0xFF34D399L
            val alpha = obj.optDouble("cardAlpha", 0.78).toFloat().coerceIn(0.50f, 0.94f)

            CustomThemePreset(
                id = "cth_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                name = name,
                primaryHex = primary,
                secondaryHex = secondary,
                tertiaryHex = tertiary,
                cardAlpha = alpha,
                custom = true
            )
        }.getOrNull()
    }

    fun exportThemeToJson(theme: CustomThemePreset): String {
        return JSONObject().apply {
            put("name", theme.name)
            put("primaryHex", formatColorHex(theme.primaryHex))
            put("secondaryHex", formatColorHex(theme.secondaryHex))
            put("tertiaryHex", formatColorHex(theme.tertiaryHex))
            put("cardAlpha", theme.cardAlpha.toDouble())
        }.toString(2)
    }

    fun parseHexColorToLong(raw: String?): Long? {
        val cleaned = raw?.trim()?.removePrefix("#")?.removePrefix("0x")?.removePrefix("0X") ?: return null
        if (cleaned.length != 6 && cleaned.length != 8) return null
        val full = if (cleaned.length == 6) "FF$cleaned" else cleaned
        return full.toLongOrNull(16)
    }

    fun formatColorHex(argb: Long): String {
        val rgb = argb and 0xFFFFFFL
        return "#%06X".format(rgb)
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val raw = cursor.getString(0) ?: "My Wallpaper"
                        raw.substringBeforeLast(".").ifBlank { raw }
                    } else {
                        "My Wallpaper"
                    }
                } ?: "My Wallpaper"
        } catch (_: Exception) {
            "My Wallpaper"
        }
    }
}
