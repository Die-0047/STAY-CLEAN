package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object ProfileAvatarStore {
    private const val AVATAR_FILE_NAME = "profile_avatar.jpg"
    private const val MAX_AVATAR_PX = 512

    @Volatile
    private var cachedVersion: Long = -1L

    @Volatile
    private var cachedBitmap: Bitmap? = null

    fun avatarFile(context: Context): File = File(context.applicationContext.filesDir, AVATAR_FILE_NAME)

    fun saveAvatarFromUri(context: Context, sourceUri: Uri): Long? {
        val appContext = context.applicationContext
        val decoded = decodeSampledBitmap(appContext, sourceUri, MAX_AVATAR_PX) ?: return null
        val square = centerCropSquare(decoded, MAX_AVATAR_PX)
        if (square !== decoded) {
            decoded.recycle()
        }

        val target = avatarFile(appContext)
        val saved = runCatching {
            FileOutputStream(target).use { out ->
                square.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
        }.getOrDefault(false)

        if (!saved) {
            square.recycle()
            return null
        }

        val version = System.currentTimeMillis()
        cachedBitmap = square
        cachedVersion = version
        return version
    }

    fun loadAvatarBitmap(context: Context, version: Long): Bitmap? {
        if (version <= 0L) return null
        if (cachedVersion == version && cachedBitmap != null && cachedBitmap?.isRecycled == false) {
            return cachedBitmap
        }
        val file = avatarFile(context)
        if (!file.exists()) return null
        val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        cachedBitmap = bmp
        cachedVersion = version
        return bmp
    }

    fun clearAvatar(context: Context) {
        runCatching { avatarFile(context).delete() }
        cachedBitmap = null
        cachedVersion = 0L
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxDim && bounds.outHeight / (sample * 2) >= maxDim) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull()
    }

    private fun centerCropSquare(src: Bitmap, maxDim: Int): Bitmap {
        val side = minOf(src.width, src.height)
        val left = (src.width - side) / 2
        val top = (src.height - side) / 2
        val cropped = Bitmap.createBitmap(src, left, top, side, side)
        if (side <= maxDim) return cropped
        val scaled = Bitmap.createScaledBitmap(cropped, maxDim, maxDim, true)
        if (scaled !== cropped) {
            cropped.recycle()
        }
        return scaled
    }
}
