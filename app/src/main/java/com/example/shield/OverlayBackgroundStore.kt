package com.example.shield

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.example.data.BUILT_IN_WALLPAPERS
import java.io.File
import java.io.FileOutputStream

/**
 * Safely manages the custom Focus Overlay background image in app-internal storage
 * (`filesDir/overlay_bg.jpg`) with:
 *  - EXIF orientation correction so portrait camera photos are saved upright
 *  - BitmapFactory downsampling to prevent OOM on high-res photos
 *  - In-memory caching keyed by (mode, file.lastModified()) so AccessibilityService
 *    never decodes synchronously on the main thread when an app opens
 *  - No manual bitmap.recycle() on cached/displayed bitmaps to avoid detach race crashes
 */
object OverlayBackgroundStore {
    const val MODE_DEFAULT_MINT = "default_mint"
    const val MODE_CUSTOM_PHOTO = "custom_photo"
    const val MODE_WALLPAPER_PREFIX = "wallpaper_"

    private const val FILE_NAME = "overlay_bg.jpg"
    private const val MAX_DIM_WIDTH = 1080
    private const val MAX_DIM_HEIGHT = 1920

    private val cacheLock = Any()
    private var cachedMode: String? = null
    private var cachedLastModified: Long = -1L
    private var cachedBitmap: Bitmap? = null

    fun getCustomImageFile(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)

    fun hasCustomImage(context: Context): Boolean {
        val file = getCustomImageFile(context)
        return file.exists() && file.length() > 0L
    }

    fun deleteCustomImage(context: Context): Boolean {
        invalidateCache()
        val file = getCustomImageFile(context)
        return if (file.exists()) file.delete() else true
    }

    fun invalidateCache() {
        synchronized(cacheLock) {
            cachedMode = null
            cachedLastModified = -1L
            cachedBitmap = null
        }
    }

    /**
     * Copies, downsamples, and EXIF-rotates a user-selected image URI into app-internal `overlay_bg.jpg`.
     * Call on Dispatchers.IO.
     */
    fun saveFromUri(context: Context, uri: Uri): Boolean {
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver

        return runCatching {
            val orientation = resolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            } ?: return false

            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return false

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(
                    boundsOptions.outWidth,
                    boundsOptions.outHeight,
                    MAX_DIM_WIDTH,
                    MAX_DIM_HEIGHT
                )
                inPreferredConfig = Bitmap.Config.RGB_565
            }

            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return false

            val upright = applyExifOrientation(decoded, orientation)
            val targetFile = getCustomImageFile(appContext)
            FileOutputStream(targetFile).use { fos ->
                upright.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                fos.flush()
            }

            // Refresh memory cache with the newly saved upright bitmap
            synchronized(cacheLock) {
                cachedMode = MODE_CUSTOM_PHOTO
                cachedLastModified = targetFile.lastModified()
                cachedBitmap = upright
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Returns the already-cached Bitmap immediately (non-blocking, safe for main thread).
     */
    fun getCachedBitmapIfFresh(context: Context, mode: String): Bitmap? {
        if (mode == MODE_DEFAULT_MINT) return null
        val expectedModified = if (mode == MODE_CUSTOM_PHOTO) {
            val file = getCustomImageFile(context)
            if (!file.exists()) return null
            file.lastModified()
        } else {
            0L
        }
        synchronized(cacheLock) {
            return if (cachedMode == mode && cachedLastModified == expectedModified) {
                cachedBitmap?.takeIf { !it.isRecycled }
            } else {
                null
            }
        }
    }

    /**
     * Loads and caches the background bitmap on a background thread (call on Dispatchers.IO).
     * Reuses the cached bitmap whenever (mode, file.lastModified()) hasn't changed.
     */
    fun loadOrGetCachedBackground(
        context: Context,
        mode: String,
        reqWidth: Int = MAX_DIM_WIDTH,
        reqHeight: Int = MAX_DIM_HEIGHT
    ): Bitmap? {
        if (mode == MODE_DEFAULT_MINT) {
            invalidateCache()
            return null
        }

        getCachedBitmapIfFresh(context, mode)?.let { return it }

        val appContext = context.applicationContext
        val (freshBmp, stamp) = when {
            mode == MODE_CUSTOM_PHOTO -> {
                val file = getCustomImageFile(appContext)
                if (!file.exists() || file.length() <= 0L) return null
                decodeSampledFile(file.absolutePath, reqWidth, reqHeight) to file.lastModified()
            }
            mode.startsWith(MODE_WALLPAPER_PREFIX) -> {
                val wpId = mode.removePrefix(MODE_WALLPAPER_PREFIX)
                val drawableRes = BUILT_IN_WALLPAPERS.firstOrNull { it.id == wpId }?.drawableRes
                    ?: return null
                decodeSampledResource(appContext, drawableRes, reqWidth, reqHeight) to 0L
            }
            else -> return null
        }

        synchronized(cacheLock) {
            cachedMode = mode
            cachedLastModified = stamp
            cachedBitmap = freshBmp
        }
        return freshBmp
    }

    /**
     * Lightweight thumbnail decoder for Compose preview cards (does not overwrite full-res overlay cache).
     */
    fun decodePreviewThumbnail(
        context: Context,
        mode: String,
        reqWidth: Int = 360,
        reqHeight: Int = 520
    ): Bitmap? {
        val appContext = context.applicationContext
        return when {
            mode == MODE_CUSTOM_PHOTO -> {
                val file = getCustomImageFile(appContext)
                if (!file.exists() || file.length() <= 0L) return null
                decodeSampledFile(file.absolutePath, reqWidth, reqHeight)
            }
            mode.startsWith(MODE_WALLPAPER_PREFIX) -> {
                val wpId = mode.removePrefix(MODE_WALLPAPER_PREFIX)
                val drawableRes = BUILT_IN_WALLPAPERS.firstOrNull { it.id == wpId }?.drawableRes
                    ?: return null
                decodeSampledResource(appContext, drawableRes, reqWidth, reqHeight)
            }
            else -> null
        }
    }

    fun wallpaperModeFor(wallpaperId: String): String = "$MODE_WALLPAPER_PREFIX$wallpaperId"

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun decodeSampledFile(path: String, reqWidth: Int, reqHeight: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, reqWidth, reqHeight)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(path, opts)
    }.getOrNull()

    private fun decodeSampledResource(
        context: Context,
        resId: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, reqWidth, reqHeight)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeResource(context.resources, resId, opts)
    }.getOrNull()

    private fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (rawHeight > reqHeight || rawWidth > reqWidth) {
            val halfHeight = rawHeight / 2
            val halfWidth = rawWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
