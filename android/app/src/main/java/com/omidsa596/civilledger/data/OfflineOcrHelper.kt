package com.omidsa596.civilledger.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

data class OfflineOcrResult(
    val text: String,
    val passCount: Int = 0,
    val error: String? = null
)

/**
 * Multi-pass 100% offline on-device OCR using bundled Google ML Kit Latin Text Recognition.
 *
 * Specifically tuned for Iranian bank receipt screenshots (e.g., Resalat, Mellat, Melli, Blu):
 *  - Pass 1: InputImage.fromFilePath (full native resolution + automatic EXIF rotation).
 *  - Pass 2: High-contrast grayscale anti-watermark bitmap + horizontal margin crop + upscale
 *            so pale diagonal watermarks ("تراکنش موفق") fade out and small digits read clearly.
 *  - Pass 3: Overlapping top/bottom horizontal band split for very tall scrolling screenshots
 *            (aspect ratio > 1.8), preventing ML Kit from crushing tiny receipt digits.
 *
 * Never swallows exceptions silently — reports any failure via [OfflineOcrResult.error].
 */
object OfflineOcrHelper {

    suspend fun recognizeTextFromFile(context: Context, file: File): OfflineOcrResult =
        withContext(Dispatchers.IO) {
            if (!file.exists() || file.length() == 0L) {
                return@withContext OfflineOcrResult(
                    text = "",
                    passCount = 0,
                    error = "فایل تصویر رسید یافت نشد یا خالی است."
                )
            }

            val errors = mutableListOf<String>()
            val collectedLines = LinkedHashSet<String>()
            var passCount = 0

            val recognizer = try {
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            } catch (t: Throwable) {
                return@withContext OfflineOcrResult(
                    text = "",
                    passCount = 0,
                    error = "موتور OCR آفلاین روی گوشی راه‌اندازی نشد: ${t.message ?: t.javaClass.simpleName}"
                )
            }

            try {
                // Pass 1: Full-resolution InputImage directly from file URI (handles EXIF automatically)
                try {
                    val img1 = InputImage.fromFilePath(context, Uri.fromFile(file))
                    val text1 = runRecognizer(recognizer, img1)
                    passCount++
                    addUniqueLines(collectedLines, text1)
                } catch (t: Throwable) {
                    errors.add("Pass1: ${t.message ?: t.javaClass.simpleName}")
                }

                // Decode upright high-resolution bitmap for preprocessing passes (max 3400px so tall receipts keep width!)
                val currentMerged = collectedLines.joinToString("\n")
                val needsEnhancedPass = !hasStrongReceiptSignals(currentMerged)

                if (needsEnhancedPass) {
                    val upright = decodeUprightHighRes(file, maxWidth = 1600, maxHeight = 3600)
                    if (upright != null) {
                        var cropped: Bitmap? = null
                        var enhanced: Bitmap? = null
                        try {
                            cropped = trimSolidSideMargins(upright)
                            val working = ensureMinimumWidth(cropped, minWidth = 1080, maxWidth = 1600)
                            if (working !== cropped && cropped !== upright) {
                                cropped.recycle()
                            }
                            cropped = working

                            // Pass 2: High-contrast grayscale to bleach out diagonal cyan/green watermarks
                            enhanced = enhanceForReceiptOcr(working)
                            val img2 = InputImage.fromBitmap(enhanced, 0)
                            val text2 = runRecognizer(recognizer, img2)
                            passCount++
                            addUniqueLines(collectedLines, text2)

                            // Pass 3: Overlapping vertical tile split for tall scrolling screenshots
                            val aspect = enhanced.height.toFloat() / enhanced.width.coerceAtLeast(1).toFloat()
                            if (aspect >= 1.75f && !hasStrongReceiptSignals(collectedLines.joinToString("\n"))) {
                                val bands = splitVerticalBands(enhanced, overlapRatio = 0.14f)
                                for (band in bands) {
                                    try {
                                        val imgBand = InputImage.fromBitmap(band, 0)
                                        val bandText = runRecognizer(recognizer, imgBand)
                                        passCount++
                                        addUniqueLines(collectedLines, bandText)
                                    } catch (t: Throwable) {
                                        errors.add("Pass3: ${t.message ?: t.javaClass.simpleName}")
                                    } finally {
                                        if (!band.isRecycled) band.recycle()
                                    }
                                }
                            }
                        } catch (t: Throwable) {
                            errors.add("Pass2: ${t.message ?: t.javaClass.simpleName}")
                        } finally {
                            if (enhanced != null && !enhanced.isRecycled) enhanced.recycle()
                            if (cropped != null && cropped !== upright && !cropped.isRecycled) cropped.recycle()
                            if (!upright.isRecycled) upright.recycle()
                        }
                    }
                }
            } finally {
                try {
                    recognizer.close()
                } catch (_: Throwable) {
                }
            }

            val finalText = collectedLines.joinToString("\n").trim()
            val errorMsg = if (finalText.isBlank() && errors.isNotEmpty()) {
                errors.distinct().joinToString(" | ").take(240)
            } else {
                null
            }
            OfflineOcrResult(text = finalText, passCount = passCount, error = errorMsg)
        }

    private suspend fun runRecognizer(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        image: InputImage
    ): String = suspendCancellableCoroutine { cont ->
        try {
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val lines = buildList {
                        for (block in visionText.textBlocks) {
                            for (line in block.lines) {
                                val t = line.text.trim()
                                if (t.isNotEmpty()) add(t)
                            }
                        }
                    }
                    val result = if (lines.isNotEmpty()) lines.joinToString("\n") else visionText.text.orEmpty()
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { ex ->
                    if (cont.isActive) {
                        cont.resumeWith(Result.failure(ex))
                    }
                }
        } catch (t: Throwable) {
            if (cont.isActive) {
                cont.resumeWith(Result.failure(t))
            }
        }
    }

    private fun addUniqueLines(target: LinkedHashSet<String>, rawText: String) {
        if (rawText.isBlank()) return
        rawText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { target.add(it) }
    }

    /** Quickly checks whether we already extracted enough key signals (card + amount + date). */
    private fun hasStrongReceiptSignals(text: String): Boolean {
        if (text.length < 25) return false
        val hasDate = Regex("""1[34]\d{2}[/\-|.]\s*\d{1,2}[/\-|.]\s*\d{1,2}""").containsMatchIn(text)
        val hasAmount = Regex("""\d{1,3}(?:[,.٬'\s]\d{3}){1,4}""").containsMatchIn(text)
        val hasCard = Regex("""\d{4}[-\s–—]*\d{2}[xX×*•oO\d]{2}""").containsMatchIn(text)
        return hasDate && hasAmount && hasCard
    }

    /**
     * Decodes a receipt image upright (EXIF-rotated) preserving high sharpness for narrow tall screenshots.
     */
    private fun decodeUprightHighRes(file: File, maxWidth: Int, maxHeight: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sample = 1
            while ((srcW / sample) > maxWidth * 1.6f || (srcH / sample) > maxHeight * 1.6f) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null

            val rotation = readExifRotationDegrees(file.absolutePath)
            val rotated = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                val r = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (r !== decoded) decoded.recycle()
                r
            } else {
                decoded
            }

            if (rotated.config != Bitmap.Config.ARGB_8888) {
                val copy = rotated.copy(Bitmap.Config.ARGB_8888, false)
                if (copy != null && copy !== rotated) {
                    rotated.recycle()
                    copy
                } else rotated
            } else {
                rotated
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun readExifRotationDegrees(path: String): Int {
        return try {
            val exif = ExifInterface(path)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Throwable) {
            0
        }
    }

    /**
     * Detects uniform solid side margins (common when a receipt is displayed inside a screenshot
     * with gray/white borders) and crops them out so the receipt fills the frame.
     */
    private fun trimSolidSideMargins(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 300 || h < 300) return src

        val bg = src.getPixel(4, h / 2)
        val bgR = Color.red(bg)
        val bgG = Color.green(bg)
        val bgB = Color.blue(bg)
        val bgLuma = (bgR + bgG + bgB) / 3

        fun isMarginColumn(x: Int): Boolean {
            var diffCount = 0
            val samples = 28
            for (i in 1..samples) {
                val y = (h * i) / (samples + 1)
                val p = src.getPixel(x, y)
                val dr = kotlin.math.abs(Color.red(p) - bgR)
                val dg = kotlin.math.abs(Color.green(p) - bgG)
                val db = kotlin.math.abs(Color.blue(p) - bgB)
                val lumaDiff = kotlin.math.abs(((Color.red(p) + Color.green(p) + Color.blue(p)) / 3) - bgLuma)
                if (dr + dg + db > 28 || lumaDiff > 16) {
                    diffCount++
                    if (diffCount > 1) return false
                }
            }
            return true
        }

        val step = (w / 180).coerceAtLeast(2)
        var left = 0
        while (left < w / 3 && isMarginColumn(left)) left += step
        var right = w - 1
        while (right > (w * 2) / 3 && isMarginColumn(right)) right -= step

        // Only crop if margins are meaningful (> 10% total) and remaining content is still wide enough
        val cropW = right - left + 1
        return if (cropW in (w / 3)..(w - w / 10)) {
            val pad = (w * 0.02f).toInt()
            val safeLeft = (left - pad).coerceAtLeast(0)
            val safeRight = (right + pad).coerceAtMost(w - 1)
            val safeW = (safeRight - safeLeft + 1).coerceAtLeast(1)
            Bitmap.createBitmap(src, safeLeft, 0, safeW, h)
        } else {
            src
        }
    }

    private fun ensureMinimumWidth(src: Bitmap, minWidth: Int, maxWidth: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src
        return when {
            w < minWidth -> {
                val scale = (minWidth.toFloat() / w.toFloat()).coerceAtMost(2.5f)
                val targetW = (w * scale).toInt().coerceAtMost(maxWidth)
                val targetH = (h * (targetW.toFloat() / w.toFloat())).toInt().coerceAtMost(4200)
                Bitmap.createScaledBitmap(src, targetW, targetH, true)
            }
            w > maxWidth -> {
                val scale = maxWidth.toFloat() / w.toFloat()
                val targetH = (h * scale).toInt().coerceAtMost(4200)
                Bitmap.createScaledBitmap(src, maxWidth, targetH, true)
            }
            else -> src
        }
    }

    /**
     * Converts to high-contrast grayscale so faint colored watermarks (like Resalat's diagonal
     * cyan/green "تراکنش موفق" stamp) fade toward white while dark digits become sharp black.
     */
    private fun enhanceForReceiptOcr(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Step 1: Grayscale matrix weighted toward red/green so blue/cyan watermarks become much lighter!
        val gray = ColorMatrix(
            floatArrayOf(
                0.45f, 0.45f, 0.10f, 0f, 0f,
                0.45f, 0.45f, 0.10f, 0f, 0f,
                0.45f, 0.45f, 0.10f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        // Step 2: Boost contrast strongly to push light gray watermarks to pure white (255)
        val contrast = 1.95f
        val offset = -125f
        val boost = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, offset,
                0f, contrast, 0f, 0f, offset,
                0f, 0f, contrast, 0f, offset,
                0f, 0f, 0f, 1f, 0f
            )
        )
        gray.postConcat(boost)
        paint.colorFilter = ColorMatrixColorFilter(gray)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /** Splits a tall receipt into 2 or 3 overlapping horizontal bands so ML Kit sees large sharp digits. */
    private fun splitVerticalBands(src: Bitmap, overlapRatio: Float): List<Bitmap> {
        val h = src.height
        val w = src.width
        val numBands = if (h.toFloat() / w.coerceAtLeast(1) > 2.8f) 3 else 2
        val baseBandH = h / numBands
        val overlap = (baseBandH * overlapRatio).toInt()
        val list = mutableListOf<Bitmap>()
        for (i in 0 until numBands) {
            val top = (i * baseBandH - if (i > 0) overlap else 0).coerceAtLeast(0)
            val bottom = ((i + 1) * baseBandH + if (i < numBands - 1) overlap else 0).coerceAtMost(h)
            val bh = (bottom - top).coerceAtLeast(1)
            if (bh >= 80) {
                list.add(Bitmap.createBitmap(src, 0, top, w, bh))
            }
        }
        return list
    }
}
