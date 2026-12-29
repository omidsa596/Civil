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

private data class HocrLine(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val text: String
) {
    val centerY: Float get() = (top + bottom) / 2f
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

/**
 * Row-aligned hybrid 100% offline OCR tuned for two-column Iranian banking receipts
 * (Saderat, Resalat, Mellat, Melli, Sepah, Tejarat, Blu, Pasargad).
 *
 * Key breakthrough vs plain `getUTF8Text()`:
 *  1. Uses `fas` (`tessdata_best`) ALONE — prevents mid-line RTL/LTR switching gibberish
 *     like "Fl" / "PV, ۵۰ (Jb" caused by mixing `fas+eng`.
 *  2. Uses `PSM_SPARSE_TEXT` + `api.getHOCRText(0)` bounding boxes to pair RIGHT-column
 *     Persian labels ("مبلغ", "شماره پیگیری", "زمان", "نام صاحب حساب") with their EXACT
 *     LEFT-column values ("۳۷,۵۰۰,۰۰۰ ریال", "۹۶۳۷۲۲", "۱۴۰۵/۱۰/۰۷") on the same horizontal row!
 *  3. Uses clean grayscale first (letting Tesseract's own adaptive Otsu threshold handle crisp
 *     screenshots like Bank Saderat), then falls back to anti-watermark bleached contrast only if
 *     key receipt signals (amount/date/tracking) are still missing.
 *  4. Crops Android status-bar chrome on tall phone screenshots so the phone clock never leaks.
 */
object OfflineOcrHelper {
    private const val TESS_DIR_NAME = "tesseract"
    private const val TESS_SUBDIR = "tessdata"
    private val persianCharRegex = Regex("""[\u0600-\u06FF]""")
    private val hocrLineRegex = Regex(
        """<span[^>]*class=['"]ocr_line['"][^>]*title=['"][^'"]*bbox\s+(\d+)\s+(\d+)\s+(\d+)\s+(\d+)[^'"]*['"][^>]*>(.*?)</span>\s*(?=</span>|<span[^>]*class=['"]ocr_line|</p>|</div>|$)""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val hocrWordRegex = Regex(
        """<span[^>]*class=['"]ocrx_word['"][^>]*title=['"][^'"]*bbox\s+(\d+)\s+(\d+)\s+(\d+)\s+(\d+)[^'"]*['"][^>]*>(.*?)</span>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val htmlTagRegex = Regex("""<[^>]+>""")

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
            var bestText = ""
            var engineLabel = "Tesseract فارسی (سطربندی هوشمند)"

            val upright = decodeUprightHighRes(file, maxWidth = 1600, maxHeight = 3600)
            var prepared: Bitmap? = null
            var cleanGray: Bitmap? = null
            var bleachedGray: Bitmap? = null

            try {
                if (upright != null) {
                    val noStatusBar = cropPhoneScreenshotChrome(upright)
                    val trimmed = trimSolidSideMargins(noStatusBar)
                    if (trimmed !== noStatusBar && noStatusBar !== upright) {
                        noStatusBar.recycle()
                    }
                    val scaled = ensureOptimalWidth(trimmed, minWidth = 1200, maxWidth = 1600)
                    if (scaled !== trimmed && trimmed !== upright) {
                        trimmed.recycle()
                    }
                    prepared = scaled
                    cleanGray = toCleanGrayscale(scaled)
                    bleachedGray = toWatermarkBleachedGrayscale(scaled)
                }

                // 1. Primary: Tesseract Persian-only (`fas`) with hOCR row-pairing on two-column receipts
                val tessDataSetup = ensureTessDataCopied(context)
                if (tessDataSetup.error != null) {
                    errors.add(tessDataSetup.error)
                } else if (cleanGray != null) {
                    val primaryLang = "fas"
                    val candidates = mutableListOf<String>()

                    // Pass 1: SPARSE_TEXT on clean grayscale + hOCR row pairing (best for 2-column Iranian bank receipts)
                    try {
                        val hocr1 = runTesseractHocr(tessDataSetup.rootDir, primaryLang, cleanGray, TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT)
                        passCount++
                        val rows1 = hocrToAlignedRows(hocr1)
                        if (rows1.isNotBlank()) candidates.add(rows1)
                    } catch (t: Throwable) {
                        errors.add("TessSparse: ${t.message ?: t.javaClass.simpleName}")
                    }

                    // Pass 2: If missing key numeric signals (amount/date/tracking), retry with watermark-bleached image & SINGLE_BLOCK
                    val currentBest = candidates.maxByOrNull { receiptSignalScore(it) } ?: ""
                    if (receiptSignalScore(currentBest) < 3 && bleachedGray != null) {
                        try {
                            val hocr2 = runTesseractHocr(tessDataSetup.rootDir, primaryLang, bleachedGray, TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT)
                            passCount++
                            val rows2 = hocrToAlignedRows(hocr2)
                            if (rows2.isNotBlank()) candidates.add(rows2)
                        } catch (t: Throwable) {
                            errors.add("TessBleached: ${t.message ?: t.javaClass.simpleName}")
                        }
                    }

                    val bestAfterSparse = candidates.maxByOrNull { receiptSignalScore(it) } ?: ""
                    if (receiptSignalScore(bestAfterSparse) < 3) {
                        try {
                            val target = if (bleachedGray != null && countPersianChars(bestAfterSparse) < 12) bleachedGray else cleanGray
                            val hocr3 = runTesseractHocr(tessDataSetup.rootDir, primaryLang, target, TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK)
                            passCount++
                            val rows3 = hocrToAlignedRows(hocr3)
                            if (rows3.isNotBlank()) candidates.add(rows3)
                        } catch (t: Throwable) {
                            errors.add("TessBlock: ${t.message ?: t.javaClass.simpleName}")
                        }
                    }

                    // Pass 3 (last-resort if receipt has mostly left/right separated columns): crop left-value & right-label bands
                    val bestBeforeSplit = candidates.maxByOrNull { receiptSignalScore(it) } ?: ""
                    if (receiptSignalScore(bestBeforeSplit) < 2 && cleanGray.width >= 600) {
                        try {
                            val leftHalf = Bitmap.createBitmap(cleanGray, 0, 0, (cleanGray.width * 0.60f).toInt(), cleanGray.height)
                            val leftHocr = try {
                                runTesseractHocr(tessDataSetup.rootDir, primaryLang, leftHalf, TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK)
                            } finally {
                                if (!leftHalf.isRecycled) leftHalf.recycle()
                            }
                            passCount++
                            val leftRows = hocrToAlignedRows(leftHocr)
                            if (leftRows.isNotBlank()) {
                                candidates.add(if (bestBeforeSplit.isNotBlank()) "$bestBeforeSplit\n$leftRows" else leftRows)
                            }
                        } catch (_: Throwable) {
                        }
                    }

                    bestText = candidates
                        .map { raw ->
                            raw.lineSequence()
                                .map { it.trim() }
                                .filter { it.isNotEmpty() && !isLikelyStatusBarLine(it) }
                                .joinToString("\n")
                                .trim()
                        }
                        .maxByOrNull { receiptSignalScore(it) * 1000 + it.length }
                        .orEmpty()
                }

                val persianCount = countPersianChars(bestText)

                // 2. Helper: ML Kit Latin ONLY extracts strictly-verified ASCII tokens (masked cards, IR IBAN, hex tx IDs)
                if (persianCount >= 6) {
                    val mlTarget = prepared ?: cleanGray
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
                    val missingExtras = asciiExtras.filter { tok -> !bestText.contains(tok, ignoreCase = true) }
                    val merged = if (missingExtras.isNotEmpty()) {
                        engineLabel = "ترکیبی (Tesseract فارسی + ML Kit)"
                        "$bestText\n${missingExtras.joinToString("\n")}"
                    } else {
                        bestText
                    }
                    return@withContext OfflineOcrResult(
                        text = merged.trim(),
                        passCount = passCount,
                        error = null,
                        engineLabel = engineLabel
                    )
                }

                // Fallback for pure-English receipts or when fas.traineddata is unavailable
                val mlFallback = try {
                    val target = prepared ?: cleanGray
                    val raw = if (target != null) runMlKitOnBitmap(target) else runMlKitFromFile(context, file)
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

                val finalText = if (bestText.length >= mlFallback.length) bestText else mlFallback
                val finalEngine = if (bestText.length >= mlFallback.length && bestText.isNotBlank()) {
                    engineLabel
                } else {
                    "ML Kit لاتین"
                }
                val errOut = if (finalText.isBlank() && errors.isNotEmpty()) {
                    errors.distinct().joinToString(" | ").take(260)
                } else if (errors.isNotEmpty() && finalEngine == "ML Kit لاتین") {
                    errors.distinct().joinToString(" | ").take(220)
                } else null
                return@withContext OfflineOcrResult(
                    text = finalText,
                    passCount = passCount,
                    error = errOut,
                    engineLabel = finalEngine
                )
            } finally {
                if (bleachedGray != null && !bleachedGray.isRecycled) bleachedGray.recycle()
                if (cleanGray != null && !cleanGray.isRecycled) cleanGray.recycle()
                if (prepared != null && prepared !== upright && !prepared.isRecycled) prepared.recycle()
                if (upright != null && !upright.isRecycled) upright.recycle()
            }
        }

    /** Scores how many real receipt fields appear in an OCR pass so we pick the cleanest result. */
    private fun receiptSignalScore(text: String): Int {
        if (text.isBlank()) return 0
        val en = text
            .replace('۰', '0').replace('۱', '1').replace('۲', '2').replace('۳', '3').replace('۴', '4')
            .replace('۵', '5').replace('۶', '6').replace('۷', '7').replace('۸', '8').replace('۹', '9')
            .replace('٬', ',').replace('،', ',')
        var score = 0
        if (Regex("""\d{1,3}(?:[,.]\d{3}){1,4}""").containsMatchIn(en)) score += 2
        if (Regex("""1[34]\d{2}[/\-.]\d{1,2}[/\-.]\d{1,2}""").containsMatchIn(en)) score += 2
        if (Regex("""(?:[01]?\d|2[0-3]):[0-5]\d:[0-5]\d""").containsMatchIn(en)) score += 1
        if (Regex("""\b\d{5,9}\b""").containsMatchIn(en)) score += 1
        if (en.contains("مبلغ") || en.contains("پیگیری") || en.contains("موفق")) score += 1
        return score
    }

    /**
     * Parses Tesseract hOCR bounding boxes and groups words/lines lying on the SAME horizontal row
     * right-to-left (label : value), fixing two-column Iranian bank receipts!
     */
    private fun hocrToAlignedRows(hocr: String): String {
        if (hocr.isBlank()) return ""
        val items = mutableListOf<HocrLine>()

        // Prefer word-level bbox grouping so a single mis-grouped block never mixes columns
        for (m in hocrWordRegex.findAll(hocr)) {
            val l = m.groupValues[1].toIntOrNull() ?: continue
            val t = m.groupValues[2].toIntOrNull() ?: continue
            val r = m.groupValues[3].toIntOrNull() ?: continue
            val b = m.groupValues[4].toIntOrNull() ?: continue
            val raw = decodeHtmlEntities(htmlTagRegex.replace(m.groupValues[5], "")).trim()
            if (raw.isNotEmpty() && raw != "|" && raw != "_") {
                items.add(HocrLine(l, t, r, b, raw))
            }
        }

        if (items.isEmpty()) {
            // Fallback to line-level parsing if word tags were absent
            for (m in hocrLineRegex.findAll(hocr)) {
                val l = m.groupValues[1].toIntOrNull() ?: continue
                val t = m.groupValues[2].toIntOrNull() ?: continue
                val r = m.groupValues[3].toIntOrNull() ?: continue
                val b = m.groupValues[4].toIntOrNull() ?: continue
                val raw = decodeHtmlEntities(htmlTagRegex.replace(m.groupValues[5], " ")).replace(Regex("""\s+"""), " ").trim()
                if (raw.isNotEmpty()) items.add(HocrLine(l, t, r, b, raw))
            }
        }

        if (items.isEmpty()) return ""

        // Sort top-to-bottom, cluster words sharing roughly the same horizontal baseline
        val sortedByY = items.sortedBy { it.centerY }
        val rows = mutableListOf<MutableList<HocrLine>>()
        for (item in sortedByY) {
            val matchingRow = rows.lastOrNull { row ->
                val avgCy = row.map { it.centerY }.average().toFloat()
                val avgH = row.map { it.height }.average().toFloat()
                val tol = (maxOf(avgH, item.height.toFloat()) * 0.65f).coerceAtLeast(14f)
                abs(item.centerY - avgCy) <= tol
            }
            if (matchingRow != null) matchingRow.add(item) else rows.add(mutableListOf(item))
        }

        // Within each row, sort RIGHT-to-LEFT (descending x) and insert " : " across wide column gaps
        return rows.joinToString("\n") { row ->
            val rtl = row.sortedByDescending { it.right }
            val sb = StringBuilder()
            for (i in rtl.indices) {
                val cur = rtl[i]
                if (i > 0) {
                    val prev = rtl[i - 1]
                    val gap = prev.left - cur.right
                    val refH = maxOf(prev.height, cur.height)
                    if (gap > refH * 2.5f) {
                        sb.append(" : ")
                    } else {
                        sb.append(' ')
                    }
                }
                sb.append(cur.text)
            }
            sb.toString().trim()
        }
    }

    private fun decodeHtmlEntities(raw: String): String {
        return raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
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

    private fun runTesseractHocr(rootDir: File, language: String, bitmap: Bitmap, psm: Int): String {
        val api = TessBaseAPI()
        return try {
            val ok = api.init(rootDir.absolutePath, language, TessBaseAPI.OEM_LSTM_ONLY)
            if (!ok) {
                throw IllegalStateException("راه‌اندازی Tesseract برای زبان $language ناموفق بود.")
            }
            api.setPageSegMode(psm)
            api.setVariable("preserve_interword_spaces", "1")
            api.setImage(bitmap)
            // Trigger recognition and return structured hOCR with word bounding boxes
            val hocr = api.getHOCRText(0).orEmpty()
            if (hocr.contains("ocrx_word") || hocr.contains("ocr_line")) hocr else ""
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

    private fun countPersianChars(text: String): Int = persianCharRegex.findAll(text).count()

    private fun isLikelyStatusBarLine(line: String): Boolean {
        val u = line.uppercase()
        if (u.contains("KB/S") || u.contains("MB/S") || u.contains("B/S")) return true
        if (u.contains("VOLTE") || u.contains("WIFI")) return true
        if (Regex("""\b(?:AM|PM)\b""").containsMatchIn(u) && Regex("""\d{1,2}\s*:\s*\d{2}""").containsMatchIn(u)) return true
        if (Regex("""\bP\s*M\s*O?\s*\d{1,2}\s*:\s*\d{2}""").containsMatchIn(u)) return true
        return false
    }

    private fun extractVerifiedAsciiTokens(mlRaw: String): List<String> {
        val out = LinkedHashSet<String>()
        val clean = mlRaw.replace('–', '-').replace('—', '-').replace('×', 'x')
        Regex("""\b\d{4}[-\s]\d{2}[xX*]{2}[-\s][xX*]{4}[-\s]\d{4}\b""").findAll(clean).forEach {
            out.add(it.value.replace(" ", "-"))
        }
        Regex("""\bIR\d{22,24}\b""", RegexOption.IGNORE_CASE).findAll(clean.replace(" ", "")).forEach {
            out.add(it.value.uppercase())
        }
        Regex("""\b[a-fA-F0-9]{10,24}\b""").findAll(clean).forEach { m ->
            val t = m.value
            if (t.count { it.isDigit() } >= 5 && t.any { it.isLetter() }) out.add(t)
        }
        return out.toList()
    }

    private fun cropPhoneScreenshotChrome(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val aspect = h.toFloat() / w.coerceAtLeast(1).toFloat()
        if (aspect < 1.85f || h < 1200) return src
        val topCrop = (h * 0.052f).toInt().coerceIn(40, 165)
        val bottomCrop = (h * 0.028f).toInt().coerceIn(20, 96)
        val newH = h - topCrop - bottomCrop
        if (newH < (h * 0.78f).toInt()) return src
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
            } else decoded

            if (rotated.config != Bitmap.Config.ARGB_8888) {
                val copy = rotated.copy(Bitmap.Config.ARGB_8888, false)
                if (copy != null && copy !== rotated) {
                    rotated.recycle()
                    copy
                } else rotated
            } else rotated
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
        val bgR = Color.red(bg); val bgG = Color.green(bg); val bgB = Color.blue(bg)
        val bgLuma = (bgR + bgG + bgB) / 3
        fun isMarginCol(x: Int): Boolean {
            var diff = 0
            for (i in 1..28) {
                val p = src.getPixel(x, (h * i) / 29)
                val dr = abs(Color.red(p) - bgR); val dg = abs(Color.green(p) - bgG); val db = abs(Color.blue(p) - bgB)
                val ld = abs(((Color.red(p) + Color.green(p) + Color.blue(p)) / 3) - bgLuma)
                if (dr + dg + db > 28 || ld > 16) {
                    diff++
                    if (diff > 1) return false
                }
            }
            return true
        }
        val step = (w / 180).coerceAtLeast(2)
        var left = 0; while (left < w / 3 && isMarginCol(left)) left += step
        var right = w - 1; while (right > (w * 2) / 3 && isMarginCol(right)) right -= step
        val cropW = right - left + 1
        return if (cropW in (w / 3)..(w - w / 10)) {
            val pad = (w * 0.02f).toInt()
            val safeL = (left - pad).coerceAtLeast(0)
            val safeR = (right + pad).coerceAtMost(w - 1)
            Bitmap.createBitmap(src, safeL, 0, (safeR - safeL + 1).coerceAtLeast(1), h)
        } else src
    }

    private fun ensureOptimalWidth(src: Bitmap, minWidth: Int, maxWidth: Int): Bitmap {
        val w = src.width; val h = src.height
        if (w <= 0 || h <= 0) return src
        return when {
            w < minWidth -> {
                val scale = (minWidth.toFloat() / w.toFloat()).coerceAtMost(2.5f)
                val tw = (w * scale).toInt().coerceAtMost(maxWidth)
                val th = (h * (tw.toFloat() / w.toFloat())).toInt().coerceAtMost(4200)
                Bitmap.createScaledBitmap(src, tw, th, true)
            }
            w > maxWidth -> {
                val scale = maxWidth.toFloat() / w.toFloat()
                Bitmap.createScaledBitmap(src, maxWidth, (h * scale).toInt().coerceAtMost(4200), true)
            }
            else -> src
        }
    }

    /** Clean grayscale (auto-inverts dark mode) so Tesseract's native Otsu thresholding preserves thin digits. */
    private fun toCleanGrayscale(src: Bitmap): Bitmap {
        val sample = listOf(
            src.getPixel(src.width / 8, src.height / 4),
            src.getPixel(src.width / 2, src.height / 2),
            src.getPixel((src.width * 7) / 8, (src.height * 3) / 4)
        )
        val isDark = sample.map { (Color.red(it) + Color.green(it) + Color.blue(it)) / 3 }.average() < 105.0
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val m = ColorMatrix().apply { setSaturation(0f) }
        if (isDark) {
            m.postConcat(ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
        }
        paint.colorFilter = ColorMatrixColorFilter(m)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /** Secondary anti-watermark pass for receipts with faint diagonal cyan/green stamps (like Resalat). */
    private fun toWatermarkBleachedGrayscale(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val m = ColorMatrix(floatArrayOf(0.45f, 0.45f, 0.10f, 0f, 0f, 0.45f, 0.45f, 0.10f, 0f, 0f, 0.45f, 0.45f, 0.10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
        m.postConcat(ColorMatrix(floatArrayOf(1.65f, 0f, 0f, 0f, -85f, 0f, 1.65f, 0f, 0f, -85f, 0f, 0f, 1.65f, 0f, -85f, 0f, 0f, 0f, 1f, 0f)))
        paint.colorFilter = ColorMatrixColorFilter(m)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }
}
