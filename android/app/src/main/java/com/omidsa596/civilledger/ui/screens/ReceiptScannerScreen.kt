package com.omidsa596.civilledger.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.omidsa596.civilledger.data.AiReceiptClient
import com.omidsa596.civilledger.data.OfflineOcrHelper
import com.omidsa596.civilledger.data.ReceiptStorage
import com.omidsa596.civilledger.data.local.BankAccountEntity
import com.omidsa596.civilledger.data.local.CrewEntity
import com.omidsa596.civilledger.data.local.PartnerEntity
import com.omidsa596.civilledger.data.local.ProjectEntity
import com.omidsa596.civilledger.data.local.ReceiptEntity
import com.omidsa596.civilledger.domain.AccountCodes
import com.omidsa596.civilledger.domain.AccountingEngine
import com.omidsa596.civilledger.domain.ChartOfAccounts
import com.omidsa596.civilledger.domain.DraftJournalLine
import com.omidsa596.civilledger.domain.JalaliCalendar
import com.omidsa596.civilledger.domain.MoneyUtils
import com.omidsa596.civilledger.domain.SmartReceiptDraft
import com.omidsa596.civilledger.domain.SmartReceiptParser
import com.omidsa596.civilledger.ui.components.MoneyTextField
import com.omidsa596.civilledger.ui.components.SectionHeader
import com.omidsa596.civilledger.ui.components.SelectOption
import com.omidsa596.civilledger.ui.components.SelectionField
import com.omidsa596.civilledger.ui.components.StatusBadge
import com.omidsa596.civilledger.ui.theme.BrandAmber
import com.omidsa596.civilledger.ui.theme.BrandCrimson
import com.omidsa596.civilledger.ui.theme.BrandEmerald
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private fun isNetworkAvailable(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Exception) {
        true
    }
}

private data class ReceiptSplitRow(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val amountText: String = "",
    val accountCode: String = AccountCodes.EXP_MISC
)

@Composable
fun ReceiptScannerScreen(
    projects: List<ProjectEntity>,
    banks: List<BankAccountEntity>,
    crews: List<CrewEntity>,
    partners: List<PartnerEntity>,
    receipts: List<ReceiptEntity>,
    showToman: Boolean,
    serverUrl: String,
    onNotify: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onPostReceipt: (
        receipt: ReceiptEntity,
        kind: String,
        dateJalali: String,
        description: String,
        projectId: String?,
        lines: List<DraftJournalLine>
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var selectedImageFile by remember { mutableStateOf<File?>(null) }
    var selectedImageHash by remember { mutableStateOf<String?>(null) }
    var userNote by remember { mutableStateOf("") }
    var voiceTranscript by remember { mutableStateOf("") }
    var analyzing by remember { mutableStateOf(false) }
    var analyzingOffline by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }

    // Audio clip recording (when cloud AI transcription server is set)
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var isRecordingAudio by remember { mutableStateOf(false) }
    var transcribingAudio by remember { mutableStateOf(false) }

    val aiReady = AiReceiptClient.isAiConfigured(serverUrl)
    val aiLabel = AiReceiptClient.activeModeLabel(serverUrl)
    var autoAnalyze by remember { mutableStateOf(true) }

    // Draft review state
    var activeDraft by remember { mutableStateOf<SmartReceiptDraft?>(null) }
    var revAmountText by remember { mutableStateOf("") }
    var revDate by remember { mutableStateOf(JalaliCalendar.todayJalali()) }
    var revTime by remember { mutableStateOf("") }
    var revMode by remember { mutableStateOf("EXPENSE") }
    var revAccountCode by remember { mutableStateOf(AccountCodes.EXP_MISC) }
    var revBankId by remember { mutableStateOf(banks.firstOrNull()?.id ?: "") }
    var revDestBankId by remember { mutableStateOf(banks.getOrNull(1)?.id ?: "") }
    var revProjectId by remember { mutableStateOf(projects.firstOrNull()?.id ?: "") }
    var revCrewId by remember { mutableStateOf("") }
    var revSourceBank by remember { mutableStateOf("نامشخص") }
    var revDestBank by remember { mutableStateOf("نامشخص") }
    var revSourceCard by remember { mutableStateOf("نامشخص") }
    var revDestCard by remember { mutableStateOf("نامشخص") }
    var revSourceHolder by remember { mutableStateOf("نامشخص") }
    var revDestHolder by remember { mutableStateOf("نامشخص") }
    var revIban by remember { mutableStateOf("نامشخص") }
    var revBankStatus by remember { mutableStateOf("نامشخص") }
    var revTrackNum by remember { mutableStateOf("نامشخص") }
    var revRefNum by remember { mutableStateOf("نامشخص") }
    var revTxNum by remember { mutableStateOf("نامشخص") }
    var revDepositNum by remember { mutableStateOf("نامشخص") }
    var revDesc by remember { mutableStateOf("") }
    var ackDuplicate by remember { mutableStateOf(false) }
    val splitRows = remember { mutableStateListOf<ReceiptSplitRow>() }

    // Preview dialogs
    var previewImagePath by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaRecorder?.release()
            } catch (_: Exception) {
            }
            mediaRecorder = null
        }
    }

    fun applyDraft(d: SmartReceiptDraft) {
        activeDraft = d
        revAmountText = if (d.amountRial != null && d.amountRial > 0L) {
            (if (showToman) MoneyUtils.rialToTomanTrunc(d.amountRial) else d.amountRial).toString()
        } else {
            ""
        }
        revDate = d.dateJalali
        revTime = d.timeText
        revMode = d.suggestedMode
        revAccountCode = d.suggestedAccountCode
        revProjectId = d.suggestedProjectId ?: projects.firstOrNull()?.id ?: ""
        revCrewId = d.suggestedCrewId ?: ""
        revBankId = banks.firstOrNull()?.id ?: ""
        revDestBankId = banks.getOrNull(1)?.id ?: ""
        revSourceBank = d.sourceBankName
        revDestBank = d.destBankName
        revSourceCard = d.sourceCardNumber
        revDestCard = d.destCardNumber
        revSourceHolder = d.sourceHolderName
        revDestHolder = d.destHolderName
        revIban = d.iban
        revBankStatus = d.bankStatus
        revTrackNum = d.trackingNumber
        revRefNum = d.referenceNumber
        revTxNum = d.transactionNumber
        revDepositNum = d.depositNumber
        revDesc = d.overallNote.ifBlank { userNote.ifBlank { voiceTranscript } }
        ackDuplicate = false
        splitRows.clear()
        d.items.forEach { it ->
            splitRows.add(
                ReceiptSplitRow(
                    title = it.title,
                    amountText = if (it.amountRial != null && it.amountRial > 0L) {
                        (if (showToman) MoneyUtils.rialToTomanTrunc(it.amountRial) else it.amountRial).toString()
                    } else "",
                    accountCode = it.accountCode
                )
            )
        }
    }

    fun runSmartAnalysis(
        overrideImageFile: File? = selectedImageFile,
        overrideTranscript: String = voiceTranscript,
        forceOffline: Boolean = false
    ) {
        if (overrideImageFile == null && userNote.isBlank() && overrideTranscript.isBlank()) {
            onNotify("تصویر رسید یا توضیح متنی/صوتی را وارد کنید.")
            return
        }
        val onlineAvailable = !forceOffline && aiReady && isNetworkAvailable(context)
        analyzing = true
        analyzingOffline = !onlineAvailable
        statusError = null
        scope.launch {
            try {
                suspend fun runOfflineFallback(reasonPrefix: String?): SmartReceiptDraft {
                    val ocr = overrideImageFile?.let { f -> OfflineOcrHelper.recognizeTextFromFile(context, f) }
                    val ocrText = ocr?.text.orEmpty()
                    val ocrErr = ocr?.error
                    statusError = buildString {
                        if (!reasonPrefix.isNullOrBlank()) append(reasonPrefix)
                        if (overrideImageFile != null && ocrText.isBlank()) {
                            if (isNotEmpty()) append(" ")
                            append(
                                if (!ocrErr.isNullOrBlank()) "خطای OCR آفلاین: $ocrErr"
                                else "OCR آفلاین متن یا عدد انگلیسی قابل خواندنی در این تصویر پیدا نکرد."
                            )
                        }
                    }.ifBlank { null }
                    return SmartReceiptParser.parseOffline(
                        userNote = userNote,
                        voiceTranscript = overrideTranscript,
                        projects = projects,
                        crews = crews,
                        partners = partners,
                        ocrImageText = ocrText,
                        ocrError = ocrErr,
                        ocrEngineLabel = ocr?.engineLabel.orEmpty()
                    )
                }

                val draft = if (onlineAvailable) {
                    try {
                        val imgUrl = overrideImageFile?.let { file ->
                            withContext(Dispatchers.IO) { ReceiptStorage.fileToCompressedDataUrl(file, maxDim = 1920, quality = 88) }
                        }
                        AiReceiptClient.scanReceipt(
                            baseUrl = serverUrl,
                            imageDataUrl = imgUrl,
                            userNote = userNote.trim(),
                            voiceTranscript = overrideTranscript.trim(),
                            projects = projects,
                            crews = crews,
                            partners = partners
                        )
                    } catch (aiErr: Exception) {
                        analyzingOffline = true
                        runOfflineFallback("خطا در تحلیل آنلاین Gemini: ${aiErr.message ?: "نامشخص"}. تحلیل آفلاین با OCR گوشی انجام شد.")
                    }
                } else {
                    val reason = when {
                        forceOffline -> "تحلیل آفلاین مستقیم با OCR گوشی انجام شد (بدون مصرف اینترنت)."
                        !aiReady -> "کلید GEMINI_API_KEY در این بیلد تنظیم نشده است؛ تحلیل آفلاین با OCR گوشی انجام شد."
                        else -> "اتصال اینترنت برقرار نیست؛ تحلیل آفلاین سریع با OCR گوشی انجام شد."
                    }
                    runOfflineFallback(reason)
                }
                applyDraft(draft)
                onNotify(
                    if (draft.source == "GEMINI") "تحلیل هوشمند Gemini انجام شد. اطلاعات جایگذاری شدند!"
                    else if (draft.rawOcrText.isNotBlank()) "تحلیل آفلاین با OCR گوشی انجام شد. لطفاً فیلدها را بررسی کنید."
                    else "تحلیل آفلاین انجام شد؛ لطفاً فیلدها یا متن خام OCR را بررسی کنید."
                )
            } finally {
                analyzing = false
                analyzingOffline = false
            }
        }
    }

    // 1. Gallery picker
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val file = withContext(Dispatchers.IO) { ReceiptStorage.copyUriToInternal(context, uri) }
                    val hash = withContext(Dispatchers.IO) { ReceiptStorage.computeFileHash(file) }
                    selectedImageFile = file
                    selectedImageHash = hash
                    statusError = null
                    if (autoAnalyze) {
                        val useOnline = aiReady && isNetworkAvailable(context)
                        onNotify(
                            if (useOnline) "تصویر بارگذاری شد؛ در حال تحلیل هوشمند با Gemini..."
                            else "تصویر بارگذاری شد؛ در حال تحلیل آفلاین با OCR گوشی..."
                        )
                        runSmartAnalysis(overrideImageFile = file)
                    } else {
                        onNotify("تصویر رسید بارگذاری شد.")
                    }
                } catch (ex: Exception) {
                    onNotify("خطا در بارگذاری تصویر: ${ex.message ?: "نامشخص"}")
                }
            }
        }
    }

    // 2. Camera capture
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            scope.launch {
                val hash = withContext(Dispatchers.IO) { ReceiptStorage.computeFileHash(file) }
                selectedImageFile = file
                selectedImageHash = hash
                statusError = null
                if (autoAnalyze) {
                    val useOnline = aiReady && isNetworkAvailable(context)
                    onNotify(
                        if (useOnline) "عکس رسید ثبت شد؛ در حال تحلیل هوشمند با Gemini..."
                        else "عکس رسید ثبت شد؛ در حال تحلیل آفلاین با OCR گوشی..."
                    )
                    runSmartAnalysis(overrideImageFile = file)
                } else {
                    onNotify("عکس رسید با دوربین ثبت شد.")
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        if (granted) {
            try {
                val file = ReceiptStorage.createCameraCaptureFile(context)
                pendingCameraFile = file
                val uri = ReceiptStorage.getFileProviderUri(context, file)
                cameraLauncher.launch(uri)
            } catch (ex: Exception) {
                onNotify("خطا در باز کردن دوربین: ${ex.message ?: "نامشخص"}")
            }
        } else {
            onNotify("برای عکس گرفتن از رسید، مجوز دوربین لازم است.")
        }
    }

    fun launchCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            try {
                val file = ReceiptStorage.createCameraCaptureFile(context)
                pendingCameraFile = file
                val uri = ReceiptStorage.getFileProviderUri(context, file)
                cameraLauncher.launch(uri)
            } catch (ex: Exception) {
                onNotify("خطا در باز کردن دوربین: ${ex.message ?: "نامشخص"}")
            }
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // 3. Real Android Persian Speech-to-Text (built-in OS recognizer — no API key needed!)
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                voiceTranscript = if (voiceTranscript.isBlank()) spoken else "$voiceTranscript $spoken"
                onNotify("توضیح صوتی فارسی به متن تبدیل شد.")
            }
        }
    }

    fun launchPersianVoiceInput() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "توضیح مالی رسید را به فارسی بیان کنید...")
            }
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            onNotify("سرویس گفتار به متن روی این گوشی یافت نشد؛ می‌توانید متن را تایپ کنید یا از ضبط صوت ابری استفاده نمایید.")
        }
    }

    // 4. Optional MediaRecorder audio clip -> Backend Gemini transcription
    fun startAudioRecording() {
        try {
            val file = ReceiptStorage.createVoiceTempFile(context)
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
            mediaRecorder = rec
            recordingFile = file
            isRecordingAudio = true
        } catch (ex: Exception) {
            onNotify("خطا در شروع ضبط صدا: ${ex.message ?: "نامشخص"}")
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startAudioRecording() else onNotify("مجوز میکروفون برای ضبط صوت لازم است.")
    }

    fun stopAndTranscribeAudio() {
        val rec = mediaRecorder
        val file = recordingFile
        mediaRecorder = null
        isRecordingAudio = false
        try {
            rec?.stop()
            rec?.release()
        } catch (_: Exception) {
        }
        if (file == null || !file.exists()) return
        if (!aiReady) {
            onNotify("برای رونویسی صوتی هوشمند، کلید GEMINI_API_KEY باید در GitHub Secrets تنظیم شود.")
            return
        }
        scope.launch {
            transcribingAudio = true
            statusError = null
            try {
                val dataUrl = withContext(Dispatchers.IO) { ReceiptStorage.audioFileToDataUrl(file) }
                val text = AiReceiptClient.transcribeAudio(serverUrl, dataUrl)
                if (text.isNotBlank()) {
                    val nextTranscript = if (voiceTranscript.isBlank()) text else "$voiceTranscript $text"
                    voiceTranscript = nextTranscript
                    if (autoAnalyze) {
                        onNotify("صدا با Gemini رونویسی شد؛ در حال پر کردن هوشمند سند...")
                        runSmartAnalysis(overrideTranscript = nextTranscript)
                    } else {
                        onNotify("فایل صوتی با Gemini رونویسی شد.")
                    }
                } else {
                    onNotify("متنی از صدا استخراج نشد؛ دوباره واضح‌تر صحبت کنید.")
                }
            } catch (ex: Exception) {
                statusError = "خطا در رونویسی صوتی Gemini: ${ex.message ?: "نامشخص"}"
                onNotify("خطا در رونویسی صدا: ${ex.message ?: "نامشخص"}")
            } finally {
                transcribingAudio = false
            }
        }
    }

    val duplicateCheck = remember(receipts, revTrackNum, revRefNum, revTxNum, revAmountText, revDate, selectedImageHash, showToman) {
        val amt = MoneyUtils.parseInputToRial(revAmountText, showToman) ?: 0L
        SmartReceiptParser.checkDuplicate(
            existing = receipts,
            trackingNumber = revTrackNum,
            referenceNumber = revRefNum,
            transactionNumber = revTxNum,
            amountRial = amt,
            dateJalali = revDate,
            imageHash = selectedImageHash
        )
    }

    val modeOptions = remember {
        listOf(
            SelectOption("EXPENSE", "هزینه / پرداخت"),
            SelectOption("CAPITAL_TOOL", "خرید ابزار سرمایه‌ای"),
            SelectOption("INCOME", "دریافت / درآمد"),
            SelectOption("STATEMENT", "صورت‌وضعیت (۱۰٪ سپرده)"),
            SelectOption("TRANSFER", "انتقال بین‌بانکی")
        )
    }
    val projectOptions = remember(projects) { projects.map { SelectOption(it.id, it.name, it.code) } }
    val bankOptions = remember(banks) { banks.map { SelectOption(it.id, it.bankName, it.ownerName) } }
    val crewOptions = remember(crews) { crews.map { SelectOption(it.id, it.name, it.operationType) } }
    val expenseOptions = remember { ChartOfAccounts.expenseAccounts.map { SelectOption(it.code, it.titleFa, it.code) } }
    val incomeOptions = remember { ChartOfAccounts.incomeAccounts.map { SelectOption(it.code, it.titleFa, it.code) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("اسکن هوشمند رسید و نوت صوتی", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                if (aiReady) "تحلیل خودکار عکس رسید و صدای فارسی با هوش مصنوعی Gemini فعال است"
                                else "برای فعال‌سازی Gemini مستقیم، کلید GEMINI_API_KEY را در GitHub Secrets اضافه کنید",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(
                            text = aiLabel,
                            isPositive = aiReady,
                            isNeutral = !aiReady
                        )
                    }

                    // Camera & Gallery Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = ::launchCamera,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("دوربین", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { galleryLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("گالری")
                        }
                    }

                    // Voice Note Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (isRecordingAudio) {
                                    stopAndTranscribeAudio()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) startAudioRecording() else audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            enabled = !transcribingAudio,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRecordingAudio) BrandCrimson else MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            if (transcribingAudio) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Text("رونویسی...")
                            } else {
                                Icon(
                                    if (isRecordingAudio) Icons.Default.Stop else Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isRecordingAudio) "توقف و تحلیل" else "ضبط صوتی AI", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = ::launchPersianVoiceInput,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text("گفتار گوشی", maxLines = 1)
                        }
                    }

                    // Selected Image Preview
                    selectedImageFile?.let { file ->
                        val bmp = remember(file.absolutePath) {
                            ReceiptStorage.decodeSampledBitmap(file.absolutePath, 960)
                        }
                        if (bmp != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { previewImagePath = file.absolutePath }
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "پیش‌نمایش رسید",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                                IconButton(
                                    onClick = {
                                        selectedImageFile = null
                                        selectedImageHash = null
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.Black.copy(alpha = 0.6f))
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "حذف", tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = userNote,
                        onValueChange = { userNote = it },
                        label = { Text("توضیح متنی رسید") },
                        placeholder = { Text("مثال: ۵ میلیون تومان تعمیر ویبره بنزینی پروژه آسمان، پیگیری 123456") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = voiceTranscript,
                        onValueChange = { voiceTranscript = it },
                        label = { Text("متن تبدیل‌شده از نوت صوتی") },
                        placeholder = { Text("دکمه «توضیح صوتی فارسی» را بزنید و صحبت کنید...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    statusError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = BrandAmber)
                    }

                    Button(
                        onClick = { runSmartAnalysis(forceOffline = false) },
                        enabled = !analyzing,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (analyzing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (analyzingOffline) "در حال تحلیل آفلاین با OCR گوشی..."
                                else "در حال تحلیل هوشمند با Gemini..."
                            )
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (aiReady) "تحلیل هوشمند با Gemini و جایگذاری سند" else "تحلیل متن / رسید (آفلاین)",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (aiReady) {
                        OutlinedButton(
                            onClick = { runSmartAnalysis(forceOffline = true) },
                            enabled = !analyzing,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تحلیل آفلاین مستقیم با OCR گوشی (بدون اینترنت)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Checkbox(checked = autoAnalyze, onCheckedChange = { autoAnalyze = it })
                        Text("تحلیل خودکار بلافاصله بعد از عکس یا ضبط صدا", style = MaterialTheme.typography.labelSmall)
                    }

                    if (!aiReady) {
                        TextButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text("وضعیت اتصال هوش مصنوعی در تنظیمات", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // 2. Review & Confirm Card
        activeDraft?.let { draft ->
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("۲. بازبینی و تأیید نهایی سند", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            StatusBadge(
                                text = if (draft.source == "GEMINI") "Gemini AI" else "آفلاین",
                                isPositive = draft.source == "GEMINI"
                            )
                        }

                        if (draft.warnings.isNotEmpty()) {
                            Surface(
                                color = BrandAmber.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = BrandAmber, modifier = Modifier.size(16.dp))
                                        Text("نکات نیازمند بررسی:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                    draft.warnings.forEach { w ->
                                        Text("• $w", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        if (draft.source == "OFFLINE" && (draft.rawOcrText.isNotBlank() || !draft.ocrError.isNullOrBlank())) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        if (draft.rawOcrText.isNotBlank()) {
                                            val eng = draft.ocrEngineLabel.ifBlank { "OCR آفلاین" }
                                            "متن خام خوانده‌شده ($eng):"
                                        } else {
                                            "پیام تشخیصی OCR آفلاین:"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        if (draft.rawOcrText.isNotBlank()) draft.rawOcrText.take(450) else draft.ocrError.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (duplicateCheck.isLikelyDuplicate) {
                            Surface(
                                color = BrandCrimson.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("هشدار احتمال تکراری بودن رسید!", fontWeight = FontWeight.Bold, color = BrandCrimson, style = MaterialTheme.typography.labelMedium)
                                    duplicateCheck.reasons.forEach { r ->
                                        Text("• $r", style = MaterialTheme.typography.labelSmall, color = BrandCrimson)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = ackDuplicate, onCheckedChange = { ackDuplicate = it })
                                        Text("بررسی کردم؛ با مسئولیت خودم ثبت شود", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        MoneyTextField(
                            value = revAmountText,
                            onValueChange = { revAmountText = it },
                            label = "مبلغ کل رسید",
                            inputIsToman = showToman
                        )

                        SelectionField(
                            label = "نوع سند",
                            selectedLabel = modeOptions.find { it.id == revMode }?.label ?: revMode,
                            options = modeOptions,
                            onSelect = { revMode = it.id }
                        )

                        if (revMode == "EXPENSE") {
                            SelectionField(
                                label = "سرفصل هزینه",
                                selectedLabel = ChartOfAccounts.titleOf(revAccountCode),
                                options = expenseOptions,
                                onSelect = { revAccountCode = it.id }
                            )
                        } else if (revMode == "INCOME") {
                            SelectionField(
                                label = "حساب منبع / بستانکار",
                                selectedLabel = ChartOfAccounts.titleOf(revAccountCode),
                                options = incomeOptions,
                                onSelect = { revAccountCode = it.id }
                            )
                        }

                        if (projectOptions.isNotEmpty()) {
                            SelectionField(
                                label = "پروژه مرتبط",
                                selectedLabel = projects.find { it.id == revProjectId }?.name ?: "عمومی / بدون پروژه",
                                options = projectOptions,
                                allowEmpty = true,
                                onSelect = { revProjectId = it.id }
                            )
                        }

                        if (bankOptions.isNotEmpty()) {
                            SelectionField(
                                label = if (revMode == "TRANSFER") "حساب بانکی مبدأ" else "حساب بانکی مجموعه",
                                selectedLabel = banks.find { it.id == revBankId }?.let { "${it.bankName} (${it.ownerName})" } ?: "بانک و صندوق عمومی",
                                options = bankOptions,
                                allowEmpty = revMode != "TRANSFER",
                                emptyLabel = "صندوق / بانک عمومی",
                                onSelect = { revBankId = it.id }
                            )
                            if (revMode == "TRANSFER") {
                                SelectionField(
                                    label = "حساب بانکی مقصد",
                                    selectedLabel = banks.find { it.id == revDestBankId }?.let { "${it.bankName} (${it.ownerName})" } ?: "انتخاب حساب مقصد",
                                    options = bankOptions,
                                    onSelect = { revDestBankId = it.id }
                                )
                            }
                        }

                        if (crewOptions.isNotEmpty() && revMode == "EXPENSE") {
                            SelectionField(
                                label = "اکیپ مرتبط (اختیاری)",
                                selectedLabel = crews.find { it.id == revCrewId }?.name ?: "بدون انتخاب",
                                options = crewOptions,
                                allowEmpty = true,
                                onSelect = { revCrewId = it.id }
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = revDate,
                                onValueChange = { revDate = MoneyUtils.toEnglishDigits(it) },
                                label = { Text("تاریخ شمسی") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = revTime,
                                onValueChange = { revTime = MoneyUtils.toEnglishDigits(it) },
                                label = { Text("ساعت") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = revTrackNum,
                                onValueChange = { revTrackNum = it },
                                label = { Text("شماره پیگیری") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = revRefNum,
                                onValueChange = { revRefNum = it },
                                label = { Text("شماره ارجاع") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = revTxNum,
                                onValueChange = { revTxNum = it },
                                label = { Text("شماره تراکنش") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = revDepositNum,
                                onValueChange = { revDepositNum = it },
                                label = { Text("شماره سپرده") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = revSourceBank,
                                onValueChange = { revSourceBank = it },
                                label = { Text("بانک مبدأ") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = revDestBank,
                                onValueChange = { revDestBank = it },
                                label = { Text("بانک مقصد") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val extractedExtra = listOfNotNull(
                            revSourceHolder.takeUnless { it.isBlank() || it == "نامشخص" }?.let { "دارنده مبدأ: $it" },
                            revDestHolder.takeUnless { it.isBlank() || it == "نامشخص" }?.let { "دارنده مقصد: $it" },
                            revSourceCard.takeUnless { it.isBlank() || it == "نامشخص" }?.let { "کارت مبدأ: $it" },
                            revDestCard.takeUnless { it.isBlank() || it == "نامشخص" }?.let { "کارت مقصد: $it" },
                            revIban.takeUnless { it.isBlank() || it == "نامشخص" }?.let { "شبا: $it" },
                            revBankStatus.takeUnless { it.isBlank() || it == "نامشخص" }?.let { "وضعیت تراکنش: $it" }
                        )
                        if (extractedExtra.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("جزئیات استخراج‌شده از رسید بانکی:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    extractedExtra.forEach { info ->
                                        Text("• $info", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        // Multi-item split rows
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تفکیک چندقلمی رسید (اختیاری)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { splitRows.add(ReceiptSplitRow()) }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("افزودن قلم")
                            }
                        }

                        splitRows.forEachIndexed { idx, row ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = row.title,
                                            onValueChange = { t -> splitRows[idx] = row.copy(title = t) },
                                            label = { Text("عنوان قلم") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { splitRows.removeAt(idx) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "حذف", tint = BrandCrimson)
                                        }
                                    }
                                    MoneyTextField(
                                        value = row.amountText,
                                        onValueChange = { a -> splitRows[idx] = row.copy(amountText = a) },
                                        label = "مبلغ قلم",
                                        inputIsToman = showToman
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = revDesc,
                            onValueChange = { revDesc = it },
                            label = { Text("شرح نهایی سند") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { activeDraft = null },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("انصراف")
                            }
                            Button(
                                onClick = {
                                    if (duplicateCheck.isLikelyDuplicate && !ackDuplicate) {
                                        onNotify("لطفاً هشدار تکراری بودن رسید را بررسی و تأیید کنید.")
                                        return@Button
                                    }
                                    val totalRial = MoneyUtils.parseInputToRial(revAmountText, showToman) ?: 0L
                                    if (totalRial <= 0L) {
                                        onNotify("مبلغ دقیق رسید را وارد کنید (مبلغ صفر یا نامشخص ثبت نمی‌شود).")
                                        return@Button
                                    }
                                    val projId = revProjectId.ifBlank { null }
                                    val bankId = revBankId.ifBlank { null }
                                    val crewId = revCrewId.ifBlank { null }
                                    val desc = revDesc.trim().ifEmpty { "ثبت از رسیدخوان هوشمند" }

                                    try {
                                        val draftLines = if (splitRows.isNotEmpty() && (revMode == "EXPENSE" || revMode == "CAPITAL_TOOL")) {
                                            var sum = 0L
                                            val list = mutableListOf<DraftJournalLine>()
                                            for (row in splitRows) {
                                                val amt = MoneyUtils.parseInputToRial(row.amountText, showToman) ?: 0L
                                                require(amt > 0L) { "مبلغ قلم «${row.title}» نامعتبر است." }
                                                sum += amt
                                                val code = if (revMode == "CAPITAL_TOOL") AccountCodes.CAPITAL_TOOLS_EQUIPMENT else row.accountCode
                                                list.add(DraftJournalLine(code, amt, 0L, projectId = projId, crewId = crewId, description = row.title.ifBlank { desc }))
                                            }
                                            require(sum == totalRial) { "جمع اقلام تفکیک‌شده با مبلغ کل رسید برابر نیست." }
                                            list.add(DraftJournalLine(AccountCodes.BANK_AND_CASH, 0L, totalRial, projectId = projId, bankAccountId = bankId, description = desc))
                                            list
                                        } else {
                                            when (revMode) {
                                                "INCOME" -> listOf(
                                                    DraftJournalLine(AccountCodes.BANK_AND_CASH, totalRial, 0L, projectId = projId, bankAccountId = bankId, description = desc),
                                                    DraftJournalLine(revAccountCode, 0L, totalRial, projectId = projId, description = desc)
                                                )
                                                "CAPITAL_TOOL" -> AccountingEngine.buildToolCapitalPurchaseLines(totalRial, bankId ?: "", projId)
                                                "STATEMENT" -> AccountingEngine.buildProgressStatementLines(totalRial, 1000, projectId = projId)
                                                "TRANSFER" -> {
                                                    require(!bankId.isNullOrBlank() && revDestBankId.isNotBlank() && bankId != revDestBankId) {
                                                        "برای انتقال بین‌بانکی، حساب مبدأ و مقصد متفاوت انتخاب کنید."
                                                    }
                                                    AccountingEngine.buildInterBankTransferLines(totalRial, bankId, revDestBankId)
                                                }
                                                else -> listOf(
                                                    DraftJournalLine(revAccountCode, totalRial, 0L, projectId = projId, crewId = crewId, description = desc),
                                                    DraftJournalLine(AccountCodes.BANK_AND_CASH, 0L, totalRial, projectId = projId, bankAccountId = bankId, description = desc)
                                                )
                                            }
                                        }
                                        AccountingEngine.validateBalanced(draftLines)

                                        val recId = UUID.randomUUID().toString()
                                        val recEntity = ReceiptEntity(
                                            id = recId,
                                            imageLocalPath = selectedImageFile?.absolutePath,
                                            imageHash = selectedImageHash,
                                            sourceBankName = revSourceBank,
                                            destBankName = revDestBank,
                                            trackingNumber = revTrackNum,
                                            referenceNumber = revRefNum,
                                            transactionNumber = revTxNum,
                                            depositNumber = revDepositNum,
                                            amountRial = totalRial,
                                            dateJalali = revDate.ifBlank { JalaliCalendar.todayJalali() },
                                            timeText = revTime.ifBlank { null },
                                            userNote = userNote.trim().ifBlank { null },
                                            voiceTranscript = voiceTranscript.trim().ifBlank { null },
                                            journalEntryId = "" // filled inside atomic callback
                                        )
                                        onPostReceipt(recEntity, revMode, revDate.ifBlank { JalaliCalendar.todayJalali() }, desc, projId, draftLines)
                                        activeDraft = null
                                        selectedImageFile = null
                                        selectedImageHash = null
                                        userNote = ""
                                        voiceTranscript = ""
                                        splitRows.clear()
                                    } catch (ex: IllegalArgumentException) {
                                        onNotify(ex.message ?: "خطا در اعتبارسنجی سند")
                                    }
                                },
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تأیید و ثبت قطعی")
                            }
                        }
                    }
                }
            }
        }

        // 3. Receipt Archive
        item {
            SectionHeader("آرشیو رسیدهای پیوست‌شده (${MoneyUtils.toPersianDigits(receipts.size.toString())})")
        }
        if (receipts.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "هنوز رسیدی در آرشیو گوشی ذخیره نشده است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(receipts, key = { it.id }) { rec ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                rec.userNote ?: rec.voiceTranscript ?: "رسید بانکی",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                listOfNotNull(
                                    rec.dateJalali?.let { MoneyUtils.toPersianDigits(it) },
                                    rec.trackingNumber?.takeUnless { it == "نامشخص" }?.let { "پیگیری: $it" },
                                    rec.sourceBankName?.takeUnless { it == "نامشخص" }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!rec.imageLocalPath.isNullOrBlank() && File(rec.imageLocalPath).exists()) {
                                TextButton(
                                    onClick = { previewImagePath = rec.imageLocalPath },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("مشاهده تصویر رسید", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        Text(
                            MoneyUtils.formatRial(rec.amountRial, showToman),
                            style = MaterialTheme.typography.labelLarge,
                            color = BrandEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    previewImagePath?.let { path ->
        val bmp = remember(path) { ReceiptStorage.decodeSampledBitmap(path, 1280) }
        AlertDialog(
            onDismissRequest = { previewImagePath = null },
            title = { Text("تصویر رسید") },
            text = {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "تصویر رسید",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Text("فایل تصویر یافت نشد.")
                }
            },
            confirmButton = {
                TextButton(onClick = { previewImagePath = null }) { Text("بستن") }
            }
        )
    }
}
