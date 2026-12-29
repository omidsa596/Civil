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

private class GeminiHttpException(
    val httpCode: Int,
    val endpointLabel: String,
    override val message: String
) : IllegalStateException(message)

/**
 * Smart AI client supporting zero-setup direct Gemini calls
 * (via build-time injected BuildConfig.GEMINI_API_KEY from GitHub Secrets)
 * with resilient automatic fallback across:
 *   1. /v1beta/interactions (gemini-helium)
 *   2. /v1beta/models/gemini-helium:generateContent
 *   3. /v1beta/models/gemini-3.5-flash-lite:generateContent
 *   4. Dynamic live model lookup via GET /v1beta/models (only if all above return 404)
 *
 * Also supports an optional hosted CivilLedger AI backend proxy URL.
 * Security invariant: Never hardcodes raw API keys in source control.
 */
object AiReceiptClient {
    private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    private const val GEMINI_INTERACTIONS_ENDPOINT = "$GEMINI_BASE_URL/interactions"
    private const val PRIMARY_MODEL = "gemini-helium"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"

    private fun cleanKey(): String = BuildConfig.GEMINI_API_KEY.replace("\r", "").replace("\n", "").trim()

    fun hasDirectKey(): Boolean = cleanKey().isNotBlank()

    fun defaultServerUrl(): String {
        val raw = BuildConfig.DEFAULT_AI_SERVER_URL.replace("\r", "").replace("\n", "").trim().trimEnd('/')
        return if (raw.startsWith("https://") || raw.startsWith("http://")) raw else ""
    }

    fun isAiConfigured(serverUrl: String): Boolean {
        return serverUrl.isNotBlank() || defaultServerUrl().isNotBlank() || hasDirectKey()
    }

    fun activeModeLabel(serverUrl: String): String {
        val effectiveServer = serverUrl.trim().ifBlank { defaultServerUrl() }
        return when {
            hasDirectKey() -> "Gemini مستقیم"
            effectiveServer.isNotBlank() -> "Gemini سرور"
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

    private fun formatErrorDetail(code: Int, rawBody: String, endpointLabel: String): String {
        val parsedMsg = try {
            val obj = JSONObject(rawBody)
            when {
                obj.optJSONObject("error") != null ->
                    obj.getJSONObject("error").optString("message", "").trim()
                obj.has("error") -> obj.optString("error", "").trim()
                obj.has("message") -> obj.optString("message", "").trim()
                else -> ""
            }
        } catch (_: Exception) {
            rawBody.replace(Regex("<[^>]*>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(140)
        }
        val detail = parsedMsg.ifBlank { "HTTP $code" }
        return when (code) {
            400, 401, 403 -> "کلید یا دسترسی Gemini معتبر نیست ($endpointLabel: $detail)."
            429 -> "سقف درخواست رایگان Gemini موقتاً پر شده است ($detail). کمی بعد دوباره تلاش کنید."
            404 -> "مسیر یا مدل یافت نشد [$endpointLabel]: $detail"
            else -> "خطای سرویس [$endpointLabel] ($code): $detail"
        }
    }

    private fun postJson(
        endpointUrl: String,
        endpointLabel: String,
        payload: JSONObject,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 65_000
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
                throw GeminiHttpException(code, endpointLabel, formatErrorDetail(code, body, endpointLabel))
            }
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun getJson(
        endpointUrl: String,
        endpointLabel: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 15_000
    ): JSONObject {
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() } ?: ""
            if (code !in 200..299) {
                throw GeminiHttpException(code, endpointLabel, formatErrorDetail(code, body, endpointLabel))
            }
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    /** Discovers a live Gemini model supporting generateContent when hardcoded names return 404. */
    private fun discoverGenerateContentModel(apiKey: String): String? {
        return try {
            val resp = getJson(
                endpointUrl = "$GEMINI_BASE_URL/models",
                endpointLabel = "models",
                headers = mapOf("x-goog-api-key" to apiKey)
            )
            val arr = resp.optJSONArray("models") ?: return null
            val candidates = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                val name = m.optString("name", "").removePrefix("models/")
                val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
                var supportsGen = false
                for (j in 0 until methods.length()) {
                    if (methods.optString(j) == "generateContent") {
                        supportsGen = true
                        break
                    }
                }
                if (supportsGen && name.startsWith("gemini") &&
                    !name.contains("embedding") && !name.contains("tts") &&
                    !name.contains("imagen") && !name.contains("image") &&
                    !name.contains("audio") && !name.contains("live") &&
                    !name.contains("1.5") && !name.contains("2.0") &&
                    !name.contains("lyria") && !name.contains("veo")
                ) {
                    candidates.add(name)
                }
            }
            candidates.firstOrNull { it.contains("helium") }
                ?: candidates.firstOrNull { it.contains("flash-lite") }
                ?: candidates.firstOrNull { it.contains("flash") }
                ?: candidates.firstOrNull()
        } catch (_: Exception) {
            null
        }
    }

    /** Extracts text from Interactions API REST response variants. */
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

    /** Extracts text from classic generateContent REST response. */
    private fun extractGenerateContentText(resp: JSONObject): String {
        val candidates = resp.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val content = first.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val p = parts.optJSONObject(i) ?: continue
            sb.append(p.optString("text", ""))
        }
        return sb.toString().trim()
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

    /**
     * Resilient multi-endpoint runner:
     * 1) Tries /v1beta/interactions (gemini-helium)
     * 2) On 404/400/501 tries /v1beta/models/gemini-helium:generateContent
     * 3) On 404 tries /v1beta/models/gemini-3.5-flash-lite:generateContent
     * 4) On 404 tries live model discovery via GET /v1beta/models
     */
    private fun runGeminiDirectText(
        apiKey: String,
        systemInstruction: String,
        interactionInput: JSONArray,
        genContentParts: JSONArray,
        expectJson: Boolean,
        receiptSchema: JSONObject? = null
    ): Pair<String, String> {
        val authHeaders = mapOf("x-goog-api-key" to apiKey)
        var lastError: Exception? = null

        // Attempt 1: Official Interactions API
        try {
            val payload = JSONObject()
                .put("model", PRIMARY_MODEL)
                .put("system_instruction", systemInstruction)
                .put("input", interactionInput)
                .put("generation_config", JSONObject().put("thinking_level", "low"))
                .put("store", false)
            if (expectJson) {
                val fmt = JSONObject()
                    .put("type", "text")
                    .put("mime_type", "application/json")
                if (receiptSchema != null) fmt.put("schema", receiptSchema)
                payload.put("response_format", fmt)
            }
            val resp = postJson(GEMINI_INTERACTIONS_ENDPOINT, "interactions/$PRIMARY_MODEL", payload, authHeaders, 75_000)
            val txt = extractInteractionOutputText(resp)
            if (txt.isNotBlank()) return txt to "interactions/$PRIMARY_MODEL"
            lastError = IllegalStateException("پاسخ خالی از interactions/$PRIMARY_MODEL دریافت شد.")
        } catch (ex: GeminiHttpException) {
            lastError = ex
            if (ex.httpCode in listOf(401, 403, 429)) throw ex
        } catch (ex: Exception) {
            lastError = ex
        }

        // Attempts 2 & 3: Classic generateContent endpoint (universal REST compatibility)
        val modelQueue = mutableListOf(PRIMARY_MODEL, FALLBACK_MODEL)
        val tried = mutableSetOf<String>()
        var idx = 0
        while (idx < modelQueue.size) {
            val model = modelQueue[idx++]
            if (!tried.add(model)) continue
            try {
                val gcPayload = JSONObject()
                    .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
                    .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", genContentParts)))
                if (expectJson) {
                    gcPayload.put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
                }
                val resp = postJson(
                    endpointUrl = "$GEMINI_BASE_URL/models/$model:generateContent",
                    endpointLabel = "generateContent/$model",
                    payload = gcPayload,
                    headers = authHeaders,
                    timeoutMs = 75_000
                )
                val txt = extractGenerateContentText(resp)
                if (txt.isNotBlank()) return txt to "generateContent/$model"
                lastError = IllegalStateException("پاسخ خالی از generateContent/$model دریافت شد.")
            } catch (ex: GeminiHttpException) {
                lastError = ex
                if (ex.httpCode in listOf(401, 403, 429)) throw ex
                if (ex.httpCode == 404 && idx >= modelQueue.size && tried.size <= 2) {
                    discoverGenerateContentModel(apiKey)?.let { found ->
                        if (found !in tried) modelQueue.add(found)
                    }
                }
            } catch (ex: Exception) {
                lastError = ex
            }
        }

        throw lastError ?: IllegalStateException("اتصال به Gemini برقرار نشد.")
    }

    private fun buildReceiptSystemInstruction(includeJsonTemplate: Boolean): String {
        val base = """
شما یک حسابدار خبره پیمانکاری ساختمان در ایران هستید که رسیدهای بانکی (از جمله بانک قرض‌الحسنه رسالت، ملت، ملی، تجارت، صادرات، سپه، بلوبانک، شتاب، ساتنا، پایا، کارت‌به‌کارت) و توضیحات متنی/صوتی کاربر را دقیق تحلیل می‌کنید.
قواعد قطعی و غیرقابل چشم‌پوشی:
1. هیچ عددی یا اطلاعاتی را حدس نزن و جعل نکن. هر فیلدی که روی رسید خوانا نیست یا وجود ندارد را دقیقاً "نامشخص" بگذار و برای مبلغ ناخوانا null برگردان.
2. شماره پیگیری (trackingNumber)، شماره ارجاع (referenceNumber)، شماره تراکنش (transactionNumber - ممکن است شامل حروف و عدد باشد مثل رسید رسالت) و شماره سپرده (depositNumber) را کاملاً جدا از هم بخوان و هرگز یکی فرض نکن.
3. مبلغ را به عدد صحیح ریال (بدون اعشار و بدون کاما) برگردان. اگر واحد روی رسید یا توضیح کاربر «تومان» است، دقیقاً در ۱۰ ضرب کن تا به ریال تبدیل شود. اگر «ریال» است، همان عدد را بگذار.
4. خرید ابزار جدید را با suggestedKind = TOOL_PURCHASE پیشنهاد بده (نه هزینه جاری).
5. تعمیر ابزار را با suggestedKind = PROJECT_EXPENSE پیشنهاد بده.
6. علی‌الحساب اکیپ را CREW_ADVANCE پیشنهاد بده.
7. اگر توضیح یا رسید شامل چند قلم هزینه متفاوت است، آن‌ها را در آرایه items تفکیک کن.
8. نام پروژه، اکیپ یا شریک مرتبط را از فهرست زمینه‌ی ارائه‌شده تطبیق بده و پیشنهاد بده.
9. تاریخ شمسی را به فرمت YYYY/MM/DD (با ارقام انگلیسی) برگردان؛ ساعت را HH:MM.
10. تمام متن‌های توضیحی و هشدارها به فارسی شفاف و دقیق باشند.
""".trimIndent()

        if (!includeJsonTemplate) return base
        return base + "\n\nفقط یک شیء JSON معتبر با دقیقاً همین کلیدها برگردان:\n" + """
{
  "sourceBankName": "string یا نامشخص",
  "destBankName": "string یا نامشخص",
  "sourceCardNumber": "string یا نامشخص",
  "destCardNumber": "string یا نامشخص",
  "sourceHolderName": "string یا نامشخص",
  "destHolderName": "string یا نامشخص",
  "accountNumber": "string یا نامشخص",
  "iban": "string یا نامشخص",
  "transactionNumber": "string یا نامشخص",
  "trackingNumber": "string یا نامشخص",
  "referenceNumber": "string یا نامشخص",
  "depositNumber": "string یا نامشخص",
  "amountRial": 0,
  "currencyDetected": "ریال یا تومان یا نامشخص",
  "dateJalali": "YYYY/MM/DD یا نامشخص",
  "timeText": "HH:MM یا نامشخص",
  "sourceDescription": "string یا نامشخص",
  "destDescription": "string یا نامشخص",
  "bankStatus": "موفق یا ناموفق یا نامشخص",
  "bankNote": "string یا نامشخص",
  "suggestedKind": "EMPLOYER_RECEIPT | CREW_PAYMENT | CREW_ADVANCE | DAILY_WORKER_PAYMENT | PROJECT_EXPENSE | TOOL_PURCHASE | PARTNER_CONTRIBUTION | PARTNER_EXPENSE_PAYMENT | PARTNER_DRAWING | PARTNER_EXECUTIVE_WAGE | BANK_TRANSFER | DEBT_PAYMENT | RECEIVABLE_COLLECTION | RETENTION_COLLECTION | PENALTY_CONTRACTOR | PENALTY_EMPLOYER | ADJUSTMENT",
  "suggestedProjectName": "string یا نامشخص",
  "suggestedStageName": "string یا نامشخص",
  "suggestedCategoryName": "string یا نامشخص",
  "suggestedPartnerOrCrewName": "string یا نامشخص",
  "warnings": ["..."],
  "items": [{"title": "...", "amountRial": 0, "suggestedCategoryName": "...", "note": "..."}],
  "overallNote": "خلاصه فارسی کوتاه"
}
""".trimIndent()
    }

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
                                "EMPLOYER_RECEIPT", "CREW_PAYMENT", "CREW_ADVANCE",
                                "DAILY_WORKER_PAYMENT", "PROJECT_EXPENSE", "TOOL_PURCHASE",
                                "PARTNER_CONTRIBUTION", "PARTNER_EXPENSE_PAYMENT", "PARTNER_DRAWING",
                                "PARTNER_EXECUTIVE_WAGE", "BANK_TRANSFER", "DEBT_PAYMENT",
                                "RECEIVABLE_COLLECTION", "RETENTION_COLLECTION",
                                "PENALTY_CONTRACTOR", "PENALTY_EMPLOYER", "ADJUSTMENT"
                            )
                        )
                    )
            )
            put("suggestedProjectName", strProp("نام پروژه پیشنهادی از فهرست یا نامشخص"))
            put("suggestedStageName", strProp("نام مرحله پیشنهادی یا نامشخص"))
            put("suggestedCategoryName", strProp("نام دسته‌بندی هزینه پیشنهادی یا نامشخص"))
            put("suggestedPartnerOrCrewName", strProp("نام شریک/اکیپ/کارگر مرتبط یا نامشخص"))
            put("warnings", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")))
            put(
                "items",
                JSONObject().put("type", "array").put(
                    "items",
                    JSONObject().put("type", "object").put(
                        "properties",
                        JSONObject()
                            .put("title", JSONObject().put("type", "string"))
                            .put("amountRial", JSONObject().put("type", JSONArray().put("integer").put("null")))
                            .put("suggestedCategoryName", JSONObject().put("type", "string"))
                            .put("note", JSONObject().put("type", "string"))
                    ).put("required", JSONArray(listOf("title", "amountRial", "suggestedCategoryName", "note")))
                )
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
        return JSONObject().put("type", "object").put("properties", props).put("required", req)
    }

    suspend fun checkHealth(baseUrl: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val key = cleanKey()
        if (key.isNotBlank()) {
            return@withContext try {
                val (_, usedRoute) = runGeminiDirectText(
                    apiKey = key,
                    systemInstruction = "پاسخ فقط OK بده.",
                    interactionInput = JSONArray().put(JSONObject().put("type", "text").put("text", "OK")),
                    genContentParts = JSONArray().put(JSONObject().put("text", "OK")),
                    expectJson = false
                )
                true to "اتصال مستقیم به Gemini برقرار است ($usedRoute)."
            } catch (ex: Exception) {
                false to (ex.message ?: "خطا در اتصال مستقیم به Gemini.")
            }
        }

        val target = baseUrl.trim().ifBlank { defaultServerUrl() }
        if (target.isNotBlank()) {
            return@withContext try {
                val clean = normalizeBaseUrl(target)
                val obj = getJson("$clean/api/health", "server/health")
                val aiReady = obj.optBoolean("aiConfigured", false)
                true to if (aiReady) "اتصال سرور برقرار است و Gemini فعال است."
                else "سرور پاسخ داد ولی کلید AI روی سرور تنظیم نشده است."
            } catch (ex: Exception) {
                false to (ex.message ?: "خطا در برقراری ارتباط با سرور.")
            }
        }

        false to "هنوز کلید GEMINI_API_KEY هنگام ساخت APK یا آدرس سرور تنظیم نشده است."
    }

    suspend fun transcribeAudio(baseUrl: String, audioDataUrl: String): String = withContext(Dispatchers.IO) {
        val key = cleanKey()
        if (key.isNotBlank()) {
            val (mimeType, b64) = stripDataUrl(audioDataUrl)
            val sys = "فقط متن گفته‌شده به زبان فارسی را دقیق و بدون اضافه کردن توضیح اضافی رونویسی کن. اعداد و مبالغ را واضح بنویس."
            val prompt = "متن فارسی این توضیح صوتی مالی پیمانکاری را دقیق و کامل بنویس."

            val interactionInput = JSONArray()
                .put(JSONObject().put("type", "audio").put("mime_type", mimeType).put("data", b64))
                .put(JSONObject().put("type", "text").put("text", prompt))

            val genParts = JSONArray()
                .put(JSONObject().put("inline_data", JSONObject().put("mime_type", mimeType).put("data", b64)))
                .put(JSONObject().put("text", prompt))

            val (text, _) = runGeminiDirectText(
                apiKey = key,
                systemInstruction = sys,
                interactionInput = interactionInput,
                genContentParts = genParts,
                expectJson = false
            )
            return@withContext text.trim()
        }

        val effectiveServer = baseUrl.trim().ifBlank { defaultServerUrl() }
        require(effectiveServer.isNotBlank()) {
            "سرویس هوش مصنوعی فعال نیست (کلید GEMINI_API_KEY هنگام بیلد گیت‌هاب تنظیم نشده است)."
        }
        val clean = normalizeBaseUrl(effectiveServer)
        val payload = JSONObject().put("audioDataUrl", audioDataUrl)
        val resp = postJson("$clean/api/transcribe-audio", "server/transcribe", payload, timeoutMs = 45_000)
        resp.optString("transcript", "").trim()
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
        val key = cleanKey()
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

        val draftJson: JSONObject = if (key.isNotBlank()) {
            val promptText = buildList {
                add("لطفاً این سند/رسید مالی و توضیحات کاربر را دقیق تحلیل کن و خروجی JSON مطابق قالب خواسته‌شده برگردان.")
                if (userNote.isNotBlank()) add("توضیح متنی کاربر: $userNote")
                if (voiceTranscript.isNotBlank()) add("متن تبدیل‌شده از توضیح صوتی کاربر: $voiceTranscript")
                add("زمینه سیستم (فهرست پروژه‌ها، اکیپ‌ها، شرکا و دسته‌بندی‌ها): $ctxJson")
            }.joinToString("\n")

            val interactionInput = JSONArray()
            val genParts = JSONArray()
            if (!imageDataUrl.isNullOrBlank()) {
                val (mimeType, b64) = stripDataUrl(imageDataUrl)
                interactionInput.put(
                    JSONObject().put("type", "image").put("mime_type", mimeType).put("data", b64)
                )
                genParts.put(
                    JSONObject().put("inline_data", JSONObject().put("mime_type", mimeType).put("data", b64))
                )
            }
            interactionInput.put(JSONObject().put("type", "text").put("text", promptText))
            genParts.put(JSONObject().put("text", promptText))

            val (rawResp, _) = runGeminiDirectText(
                apiKey = key,
                systemInstruction = buildReceiptSystemInstruction(includeJsonTemplate = true),
                interactionInput = interactionInput,
                genContentParts = genParts,
                expectJson = true,
                receiptSchema = buildReceiptSchema()
            )
            val cleanJson = stripMarkdownCodeFence(rawResp)
            val startIdx = cleanJson.indexOf('{')
            val endIdx = cleanJson.lastIndexOf('}')
            val sliced = if (startIdx >= 0 && endIdx > startIdx) cleanJson.substring(startIdx, endIdx + 1) else cleanJson
            JSONObject(sliced)
        } else {
            require(effectiveServer.isNotBlank()) {
                "سرویس هوش مصنوعی فعال نیست (کلید GEMINI_API_KEY هنگام بیلد گیت‌هاب تنظیم نشده است)."
            }
            val clean = normalizeBaseUrl(effectiveServer)
            val payload = JSONObject().apply {
                if (!imageDataUrl.isNullOrBlank()) put("imageDataUrl", imageDataUrl)
                put("userNote", userNote)
                put("voiceTranscript", voiceTranscript)
                put("context", ctxJson)
            }
            val resp = postJson("$clean/api/scan-receipt", "server/scan", payload, timeoutMs = 65_000)
            resp.getJSONObject("draft")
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

        val fallbackNote = listOf(
            d.optString("sourceDescription", "").takeUnless { it == "نامشخص" },
            d.optString("bankNote", "").takeUnless { it == "نامشخص" },
            userNote.ifBlank { null },
            voiceTranscript.ifBlank { null }
        ).filterNotNull().distinct().joinToString(" · ")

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
            overallNote = d.optString("overallNote", "").ifBlank { fallbackNote },
            warnings = warns,
            items = items,
            source = "GEMINI"
        )
    }
}
