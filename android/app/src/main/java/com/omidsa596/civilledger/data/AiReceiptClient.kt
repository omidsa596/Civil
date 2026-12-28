package com.omidsa596.civilledger.data

import com.omidsa596.civilledger.BuildConfig
import com.omidsa596.civilledger.data.local.CrewEntity
import com.omidsa596.civilledger.data.local.PartnerEntity
import com.omidsa596.civilledger.data.local.ProjectEntity
import com.omidsa596.civilledger.domain.AccountCodes
import com.omidsa596.civilledger.domain.ChartOfAccounts
import com.omidsa596.civilledger.domain.JalaliCalendar
import com.omidsa596.civilledger.domain.SmartDraftItem
import com.omidsa596.civilledger.domain.SmartReceiptDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Smart AI client supporting zero-setup direct Gemini Interactions API calls
 * (via build-time injected BuildConfig.GEMINI_API_KEY from GitHub Secrets)
 * as well as an optional hosted CivilLedger AI backend proxy URL.
 *
 * Security invariant: Never hardcodes raw API keys in source control.
 */
object AiReceiptClient {
    private const val GEMINI_INTERACTIONS_ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/interactions"
    private const val GEMINI_MODEL = "gemini-helium"

    fun hasDirectKey(): Boolean = BuildConfig.GEMINI_API_KEY.isNotBlank()

    fun defaultServerUrl(): String = BuildConfig.DEFAULT_AI_SERVER_URL.trim().trimEnd('/')

    fun isAiConfigured(serverUrl: String): Boolean {
        return serverUrl.isNotBlank() || defaultServerUrl().isNotBlank() || hasDirectKey()
    }

    fun activeModeLabel(serverUrl: String): String {
        val effectiveServer = serverUrl.trim().ifBlank { defaultServerUrl() }
        return when {
            effectiveServer.isNotBlank() -> "Gemini سرور"
            hasDirectKey() -> "Gemini مستقیم"
            else -> "آفلاین"
        }
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        require(trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            "آدرس سرور باید با https:// یا http:// شروع شود."
        }
        return trimmed
    }

    private fun stripDataUrl(dataUrl: String): Pair<String, String> {
        val match = Regex("^data:([^;]+);base64,(.+)$", RegexOption.DOT_MATCHES_ALL).find(dataUrl)
        return if (match != null) {
            match.groupValues[1] to match.groupValues[2]
        } else {
            "image/jpeg" to dataUrl
        }
    }

    private fun postJson(
        endpointUrl: String,
        payload: JSONObject,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 60_000
    ): JSONObject {
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() } ?: ""
            if (code !in 200..299) {
                val errMsg = try {
                    val obj = JSONObject(body)
                    when {
                        obj.has("error") && obj.optJSONObject("error") != null ->
                            obj.getJSONObject("error").optString("message", "خطای سرویس ($code)")
                        else -> obj.optString("error", "خطای سرویس ($code)")
                    }
                } catch (_: Exception) {
                    "خطای سرویس ($code)"
                }
                val friendly = when (code) {
                    400, 401, 403 -> "کلید یا دسترسی Gemini معتبر نیست ($errMsg)."
                    429 -> "سقف درخواست Gemini موقتاً پر شده است. کمی بعد دوباره تلاش کنید."
                    404 -> "مدل یا مسیر سرویس یافت نشد ($errMsg)."
                    else -> errMsg
                }
                throw IllegalStateException(friendly)
            }
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    /** Robustly extracts model text from any Interactions API REST response variant. */
    private fun extractInteractionOutputText(resp: JSONObject): String {
        val direct = resp.optString("output_text", "").trim()
        if (direct.isNotEmpty()) return direct

        val steps = resp.optJSONArray("steps")
        if (steps != null) {
            val sb = StringBuilder()
            for (i in 0 until steps.length()) {
                val step = steps.optJSONObject(i) ?: continue
                val stepType = step.optString("type", "")
                if (stepType == "model_output" || stepType == "message" || stepType.isEmpty()) {
                    val stepText = step.optString("text", "")
                    if (stepText.isNotEmpty()) sb.append(stepText)
                    val content = step.optJSONArray("content")
                    if (content != null) {
                        for (j in 0 until content.length()) {
                            val part = content.optJSONObject(j) ?: continue
                            if (part.optString("type", "") == "text") {
                                sb.append(part.optString("text", ""))
                            }
                        }
                    }
                }
            }
            val joined = sb.toString().trim()
            if (joined.isNotEmpty()) return joined
        }

        val outputs = resp.optJSONArray("outputs")
        if (outputs != null) {
            val sb = StringBuilder()
            for (i in 0 until outputs.length()) {
                val out = outputs.optJSONObject(i) ?: continue
                if (out.optString("type", "") == "text") {
                    sb.append(out.optString("text", ""))
                }
            }
            val joined = sb.toString().trim()
            if (joined.isNotEmpty()) return joined
        }

        return ""
    }

    private fun stripMarkdownCodeFence(raw: String): String {
        val t = raw.trim()
        if (t.startsWith("```")) {
            val firstNewline = t.indexOf('\n')
            val withoutStart = if (firstNewline >= 0) t.substring(firstNewline + 1) else t.removePrefix("```")
            return withoutStart.removeSuffix("```").trim()
        }
        return t
    }

    private fun buildReceiptSystemInstruction(): String = """
شما یک حسابدار خبره پیمانکاری ساختمان در ایران هستید که رسیدهای بانکی (از جمله بانک قرض‌الحسنه رسالت، ملت، ملی، تجارت، صادرات، شتاب، ساتنا، پایا، کارت‌به‌کارت) و توضیحات متنی/صوتی کاربر را تحلیل می‌کنید.
قواعد قطعی و غیرقابل چشم‌پوشی:
1. هیچ عددی یا اطلاعاتی را حدس نزن و جعل نکن. هر فیلدی که روی رسید خوانا نیست یا وجود ندارد را دقیقاً "نامشخص" بگذار و برای مبلغ ناخوانا null برگردان.
2. شماره پیگیری، شماره ارجاع، شماره تراکنش و شماره سپرده را کاملاً جدا از هم بخوان و یکی فرض نکن.
3. مبلغ را به عدد صحیح ریال (بدون اعشار) برگردان. اگر واحد روی رسید یا توضیح کاربر «تومان» است، دقیقاً در ۱۰ ضرب کن تا به ریال تبدیل شود.
4. خرید ابزار جدید را با suggestedKind = TOOL_PURCHASE پیشنهاد بده (نه هزینه جاری).
5. تعمیر ابزار را با PROJECT_EXPENSE پیشنهاد بده.
6. علی‌الحساب اکیپ را CREW_ADVANCE پیشنهاد بده.
7. اگر توضیح یا رسید شامل چند قلم هزینه متفاوت است (مثل دریل، مته، لوازم مصرفی)، آن‌ها را در آرایه items تفکیک کن.
8. اگر اطلاعات پروژه، مرحله، دسته‌بندی یا شخص در متن/صدا آمده، از فهرست زمینه‌ی ارائه‌شده تطبیق بده و پیشنهاد بده.
9. تمام متن‌ها و هشدارها به فارسی شفاف و دقیق باشند.
""".trimIndent()

    private fun buildReceiptSchema(): JSONObject {
        val props = JSONObject().apply {
            fun strProp(desc: String) = JSONObject().put("type", "string").put("description", desc)
            put("sourceBankName", strProp("نام بانک مبدأ یا نامشخص"))
            put("destBankName", strProp("نام بانک مقصد یا نامشخص"))
            put("sourceCardNumber", strProp("شماره کارت مبدأ یا نامشخص"))
            put("destCardNumber", strProp("شماره کارت مقصد یا نامشخص"))
            put("sourceHolderName", strProp("نام دارنده حساب/کارت مبدأ یا نامشخص"))
            put("destHolderName", strProp("نام دارنده حساب/کارت مقصد یا نامشخص"))
            put("accountNumber", strProp("شماره حساب یا نامشخص"))
            put("iban", strProp("شماره شبا یا نامشخص"))
            put("transactionNumber", strProp("شماره تراکنش (متمایز از پیگیری و ارجاع) یا نامشخص"))
            put("trackingNumber", strProp("شماره پیگیری یا نامشخص"))
            put("referenceNumber", strProp("شماره ارجاع یا نامشخص"))
            put("depositNumber", strProp("شماره سپرده یا نامشخص"))
            put(
                "amountRial",
                JSONObject()
                    .put("type", JSONArray().put("integer").put("null"))
                    .put("description", "مبلغ کل به عدد صحیح ریال. اگر تومان بود در ۱۰ ضرب کن. اگر ناخوانا است null بگذار.")
            )
            put("currencyDetected", strProp("ریال یا تومان یا نامشخص"))
            put("dateJalali", strProp("تاریخ شمسی به فرمت YYYY/MM/DD یا نامشخص"))
            put("timeText", strProp("ساعت تراکنش HH:MM یا نامشخص"))
            put("sourceDescription", strProp("شرح مبدأ یا نامشخص"))
            put("destDescription", strProp("شرح مقصد یا نامشخص"))
            put("bankStatus", strProp("وضعیت تراکنش (موفق/ناموفق/نامشخص)"))
            put("bankNote", strProp("توضیحات بانک روی رسید یا نامشخص"))
            put(
                "suggestedKind",
                JSONObject()
                    .put("type", "string")
                    .put(
                        "enum",
                        JSONArray(
                            listOf(
                                "EMPLOYER_RECEIPT",
                                "CREW_PAYMENT",
                                "CREW_ADVANCE",
                                "DAILY_WORKER_PAYMENT",
                                "PROJECT_EXPENSE",
                                "TOOL_PURCHASE",
                                "PARTNER_CONTRIBUTION",
                                "PARTNER_EXPENSE_PAYMENT",
                                "PARTNER_DRAWING",
                                "PARTNER_EXECUTIVE_WAGE",
                                "BANK_TRANSFER",
                                "DEBT_PAYMENT",
                                "RECEIVABLE_COLLECTION",
                                "RETENTION_COLLECTION",
                                "PENALTY_CONTRACTOR",
                                "PENALTY_EMPLOYER",
                                "ADJUSTMENT"
                            )
                        )
                    )
            )
            put("suggestedProjectName", strProp("نام پروژه پیشنهادی از فهرست یا نامشخص"))
            put("suggestedStageName", strProp("نام مرحله پیشنهادی یا نامشخص"))
            put("suggestedCategoryName", strProp("نام دسته‌بندی هزینه پیشنهادی یا نامشخص"))
            put("suggestedPartnerOrCrewName", strProp("نام شریک/اکیپ/کارگر مرتبط یا نامشخص"))
            put(
                "warnings",
                JSONObject()
                    .put("type", "array")
                    .put("items", JSONObject().put("type", "string"))
                    .put("description", "هشدارها درباره بخش‌های ناخوانا، کمبود اطلاعات یا موارد نیازمند بررسی کاربر")
            )
            put(
                "items",
                JSONObject()
                    .put("type", "array")
                    .put(
                        "items",
                        JSONObject()
                            .put("type", "object")
                            .put(
                                "properties",
                                JSONObject()
                                    .put("title", JSONObject().put("type", "string"))
                                    .put("amountRial", JSONObject().put("type", JSONArray().put("integer").put("null")))
                                    .put("suggestedCategoryName", JSONObject().put("type", "string"))
                                    .put("note", JSONObject().put("type", "string"))
                            )
                            .put("required", JSONArray(listOf("title", "amountRial", "suggestedCategoryName", "note")))
                    )
                    .put("description", "اگر رسید/توضیح چندقلمی است هر قلم را جدا کن")
            )
            put("overallNote", strProp("خلاصه فارسی کوتاه برای بازبینی کاربر"))
        }

        val req = JSONArray(
            listOf(
                "sourceBankName", "destBankName", "sourceCardNumber", "destCardNumber",
                "sourceHolderName", "destHolderName", "accountNumber", "iban",
                "transactionNumber", "trackingNumber", "referenceNumber", "depositNumber",
                "amountRial", "currencyDetected", "dateJalali", "timeText",
                "sourceDescription", "destDescription", "bankStatus", "bankNote",
                "suggestedKind", "suggestedProjectName", "suggestedStageName",
                "suggestedCategoryName", "suggestedPartnerOrCrewName",
                "warnings", "items", "overallNote"
            )
        )

        return JSONObject()
            .put("type", "object")
            .put("properties", props)
            .put("required", req)
    }

    suspend fun checkHealth(baseUrl: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val target = baseUrl.trim().ifBlank { defaultServerUrl() }
        if (target.isNotBlank()) {
            return@withContext try {
                val clean = normalizeBaseUrl(target)
                val conn = (URL("$clean/api/health").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                }
                try {
                    val code = conn.responseCode
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
                    if (code in 200..299) {
                        val obj = JSONObject(body)
                        val aiReady = obj.optBoolean("aiConfigured", false)
                        true to if (aiReady) "اتصال سرور برقرار است و Gemini فعال است."
                        else "سرور پاسخ داد ولی کلید AI روی سرور تنظیم نشده است."
                    } else {
                        false to "پاسخ نامعتبر از سرور (کد $code)."
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (ex: Exception) {
                false to (ex.message ?: "خطا در برقراری ارتباط با سرور.")
            }
        }

        if (hasDirectKey()) {
            return@withContext try {
                val payload = JSONObject()
                    .put("model", GEMINI_MODEL)
                    .put("input", "پاسخ فقط: OK")
                    .put("store", false)
                    .put("generation_config", JSONObject().put("thinking_level", "minimal"))
                postJson(
                    endpointUrl = GEMINI_INTERACTIONS_ENDPOINT,
                    payload = payload,
                    headers = mapOf("x-goog-api-key" to BuildConfig.GEMINI_API_KEY),
                    timeoutMs = 20_000
                )
                true to "اتصال مستقیم به Gemini برقرار و آماده است."
            } catch (ex: Exception) {
                false to (ex.message ?: "خطا در اتصال مستقیم به Gemini.")
            }
        }

        false to "هنوز کلید GEMINI_API_KEY هنگام ساخت APK یا آدرس سرور تنظیم نشده است."
    }

    suspend fun transcribeAudio(baseUrl: String, audioDataUrl: String): String = withContext(Dispatchers.IO) {
        val effectiveServer = baseUrl.trim().ifBlank { defaultServerUrl() }
        if (effectiveServer.isNotBlank()) {
            val clean = normalizeBaseUrl(effectiveServer)
            val payload = JSONObject().put("audioDataUrl", audioDataUrl)
            val resp = postJson("$clean/api/transcribe-audio", payload, timeoutMs = 45_000)
            return@withContext resp.optString("transcript", "").trim()
        }

        require(hasDirectKey()) {
            "سرویس هوش مصنوعی فعال نیست (کلید GEMINI_API_KEY هنگام بیلد گیت‌هاب تنظیم نشده است)."
        }

        val (mimeType, b64) = stripDataUrl(audioDataUrl)
        val inputArr = JSONArray()
            .put(
                JSONObject()
                    .put("type", "audio")
                    .put("mime_type", mimeType)
                    .put("data", b64)
            )
            .put(
                JSONObject()
                    .put("type", "text")
                    .put("text", "متن فارسی این توضیح صوتی مالی پیمانکاری را دقیق و کامل بنویس.")
            )

        val payload = JSONObject()
            .put("model", GEMINI_MODEL)
            .put(
                "system_instruction",
                "فقط متن گفته‌شده به زبان فارسی را دقیق و بدون اضافه کردن توضیح اضافی یا علامت اضافه رونویسی کن. اعداد را واضح بنویس."
            )
            .put("input", inputArr)
            .put("store", false)

        val resp = postJson(
            endpointUrl = GEMINI_INTERACTIONS_ENDPOINT,
            payload = payload,
            headers = mapOf("x-goog-api-key" to BuildConfig.GEMINI_API_KEY),
            timeoutMs = 60_000
        )
        extractInteractionOutputText(resp).trim()
    }

    suspend fun scanReceipt(
        baseUrl: String,
        imageDataUrl: String?,
        userNote: String,
        voiceTranscript: String,
        projects: List<ProjectEntity>,
        crews: List<CrewEntity>,
        partners: List<PartnerEntity>
    ): SmartReceiptDraft = withContext(Dispatchers.IO) {
        val effectiveServer = baseUrl.trim().ifBlank { defaultServerUrl() }
        val ctxJson = JSONObject().apply {
            put("projects", JSONArray().apply {
                projects.forEach { p ->
                    put(JSONObject().put("id", p.id).put("name", p.name).put("code", p.code))
                }
            })
            put("crews", JSONArray().apply {
                crews.forEach { c ->
                    put(JSONObject().put("id", c.id).put("name", c.name).put("leader", c.leaderName))
                }
            })
            put("partners", JSONArray().apply {
                partners.forEach { p ->
                    put(JSONObject().put("id", p.id).put("name", p.name))
                }
            })
            put("categories", JSONArray().apply {
                ChartOfAccounts.expenseAccounts.forEach { acc ->
                    put(JSONObject().put("code", acc.code).put("title", acc.titleFa))
                }
            })
        }

        val draftJson: JSONObject = if (effectiveServer.isNotBlank()) {
            val clean = normalizeBaseUrl(effectiveServer)
            val payload = JSONObject().apply {
                if (!imageDataUrl.isNullOrBlank()) put("imageDataUrl", imageDataUrl)
                put("userNote", userNote)
                put("voiceTranscript", voiceTranscript)
                put("context", ctxJson)
            }
            val resp = postJson("$clean/api/scan-receipt", payload, timeoutMs = 65_000)
            resp.getJSONObject("draft")
        } else {
            require(hasDirectKey()) {
                "سرویس هوش مصنوعی فعال نیست (کلید GEMINI_API_KEY هنگام بیلد گیت‌هاب تنظیم نشده است)."
            }
            val inputParts = JSONArray()
            if (!imageDataUrl.isNullOrBlank()) {
                val (mimeType, b64) = stripDataUrl(imageDataUrl)
                inputParts.put(
                    JSONObject()
                        .put("type", "image")
                        .put("mime_type", mimeType)
                        .put("data", b64)
                )
            }
            val promptText = buildList {
                add("لطفاً این سند/رسید مالی و توضیحات کاربر را دقیق تحلیل کن و خروجی JSON مطابق اسکیما برگردان.")
                if (userNote.isNotBlank()) add("توضیح متنی کاربر: $userNote")
                if (voiceTranscript.isNotBlank()) add("متن تبدیل‌شده از توضیح صوتی کاربر: $voiceTranscript")
                add("زمینه سیستم (فهرست پروژه‌ها، اکیپ‌ها، شرکا و دسته‌بندی‌ها): $ctxJson")
            }.joinToString("\n")
            inputParts.put(JSONObject().put("type", "text").put("text", promptText))

            val payload = JSONObject()
                .put("model", GEMINI_MODEL)
                .put("system_instruction", buildReceiptSystemInstruction())
                .put("input", inputParts)
                .put("generation_config", JSONObject().put("thinking_level", "low"))
                .put("store", false)
                .put(
                    "response_format",
                    JSONObject()
                        .put("type", "text")
                        .put("mime_type", "application/json")
                        .put("schema", buildReceiptSchema())
                )

            val resp = postJson(
                endpointUrl = GEMINI_INTERACTIONS_ENDPOINT,
                payload = payload,
                headers = mapOf("x-goog-api-key" to BuildConfig.GEMINI_API_KEY),
                timeoutMs = 75_000
            )
            val rawText = stripMarkdownCodeFence(extractInteractionOutputText(resp))
            require(rawText.isNotBlank()) { "پاسخ معتبری از Gemini دریافت نشد." }
            JSONObject(rawText)
        }

        mapDraftJson(draftJson, userNote, voiceTranscript, projects, crews, partners)
    }

    private fun mapCategoryToAccountCode(suggestedKind: String, categoryName: String): String {
        val cat = categoryName.trim()
        return when {
            suggestedKind == "TOOL_PURCHASE" -> AccountCodes.CAPITAL_TOOLS_EQUIPMENT
            suggestedKind == "CREW_ADVANCE" -> AccountCodes.CREW_ADVANCE
            suggestedKind == "CREW_PAYMENT" -> AccountCodes.EXP_CREW_LABOR
            suggestedKind == "DAILY_WORKER_PAYMENT" -> AccountCodes.EXP_DAILY_LABOR
            suggestedKind == "PARTNER_EXECUTIVE_WAGE" -> AccountCodes.EXP_PARTNER_EXEC_WAGE
            suggestedKind == "EMPLOYER_RECEIPT" || suggestedKind == "RECEIVABLE_COLLECTION" -> AccountCodes.ACCOUNTS_RECEIVABLE
            suggestedKind == "RETENTION_COLLECTION" -> AccountCodes.RETENTION_RECEIVABLE
            suggestedKind == "PARTNER_CONTRIBUTION" -> AccountCodes.PARTNER_CAPITAL
            cat.contains("کاتر") -> AccountCodes.EXP_REPAIR_HYD_CUTTER
            cat.contains("ویبره بنزینی") || cat.contains("ویبراتور بنزینی") -> AccountCodes.EXP_REPAIR_GAS_VIBRATOR
            cat.contains("ویبره برقی") || cat.contains("ویبراتور برقی") -> AccountCodes.EXP_REPAIR_ELEC_VIBRATOR
            cat.contains("حمل ابزار") -> AccountCodes.EXP_TOOL_TRANSPORT
            cat.contains("ایاب") || cat.contains("سرویس") -> AccountCodes.EXP_CREW_TRANSPORT
            cat.contains("اسکان") || cat.contains("غذا") -> AccountCodes.EXP_CREW_LODGING
            cat.contains("اجاره") -> AccountCodes.EXP_TOOL_RENTAL
            cat.contains("روزمزد") -> AccountCodes.EXP_DAILY_LABOR
            cat.contains("اکیپ") -> AccountCodes.EXP_CREW_LABOR
            cat.contains("پیش‌بینی") -> AccountCodes.EXP_UNFORESEEN
            else -> AccountCodes.EXP_MISC
        }
    }

    private fun mapDraftJson(
        d: JSONObject,
        userNote: String,
        voiceTranscript: String,
        projects: List<ProjectEntity>,
        crews: List<CrewEntity>,
        partners: List<PartnerEntity>
    ): SmartReceiptDraft {
        val suggestedKind = d.optString("suggestedKind", "PROJECT_EXPENSE")
        val suggestedCategory = d.optString("suggestedCategoryName", "")
        val mode = when (suggestedKind) {
            "TOOL_PURCHASE" -> "CAPITAL_TOOL"
            "EMPLOYER_RECEIPT", "RECEIVABLE_COLLECTION", "RETENTION_COLLECTION", "PARTNER_CONTRIBUTION" -> "INCOME"
            "BANK_TRANSFER" -> "TRANSFER"
            else -> "EXPENSE"
        }
        val accCode = mapCategoryToAccountCode(suggestedKind, suggestedCategory)

        val amountObj = d.opt("amountRial")
        val amountRial = if (amountObj == null || amountObj == JSONObject.NULL) {
            null
        } else {
            d.optLong("amountRial").takeIf { it > 0L }
        }

        val dateRaw = d.optString("dateJalali", "نامشخص")
        val dateJalali = if (dateRaw.isBlank() || dateRaw == "نامشخص") JalaliCalendar.todayJalali() else dateRaw

        val projHint = d.optString("suggestedProjectName", "")
        val matchedProj = projects.firstOrNull {
            projHint.isNotBlank() && projHint != "نامشخص" &&
                (it.name.contains(projHint) || projHint.contains(it.name) || it.code == projHint)
        }

        val personHint = d.optString("suggestedPartnerOrCrewName", "")
        val matchedCrew = crews.firstOrNull {
            personHint.isNotBlank() && personHint != "نامشخص" &&
                (it.name.contains(personHint) || it.leaderName.contains(personHint) || personHint.contains(it.name))
        }
        val matchedPartner = partners.firstOrNull {
            personHint.isNotBlank() && personHint != "نامشخص" &&
                (it.name.contains(personHint) || personHint.contains(it.name))
        }

        val warns = mutableListOf<String>()
        val wArr = d.optJSONArray("warnings")
        if (wArr != null) {
            for (i in 0 until wArr.length()) {
                val w = wArr.optString(i, "")
                if (w.isNotBlank()) warns.add(w)
            }
        }

        val items = mutableListOf<SmartDraftItem>()
        val iArr = d.optJSONArray("items")
        if (iArr != null) {
            for (i in 0 until iArr.length()) {
                val obj = iArr.optJSONObject(i) ?: continue
                val itAmtObj = obj.opt("amountRial")
                val itAmt = if (itAmtObj == null || itAmtObj == JSONObject.NULL) null else obj.optLong("amountRial").takeIf { it > 0L }
                val itemCat = obj.optString("suggestedCategoryName", suggestedCategory)
                items.add(
                    SmartDraftItem(
                        title = obj.optString("title", "قلم هزینه"),
                        amountRial = itAmt,
                        accountCode = mapCategoryToAccountCode(suggestedKind, itemCat)
                    )
                )
            }
        }

        return SmartReceiptDraft(
            sourceBankName = d.optString("sourceBankName", "نامشخص"),
            destBankName = d.optString("destBankName", "نامشخص"),
            sourceCardNumber = d.optString("sourceCardNumber", "نامشخص"),
            destCardNumber = d.optString("destCardNumber", "نامشخص"),
            sourceHolderName = d.optString("sourceHolderName", "نامشخص"),
            destHolderName = d.optString("destHolderName", "نامشخص"),
            accountNumber = d.optString("accountNumber", "نامشخص"),
            iban = d.optString("iban", "نامشخص"),
            bankStatus = d.optString("bankStatus", "نامشخص"),
            currencyDetected = d.optString("currencyDetected", "نامشخص"),
            trackingNumber = d.optString("trackingNumber", "نامشخص"),
            referenceNumber = d.optString("referenceNumber", "نامشخص"),
            transactionNumber = d.optString("transactionNumber", "نامشخص"),
            depositNumber = d.optString("depositNumber", "نامشخص"),
            amountRial = amountRial,
            dateJalali = dateJalali,
            timeText = d.optString("timeText", "").takeUnless { it == "نامشخص" } ?: "",
            suggestedMode = mode,
            suggestedAccountCode = accCode,
            suggestedProjectId = matchedProj?.id,
            suggestedCrewId = matchedCrew?.id,
            suggestedPartnerId = matchedPartner?.id,
            overallNote = d.optString("overallNote", userNote.ifBlank { voiceTranscript }),
            warnings = warns,
            items = items,
            source = "GEMINI"
        )
    }
}
