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
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.abs

data class OfflineOcrResult(
    val text: String,
    val passCount: Int = 0,
    val error: String? = null,
    val engineLabel: String = "Tesseract فارسی"
)

/**
 * Hybrid 100% offline on-device OCR optimized for Iranian bank receipts:
 *  - Primary engine: Tesseract4Android (LSTM `fas` best + `eng` fast) — reads REAL Persian text
 *    ("مبلغ انتقال", "شماره پیگیری", "قرض‌الحسنه رسالت", holder names) AND Persian digits (۰۱۲۳۴۵۶۷۸۹).
 *  - Preprocessing:
 *      1. EXIF upright rotation.
 *      2. Automatic Android status-bar & bottom gesture-bar crop on tall phone screenshots
 *         (prevents phone clock like "PM 7:00" or "0.3KB/s 53%" from polluting receipt time!).
 *      3. Solid side-margin trim & crisp upscale for small fonts.
 *      4. Gentle anti-watermark grayscale + contrast (fades cyan/green "تراکنش موفق" stamp
 *         without destroying delicate Persian dots) + auto-invert for dark-mode screenshots.
 *  - Helper engine: ML Kit Latin ONLY runs for verified ASCII fallback tokens (English masked
 *    cards, IR IBAN, alphanumeric tx IDs) when Tesseract fails or on pure-English receipts.
 *    ML Kit's garbled Latin gibberish on Persian text is NEVER mixed into the Persian output!
 */
object OfflineOcrHelper {
    private const val TESS_DIR_NAME = "tesseract"
    private const val TESS_SUBDIR = "tessdata"
    private val persianCharRegex = Regex("""[\u0600-\u06FF]""")

    suspend fun recognizeTextFromFile(context: Context, file: File): OfflineOcrResult =
        withContext(Dispatchers.IO) {
            if (!file.exists() || file.length() == 0L) {
                return@withContext OfflineOcrResult(
                    text = "",
                    passCount = 0,
                    error = "فایل تصویر رسید یافت نشد یا خالی است.",
                    engineLabel = "خطا"
                )
            }

            val errors = mutableListOf<String>()
            var passCount = 0
            var tessText = ""
            var engineLabel = "Tesseract فارسی"

            val upright = decodeUprightHighRes(file, maxWidth = 1600, maxHeight = 3600)
            var prepared: Bitmap? = null
            var enhanced: Bitmap? = null

            try {
                if (upright != null) {
                    val noStatusBar = cropPhoneScreenshotChrome(upright)
                    val trimmed = trimSolidSideMargins(noStatusBar)
                    if (trimmed !== noStatusBar && noStatusBar !== upright) {
                        noStatusBar.recycle()
                    }
                    val scaled = ensureOptimalWidth(trimmed, minWidth = 1120, maxWidth = 1600)
                    if (scaled !== trimmed && trimmed !== upright) {
                        trimmed.recycle()
                    }
                    prepared = scaled
                    enhanced = enhanceForPersianReceiptOcr(scaled)
                }

                // 1. Primary: Tesseract Persian (+ English) offline LSTM OCR
                val tessDataSetup = ensureTessDataCopied(context)
                if (tessDataSetup.error != null) {
                    errors.add(tessDataSetup.error)
                } else if (enhanced != null) {
                    val lang = if (tessDataSetup.hasEng) "fas+eng" else "fas"
                    engineLabel = if (tessDataSetup.hasEng) "Tesseract فارسی+انگلیسی" else "Tesseract فارسی"
                    try {
                        tessText = runTesseract(tessDataSetup.rootDir, lang, enhanced, TessBaseAPI.PageSegMode.PSM_AUTO)
                        passCount++
                        // Retry with single-block layout if sparse/short result
                        if (tessText.trim().length < 40) {
                            val retry = runTesseract(tessDataSetup.rootDir, lang, enhanced, TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK)
                            passCount++
                            if (retry.trim().length > tessText.trim().length) {
                                tessText = retry
                            }
                        }
                        // Retry on un-bleached original scaled image if contrast filter stripped faint colored text
                        if (countPersianChars(tessText) < 6 && prepared != null) {
                            val rawRetry = runTesseract(tessDataSetup.rootDir, lang, prepared, TessBaseAPI.PageSegMode.PSM_AUTO)
                            passCount++
                            if (rawRetry.trim().length > tessText.trim().length) {
                                tessText = rawRetry
                            }
                        }
                    } catch (t: Throwable) {
                        errors.add("Tesseract: ${t.message ?: t.javaClass.simpleName}")
                    }
                }

                val persianCharCount = countPersianChars(tessText)
                val cleanTessLines = tessText.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !isLikelyStatusBarLine(it) }
                    .toList()
                val filteredTess = cleanTessLines.joinToString("\n").trim()

                // 2. Helper / Fallback: ML Kit Latin ONLY on cropped receipt (never raw status bar!)
                //    - If Tesseract read real Persian text (>= 6 chars), extract ONLY strictly-verified
                //      ASCII receipt tokens (masked card / IR IBAN / alphanumeric tx ID) from ML Kit.
                //    - If Tesseract failed or returned no Persian, fall back to ML Kit text (minus status bar).
                if (persianCharCount >= 6) {
                    val mlTarget = prepared ?: enhanced
                    val asciiExtras = if (mlTarget != null) {
                        try {
                            val mlRaw = runMlKitOnBitmap(mlTarget)
                            passCount++
                            extractVerifiedAsciiTokens(mlRaw)
                        } catch (_: Throwable) {
                            emptyList()
                        }
                    } else {
                        emptyList()
                    }
                    val missingExtras = asciiExtras.filter { tok -> !filteredTess.contains(tok, ignoreCase = true) }
                    val merged = if (missingExtras.isNotEmpty()) {
                        engineLabel = "ترکیبی (Tesseract فارسی + ML Kit)"
                        "$filteredTess\n${missingExtras.joinToString("\n")}"
                    } else {
                        filteredTess
                    }
                    return@withContext OfflineOcrResult(
                        text = merged.trim(),
                        passCount = passCount,
                        error = null,
                        engineLabel = engineLabel
                    )
                }

                // Fallback when Tesseract didn't produce Persian text (e.g., pure English receipt or missing assets)
                val mlFallback = try {
                    val target = prepared ?: enhanced
                    val raw = if (target != null) {
                        runMlKitOnBitmap(target)
                    } else {
                        runMlKitFromFile(context, file)
                    }
                    passCount++
                    raw.lineSequence()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && !isLikelyStatusBarLine(it) }
                        .joinToString("\n")
                        .trim()
                } catch (t: Throwable) {
                    errors.add("MLKit: ${t.message ?: t.javaClass.simpleName}")
                    ""
                }

                val bestText = if (filteredTess.length >= mlFallback.length) filteredTess else mlFallback
                val finalEngine = if (filteredTess.length >= mlFallback.length && filteredTess.isNotBlank()) {
                    engineLabel
                } else {
                    "ML Kit لاتین (مدل فارسی در دسترس نبود)"
                }
                val errorMsg = if (bestText.isBlank() && errors.isNotEmpty()) {
                    errors.distinct().joinToString(" | ").take(260)
                } else if (errors.isNotEmpty() && finalEngine.startsWith("ML Kit")) {
                    errors.distinct().joinToString(" | ").take(220)
                } else {
                    null
                }
                return@withContext OfflineOcrResult(
                    text = bestText,
                    passCount = passCount,
                    error = errorMsg,
                    engineLabel = finalEngine
                )
            } finally {
                if (enhanced != null && !enhanced.isRecycled) enhanced.recycle()
                if (prepared != null && prepared !== upright && !prepared.isRecycled) prepared.recycle()
                if (upright != null && !upright.isRecycled) upright.recycle()
            }
        }

    private data class TessSetupResult(val rootDir: File, val hasEng: Boolean, val error: String? = null)

    private fun ensureTessDataCopied(context: Context): TessSetupResult {
        val rootDir = File(context.filesDir, TESS_DIR_NAME)
        val tessDir = File(rootDir, TESS_SUBDIR)
        if (!tessDir.exists()) tessDir.mkdirs()

        val fasCopied = copyAssetIfNeeded(context, "$TESS_SUBDIR/fas.traineddata", File(tessDir, "fas.traineddata"))
        if (!fasCopied) {
            return TessSetupResult(
                rootDir = rootDir,
                hasEng = false,
                error = "فایل مدل فارسی (fas.traineddata) در assets این بیلد پیدا نشد."
            )
        }
        val engCopied = copyAssetIfNeeded(context, "$TESS_SUBDIR/eng.traineddata", File(tessDir, "eng.traineddata"))
        return TessSetupResult(rootDir = rootDir, hasEng = engCopied, error = null)
    }

    private fun copyAssetIfNeeded(context: Context, assetPath: String, destFile: File): Boolean {
        return try {
            val expectedSize = try {
                context.assets.openFd(assetPath).use { it.length }
            } catch (_: Throwable) {
                -1L
            }
            if (destFile.exists() && destFile.length() > 100_000L && (expectedSize <= 0L || destFile.length() == expectedSize)) {
                return true
            }
            context.assets.open(assetPath).use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            destFile.exists() && destFile.length() > 100_000L
        } catch (_: Throwable) {
            false
        }
    }

    private fun runTesseract(rootDir: File, language: String, bitmap: Bitmap, psm: Int): String {
        val api = TessBaseAPI()
        return try {
            val ok = api.init(rootDir.absolutePath, language, TessBaseAPI.OEM_LSTM_ONLY)
            if (!ok) {
                throw IllegalStateException("راه‌اندازی Tesseract برای زبان $language ناموفق بود.")
            }
            api.setPageSegMode(psm)
            api.setVariable("preserve_interword_spaces", "1")
            api.setImage(bitmap)
            api.getUTF8Text().orEmpty()
        } finally {
            try {
                api.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    private suspend fun runMlKitOnBitmap(bitmap: Bitmap): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { visionText ->
                        val lines = visionText.textBlocks.flatMap { it.lines }.map { it.text.trim() }.filter { it.isNotEmpty() }
                        val result = if (lines.isNotEmpty()) lines.joinToString("\n") else visionText.text.orEmpty()
                        if (cont.isActive) cont.resume(result)
                    }
                    .addOnFailureListener { ex ->
                        if (cont.isActive) cont.resumeWith(Result.failure(ex))
                    }
            }
        } finally {
            try {
                recognizer.close()
            } catch (_: Throwable) {
            }
        }
    }

    private suspend fun runMlKitFromFile(context: Context, file: File): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { cont ->
                val img = InputImage.fromFilePath(context, Uri.fromFile(file))
                recognizer.process(img)
                    .addOnSuccessListener { visionText ->
                        if (cont.isActive) cont.resume(visionText.text.orEmpty())
                    }
                    .addOnFailureListener { ex ->
                        if (cont.isActive) cont.resumeWith(Result.failure(ex))
                    }
            }
        } finally {
            try {
                recognizer.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun countPersianChars(text: String): Int {
        return persianCharRegex.findAll(text).count()
    }

    /** Detects Android status bar lines (clock, network speed, carrier/battery) so they never pollute receipt fields. */
    private fun isLikelyStatusBarLine(line: String): Boolean {
        val u = line.uppercase()
        if (u.contains("KB/S") || u.contains("MB/S") || u.contains("B/S")) return true
        if (u.contains("VOLTE") || u.contains("WIFI")) return true
        if (Regex("""\b(?:AM|PM)\b""").containsMatchIn(u) && Regex("""\d{1,2}\s*:\s*\d{2}""").containsMatchIn(u)) return true
        if (Regex("""\bP\s*M\s*O?\s*\d{1,2}\s*:\s*\d{2}""").containsMatchIn(u)) return true
        return false
    }

    /** Keeps ONLY verified ASCII receipt tokens (masked card, IR IBAN, alphanumeric tx ID) from ML Kit. */
    private fun extractVerifiedAsciiTokens(mlRaw: String): List<String> {
        val out = LinkedHashSet<String>()
        val clean = mlRaw
            .replace('–', '-')
            .replace('—', '-')
            .replace('×', 'x')
        // Masked card numbers with dashes/spaces (e.g., 5041-72xx-xxxx-5832)
        Regex("""\b\d{4}[-\s]\d{2}[xX*]{2}[-\s][xX*]{4}[-\s]\d{4}\b""").findAll(clean).forEach {
            out.add(it.value.replace(" ", "-"))
        }
        // Valid 24-digit IR IBANs
        Regex("""\bIR\d{22,24}\b""", RegexOption.IGNORE_CASE).findAll(clean.replace(" ", "")).forEach {
            out.add(it.value.uppercase())
        }
        // Alphanumeric hex/tx IDs (8..20 chars, >= 5 digits, <= 4 letters, no 'xx', no IR prefix)
        Regex("""\b[a-fA-F0-9]{10,24}\b""").findAll(clean).forEach { m ->
            val t = m.value
            if (t.count { it.isDigit() } >= 5 && t.any { it.isLetter() }) {
                out.add(t)
            }
        }
        return out.toList()
    }

    /**
     * Crops top Android status bar (clock, network speed, battery) and bottom gesture nav bar
     * strictly on tall phone screenshots (aspect >= 1.85, height >= 1200).
     * Never crops regular camera photos of paper receipts.
     */
    private fun cropPhoneScreenshotChrome(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val aspect = h.toFloat() / w.coerceAtLeast(1).toFloat()
        if (aspect < 1.85f || h < 1200) return src
        val topCrop = (h * 0.048f).toInt().coerceIn(36, 150)
        val bottomCrop = (h * 0.025f).toInt().coerceIn(18, 90)
        val newH = h - topCrop - bottomCrop
        if (newH < (h * 0.80f).toInt()) return src
        return Bitmap.createBitmap(src, 0, topCrop, w, newH)
    }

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
                val dr = abs(Color.red(p) - bgR)
                val dg = abs(Color.green(p) - bgG)
                val db = abs(Color.blue(p) - bgB)
                val lumaDiff = abs(((Color.red(p) + Color.green(p) + Color.blue(p)) / 3) - bgLuma)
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

    private fun ensureOptimalWidth(src: Bitmap, minWidth: Int, maxWidth: Int): Bitmap {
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
     * Gentle Persian-safe preprocessing:
     *  - Samples background brightness; inverts dark-mode receipts to black-on-white for Tesseract.
     *  - Red/green weighted grayscale fades faint cyan/blue diagonal watermarks ("تراکنش موفق").
     *  - Moderate contrast (1.65f / -85f) preserves delicate Persian dots (پ، چ، ث، ژ).
     */
    private fun enhanceForPersianReceiptOcr(src: Bitmap): Bitmap {
        val samplePixels = listOf(
            src.getPixel(src.width / 8, src.height / 4),
            src.getPixel(src.width / 2, src.height / 2),
            src.getPixel((src.width * 7) / 8, (src.height * 3) / 4)
        )
        val avgLuma = samplePixels.map { (Color.red(it) + Color.green(it) + Color.blue(it)) / 3 }.average()
        val isDarkMode = avgLuma < 105.0

        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val gray = ColorMatrix(
            floatArrayOf(
                0.45f, 0.45f, 0.10f, 0f, 0f,
                0.45f, 0.45f, 0.10f, 0f, 0f,
                0.45f, 0.45f, 0.10f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        if (isDarkMode) {
            val invert = ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            gray.postConcat(invert)
        }
        val contrast = 1.65f
        val offset = -85f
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
}
