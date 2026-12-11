package com.example.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.data.StampAchievementBadge
import com.example.data.StampPhotoFilter
import com.example.data.StudyStamp
import com.example.data.StudyStampPhotoStore
import com.example.data.subjectAccentHex
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale

/**
 * Renders an aesthetic vintage 1080x1520 Monthly Stamp Book Poster with optional
 * 1-tap desk photo privacy blur, and exports to Gallery via zero-permission MediaStore (API 29+)
 * or Share Sheet via FileProvider.
 */
object MonthlyStampPosterRenderer {
    private const val POSTER_W = 1080
    private const val POSTER_H = 1520

    fun renderPosterBitmap(
        context: Context,
        year: Int,
        monthZeroIndexed: Int,
        monthTitle: String,
        monthStamps: List<StudyStamp>,
        pinnedStickers: List<StampAchievementBadge>,
        effectiveStreakDays: Int,
        blurPhotosForPrivacy: Boolean
    ): Bitmap {
        val bmp = Bitmap.createBitmap(POSTER_W, POSTER_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // Warm parchment journal paper backdrop
        canvas.drawColor(0xFFFAF4E6.toInt())

        // Outer editorial frame
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD2C3A3.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawRoundRect(RectF(32f, 32f, POSTER_W - 32f, POSTER_H - 32f), 28f, 28f, borderPaint)
        val innerDashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD2C3A3.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
        canvas.drawRoundRect(RectF(46f, 46f, POSTER_W - 46f, POSTER_H - 46f), 20f, 20f, innerDashPaint)

        // Header typography
        val eyebrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6B5E4A.toInt()
            textSize = 24f
            letterSpacing = 0.18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("ASPECT TRACKER • STUDY STAMP BOOK", 76f, 110f, eyebrowPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1F2430.toInt()
            textSize = 58f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(monthTitle.uppercase(Locale.ENGLISH), 76f, 178f, titlePaint)

        val studiedDays = monthStamps.map { it.dateIso }.distinct().size
        val totalMins = monthStamps.sumOf { it.durationMinutes }

        // Angled rubber-ink Month Status Stamp at top-right
        val (statusLabel, statusInk) = when {
            studiedDays >= 15 -> "MASTER PAGE" to 0xFFB45309.toInt()
            studiedDays >= 7 -> "ON A ROLL" to 0xFF047857.toInt()
            studiedDays >= 1 -> "ACTIVE PAGE" to 0xFF0369A1.toInt()
            else -> "OPEN PAGE" to 0xFF64748B.toInt()
        }
        canvas.save()
        canvas.rotate(-9f, 885f, 140f)
        val stampRect = RectF(745f, 102f, 1005f, 174f)
        val stampFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (statusInk and 0x00FFFFFF) or 0x1F000000
        }
        val stampStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = statusInk
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawRoundRect(stampRect, 14f, 14f, stampFill)
        canvas.drawRoundRect(stampRect, 14f, 14f, stampStroke)
        val statusTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = statusInk
            textSize = 26f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(statusLabel, stampRect.centerX(), stampRect.centerY() + 10f, statusTextPaint)
        canvas.restore()

        // KPI Ribbon (4 stats)
        val kpiValues = listOf(
            formatMinutesAsHoursMins(totalMins) to "FOCUS TIME",
            "$studiedDays" to "DAYS STUDIED",
            "${monthStamps.size}" to "STAMPS",
            "${effectiveStreakDays}d" to "BEST STREAK"
        )
        val kpiTop = 212f
        val kpiH = 104f
        val kpiGap = 18f
        val kpiW = (POSTER_W - 152f - kpiGap * 3) / 4f
        val kpiBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2E9D5.toInt() }
        val kpiValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1F2430.toInt()
            textSize = 36f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val kpiLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6B5E4A.toInt()
            textSize = 18f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        kpiValues.forEachIndexed { idx, (value, label) ->
            val left = 76f + idx * (kpiW + kpiGap)
            val rect = RectF(left, kpiTop, left + kpiW, kpiTop + kpiH)
            canvas.drawRoundRect(rect, 18f, 18f, kpiBgPaint)
            canvas.drawText(value, rect.centerX(), rect.top + 52f, kpiValPaint)
            canvas.drawText(label, rect.centerX(), rect.top + 84f, kpiLblPaint)
        }

        // Weekday Headers
        val weekdays = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
        val gridLeft = 76f
        val gridW = POSTER_W - 152f
        val cellGap = 12f
        val cellW = (gridW - cellGap * 6) / 7f
        val cellH = cellW * 1.12f
        val headerY = 360f
        val dayHdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6B5E4A.toInt()
            textSize = 20f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        weekdays.forEachIndexed { col, name ->
            val cx = gridLeft + col * (cellW + cellGap) + cellW / 2f
            canvas.drawText(name, cx, headerY, dayHdrPaint)
        }

        // Build calendar day cells
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroIndexed)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val leadingBlanks = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val stampsByDate = monthStamps.groupBy { it.dateIso }

        val emptyCellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF3EBDA.toInt() }
        val stampWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val dayNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8C7E66.toInt()
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val gridTop = 380f
        val rowsCount = ((leadingBlanks + maxDay + 6) / 7).coerceIn(4, 6)

        for (day in 1..maxDay) {
            val slot = leadingBlanks + (day - 1)
            val row = slot / 7
            val col = slot % 7
            val x = gridLeft + col * (cellW + cellGap)
            val y = gridTop + row * (cellH + cellGap)
            val cellRect = RectF(x, y, x + cellW, y + cellH)
            val iso = String.format(Locale.US, "%04d-%02d-%02d", year, monthZeroIndexed + 1, day)
            val dayStamps = stampsByDate[iso].orEmpty()

            if (dayStamps.isEmpty()) {
                canvas.drawRoundRect(cellRect, 14f, 14f, emptyCellPaint)
                canvas.drawText(day.toString(), cellRect.centerX(), cellRect.centerY() + 8f, dayNumPaint)
            } else {
                val latest = dayStamps.first()
                canvas.drawRoundRect(cellRect, 12f, 12f, stampWhitePaint)
                canvas.drawRoundRect(cellRect, 12f, 12f, borderPaint)

                // Subject color accent top bar
                val subjPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = subjectAccentHex(latest.subject).toInt()
                }
                canvas.drawRoundRect(
                    RectF(x + 8f, y + 8f, x + cellW - 8f, y + 16f),
                    4f,
                    4f,
                    subjPaint
                )

                val photoRect = RectF(x + 8f, y + 20f, x + cellW - 8f, y + cellH - 26f)
                val rawPhoto = StudyStampPhotoStore.loadStampBitmap(context, latest.photoFileName, maxDim = 220)
                if (rawPhoto != null) {
                    val drawBmp = if (blurPhotosForPrivacy) {
                        createPrivacyBlurBitmap(rawPhoto)
                    } else {
                        rawPhoto
                    }
                    val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        colorFilter = androidFilterFor(latest.photoFilter())
                    }
                    val srcRect = centerCropSrcRect(drawBmp.width, drawBmp.height, photoRect.width(), photoRect.height())
                    canvas.drawBitmap(drawBmp, srcRect, photoRect, photoPaint)
                    if (blurPhotosForPrivacy && drawBmp !== rawPhoto) {
                        drawBmp.recycle()
                    }
                } else {
                    canvas.drawRect(photoRect, subjPaint)
                }

                // Bottom day + minutes micro caption
                val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF1F2430.toInt()
                    textSize = 16f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val dayMins = dayStamps.sumOf { it.durationMinutes }
                canvas.drawText("$day • ${dayMins}m", cellRect.centerX(), y + cellH - 8f, capPaint)

                // Stack badge if > 1 session on this day
                if (dayStamps.size > 1) {
                    val badgeCx = x + cellW - 14f
                    val badgeCy = y + 16f
                    val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF59E0B.toInt() }
                    canvas.drawCircle(badgeCx, badgeCy, 15f, badgeBg)
                    val badgeTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFF0F172A.toInt()
                        textSize = 18f
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    }
                    canvas.drawText("${dayStamps.size}", badgeCx, badgeCy + 6f, badgeTxt)
                }
            }
        }

        // Section below calendar: Subject Breakdown Stacked Bar + Pinned Milestone Stickers
        val afterGridY = (gridTop + rowsCount * (cellH + cellGap) + 28f).coerceAtMost(1190f)

        // Subject Breakdown Bar
        val subjectStats = monthStamps
            .groupBy { it.subject }
            .map { (sub, list) -> sub to list.sumOf { it.durationMinutes } }
            .sortedByDescending { it.second }

        val secHdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6B5E4A.toInt()
            textSize = 20f
            letterSpacing = 0.12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("SUBJECT BREAKDOWN", 76f, afterGridY, secHdrPaint)

        val barTop = afterGridY + 16f
        val barH = 26f
        val barRect = RectF(76f, barTop, POSTER_W - 76f, barTop + barH)
        canvas.drawRoundRect(barRect, 13f, 13f, kpiBgPaint)
        if (totalMins > 0 && subjectStats.isNotEmpty()) {
            var curX = 76f
            subjectStats.forEach { (sub, mins) ->
                val segW = (mins.toFloat() / totalMins.toFloat()) * (POSTER_W - 152f)
                val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = subjectAccentHex(sub).toInt()
                }
                canvas.drawRect(curX, barTop, (curX + segW).coerceAtMost(POSTER_W - 76f), barTop + barH, segPaint)
                curX += segW
            }
        }

        val legendY = barTop + 54f
        val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1F2430.toInt()
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val legendText = if (subjectStats.isEmpty()) {
            "No stamped sessions logged yet for $monthTitle"
        } else {
            subjectStats.take(4).joinToString("   •   ") { (sub, mins) ->
                "$sub ${formatMinutesAsHoursMins(mins)}"
            }
        }
        canvas.drawText(legendText, 76f, legendY, legendPaint)

        // Pinned Milestone Stickers Strip
        val stickersY = legendY + 56f
        if (pinnedStickers.isNotEmpty()) {
            canvas.drawText("EARNED MILESTONE STICKERS", 76f, stickersY, secHdrPaint)
            val pillTop = stickersY + 18f
            var sx = 76f
            pinnedStickers.take(3).forEach { badge ->
                val badgeColor = badge.primaryColorHex.toInt()
                val pillRect = RectF(sx, pillTop, sx + 290f, pillTop + 66f)
                val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeColor }
                canvas.drawRoundRect(pillRect, 33f, 33f, pillBg)
                val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFFFFBF2.toInt()
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                }
                canvas.drawRoundRect(pillRect, 33f, 33f, pillStroke)
                val pillTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFFFFFFF.toInt()
                    textSize = 22f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                canvas.drawText(badge.title, pillRect.centerX(), pillRect.centerY() + 8f, pillTxt)
                sx += 312f
            }
        }

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8C7E66.toInt()
            textSize = 20f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val privacyTag = if (blurPhotosForPrivacy) " • Desk Photos Privacy-Blurred" else ""
        canvas.drawText(
            "Aspect Tracker Study Stamp Book$privacyTag",
            POSTER_W / 2f,
            POSTER_H - 68f,
            footerPaint
        )

        return bmp
    }

    /**
     * Zero-permission MediaStore gallery save on Android 10+ (Play Policy compliant).
     */
    fun savePosterToGallery(context: Context, bitmap: Bitmap, fileSlug: String): Boolean {
        val fileName = "AspectStampBook_${fileSlug}_${System.currentTimeMillis() % 10000}.png"
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Aspect Tracker")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: return false
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                // Save into app-private external pictures directory on older APIs (zero permissions needed)
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                true
            }
        }.getOrDefault(false)
    }

    fun sharePosterViaIntent(context: Context, bitmap: Bitmap, fileSlug: String): Boolean {
        return runCatching {
            val cacheDir = File(context.cacheDir, "poster_exports").apply { if (!exists()) mkdirs() }
            val file = File(cacheDir, "AspectStampBook_${fileSlug}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "My Aspect Tracker Study Stamp Book ($fileSlug)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Monthly Stamp Poster"))
            true
        }.getOrDefault(false)
    }

    /**
     * Soft-blur privacy wash by downscaling to 10x10 and scaling cleanly back up with bilinear filtering.
     */
    private fun createPrivacyBlurBitmap(src: Bitmap): Bitmap {
        val tiny = Bitmap.createScaledBitmap(src, 10, 10, true)
        val blurred = Bitmap.createScaledBitmap(tiny, src.width.coerceAtMost(180), src.height.coerceAtMost(180), true)
        tiny.recycle()
        return blurred
    }

    private fun centerCropSrcRect(srcW: Int, srcH: Int, dstW: Float, dstH: Float): Rect {
        val srcAspect = srcW.toFloat() / srcH.toFloat().coerceAtLeast(1f)
        val dstAspect = dstW / dstH.coerceAtLeast(1f)
        return if (srcAspect > dstAspect) {
            val newW = (srcH * dstAspect).toInt().coerceIn(1, srcW)
            val left = (srcW - newW) / 2
            Rect(left, 0, left + newW, srcH)
        } else {
            val newH = (srcW / dstAspect).toInt().coerceIn(1, srcH)
            val top = (srcH - newH) / 2
            Rect(0, top, srcW, top + newH)
        }
    }

    private fun androidFilterFor(filter: StampPhotoFilter): ColorMatrixColorFilter? = when (filter) {
        StampPhotoFilter.ORIGINAL -> null
        StampPhotoFilter.WARM_FILM -> ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    1.10f, 0.05f, 0.00f, 0f, 10f,
                    0.02f, 1.03f, 0.00f, 0f, 4f,
                    0.00f, 0.00f, 0.88f, 0f, -6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        StampPhotoFilter.SEPIA_JOURNAL -> ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 6f,
                    0.349f, 0.686f, 0.168f, 0f, 2f,
                    0.272f, 0.534f, 0.131f, 0f, -4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        StampPhotoFilter.CRISP_BW -> ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    0.33f, 0.59f, 0.11f, 0f, -8f,
                    0.33f, 0.59f, 0.11f, 0f, -8f,
                    0.33f, 0.59f, 0.11f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
}

@Composable
fun MonthlyPosterExportDialog(
    year: Int,
    monthZeroIndexed: Int,
    monthTitle: String,
    monthStamps: List<StudyStamp>,
    pinnedStickers: List<StampAchievementBadge>,
    effectiveStreakDays: Int,
    onResultToast: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extras = LocalAspectColors.current

    var blurForPrivacy by remember { mutableStateOf(false) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewImage by remember { mutableStateOf<ImageBitmap?>(null) }
    var isRendering by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }

    val fileSlug = remember(year, monthZeroIndexed) {
        String.format(Locale.US, "%04d_%02d", year, monthZeroIndexed + 1)
    }

    LaunchedEffect(year, monthZeroIndexed, monthStamps, pinnedStickers, effectiveStreakDays, blurForPrivacy) {
        isRendering = true
        val bmp = withContext(Dispatchers.IO) {
            MonthlyStampPosterRenderer.renderPosterBitmap(
                context = context,
                year = year,
                monthZeroIndexed = monthZeroIndexed,
                monthTitle = monthTitle,
                monthStamps = monthStamps,
                pinnedStickers = pinnedStickers,
                effectiveStreakDays = effectiveStreakDays,
                blurPhotosForPrivacy = blurForPrivacy
            )
        }
        renderedBitmap = bmp
        previewImage = bmp.asImageBitmap()
        isRendering = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extras.glassBorder),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp)
                .heightIn(max = 760.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Monthly Stamp Poster",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Save or share your $monthTitle progress card",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = extras.mutedText
                        )
                    }
                }

                // Live Rendered Poster Preview
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1080f / 1520f)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    val img = previewImage
                    if (isRendering || img == null) {
                        CircularProgressIndicator(color = extras.amberAccent)
                    } else {
                        Image(
                            bitmap = img,
                            contentDescription = "Monthly Stamp Book Poster preview for $monthTitle",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // 1-Tap Privacy Blur Toggle
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = extras.inputSurface,
                    border = BorderStroke(1.dp, extras.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PrivacyTip,
                                contentDescription = null,
                                tint = extras.emeraldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Blur Desk Photos for Privacy",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "Softly blurs personal notes before saving or sharing",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedText
                                )
                            }
                        }
                        Switch(
                            checked = blurForPrivacy,
                            onCheckedChange = { blurForPrivacy = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = extras.emeraldAccent),
                            modifier = Modifier.testTag("poster_privacy_blur_switch")
                        )
                    }
                }

                // Export Buttons
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            val bmp = renderedBitmap ?: return@Button
                            if (isExporting) return@Button
                            isExporting = true
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    MonthlyStampPosterRenderer.savePosterToGallery(context, bmp, fileSlug)
                                }
                                isExporting = false
                                if (ok) {
                                    onResultToast("Saved $monthTitle Stamp Poster to Gallery!", false)
                                    onDismiss()
                                } else {
                                    onResultToast("Could not save poster to Gallery.", true)
                                }
                            }
                        },
                        enabled = !isRendering && !isExporting && renderedBitmap != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.amberAccent,
                            contentColor = Slate950
                        ),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("poster_save_gallery_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Save to Gallery", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = {
                            val bmp = renderedBitmap ?: return@OutlinedButton
                            if (isExporting) return@OutlinedButton
                            isExporting = true
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    MonthlyStampPosterRenderer.sharePosterViaIntent(context, bmp, fileSlug)
                                }
                                isExporting = false
                                if (!ok) {
                                    onResultToast("Could not open share sheet.", true)
                                }
                            }
                        },
                        enabled = !isRendering && !isExporting && renderedBitmap != null,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("poster_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = extras.cyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Share Poster",
                            style = MaterialTheme.typography.labelLarge,
                            color = extras.cyanAccent
                        )
                    }
                }
            }
        }
    }
}
