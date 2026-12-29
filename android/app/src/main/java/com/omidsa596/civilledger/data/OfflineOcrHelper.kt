package com.omidsa596.civilledger.data

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * 100% offline on-device OCR using bundled Google ML Kit Latin Text Recognition.
 * Ideal for Iranian bank receipt screenshots (e.g., Resalat, Mellat, Blu, Melli) where
 * amounts, dates, times, masked card numbers, IBANs, tracking codes, reference codes,
 * and alphanumeric transaction IDs are printed using ASCII/Western digits.
 */
object OfflineOcrHelper {
    suspend fun recognizeTextFromFile(file: File): String = withContext(Dispatchers.IO) {
        val bmp = ReceiptStorage.decodeSampledBitmap(file.absolutePath, maxDim = 2000)
            ?: return@withContext ""
        try {
            suspendCancellableCoroutine { cont ->
                val image = InputImage.fromBitmap(bmp, 0)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        recognizer.close()
                        if (cont.isActive) cont.resume(visionText.text.orEmpty())
                    }
                    .addOnFailureListener {
                        recognizer.close()
                        if (cont.isActive) cont.resume("")
                    }
                cont.invokeOnCancellation {
                    try {
                        recognizer.close()
                    } catch (_: Exception) {
                    }
                }
            }
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }
}
