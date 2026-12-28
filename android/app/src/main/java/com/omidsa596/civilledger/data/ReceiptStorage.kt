package com.omidsa596.civilledger.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID

object ReceiptStorage {
    private fun receiptsDir(context: Context): File {
        return File(context.filesDir, "receipts").apply {
            if (!exists()) mkdirs()
        }
    }

    private fun exportsDir(context: Context): File {
        return File(context.cacheDir, "exports").apply {
            if (!exists()) mkdirs()
        }
    }

    fun createCameraCaptureFile(context: Context): File {
        return File(receiptsDir(context), "cam_${System.currentTimeMillis()}.jpg")
    }

    fun getFileProviderUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun copyUriToInternal(context: Context, sourceUri: Uri): File {
        val dest = File(receiptsDir(context), "rec_${UUID.randomUUID()}.jpg")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            dest.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("خطا در خواندن تصویر انتخاب‌شده.")
        return dest
    }

    fun sha256Hex(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun computeFileHash(file: File): String {
        return sha256Hex(file.readBytes())
    }

    /** Downscales receipt image to max 1280px and returns JPEG data URL for backend AI OCR. */
    fun fileToCompressedDataUrl(file: File, maxDim: Int = 1280, quality: Int = 82): String {
        val original = BitmapFactory.decodeFile(file.absolutePath)
            ?: throw IllegalStateException("فایل تصویر قابل خواندن نیست.")
        val w = original.width
        val h = original.height
        val scale = if (maxOf(w, h) > maxDim) maxDim.toFloat() / maxOf(w, h).toFloat() else 1f
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        val resized = if (scale < 1f) Bitmap.createScaledBitmap(original, targetW, targetH, true) else original
        val out = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, quality, out)
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        if (resized !== original) resized.recycle()
        original.recycle()
        return "data:image/jpeg;base64,$b64"
    }

    /** Memory-safe bitmap loader for UI preview of high-resolution camera photos. */
    fun decodeSampledBitmap(path: String, maxDim: Int = 1024): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(path, opts)
        } catch (_: Exception) {
            null
        }
    }

    fun audioFileToDataUrl(file: File): String {
        val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        return "data:audio/mp4;base64,$b64"
    }

    fun createVoiceTempFile(context: Context): File {
        val dir = File(context.cacheDir, "voice").apply { if (!exists()) mkdirs() }
        return File(dir, "voice_${System.currentTimeMillis()}.m4a")
    }

    fun shareTextFile(context: Context, fileName: String, content: String, mimeType: String, title: String) {
        val file = File(exportsDir(context), fileName)
        file.writeText(content, Charsets.UTF_8)
        val uri = getFileProviderUri(context, file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
