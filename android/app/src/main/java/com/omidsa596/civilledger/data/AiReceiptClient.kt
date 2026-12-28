package com.omidsa596.civilledger.data

import com.omidsa596.civilledger.data.local.CrewEntity
import com.omidsa596.civilledger.data.local.PartnerEntity
import com.omidsa596.civilledger.data.local.ProjectEntity
import com.omidsa596.civilledger.domain.AccountCodes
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
 * Calls the user's hosted CivilLedger AI backend proxy (/api/scan-receipt, /api/transcribe-audio, /api/health).
 * Never embeds or requests raw Gemini API keys inside the Android APK.
 */
object AiReceiptClient {
    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        require(trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            "آدرس سرور باید با https:// یا http:// شروع شود."
        }
        return trimmed
    }

    private fun postJson(endpointUrl: String, payload: JSONObject, timeoutMs: Int = 45_000): JSONObject {
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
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
                    JSONObject(body).optString("error", "خطای سرور ($code)")
                } catch (_: Exception) {
                    "خطای سرور ($code)"
                }
                throw IllegalStateException(errMsg)
            }
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun checkHealth(baseUrl: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val clean = normalizeBaseUrl(baseUrl)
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
                    true to if (aiReady) "اتصال برقرار است و سرویس Gemini فعال است." else "سرور پاسخ داد ولی کلید AI روی سرور تنظیم نشده است."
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

    suspend fun transcribeAudio(baseUrl: String, audioDataUrl: String): String = withContext(Dispatchers.IO) {
        val clean = normalizeBaseUrl(baseUrl)
        val payload = JSONObject().apply {
            put("audioDataUrl", audioDataUrl)
        }
        val resp = postJson("$clean/api/transcribe-audio", payload, timeoutMs = 45_000)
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
        val clean = normalizeBaseUrl(baseUrl)

        val ctxJson = JSONObject().apply {
            put("projects", JSONArray().apply {
                projects.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                    })
                }
            })
            put("crews", JSONArray().apply {
                crews.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("leader", c.leaderName)
                    })
                }
            })
            put("partners", JSONArray().apply {
                partners.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                    })
                }
            })
        }

        val payload = JSONObject().apply {
            if (!imageDataUrl.isNullOrBlank()) put("imageDataUrl", imageDataUrl)
            put("userNote", userNote)
            put("voiceTranscript", voiceTranscript)
            put("context", ctxJson)
        }

        val resp = postJson("$clean/api/scan-receipt", payload, timeoutMs = 60_000)
        val d = resp.getJSONObject("draft")

        val suggestedKind = d.optString("suggestedKind", "PROJECT_EXPENSE")
        val mode = when (suggestedKind) {
            "TOOL_PURCHASE" -> "CAPITAL_TOOL"
            "EMPLOYER_RECEIPT", "RECEIVABLE_COLLECTION", "RETENTION_COLLECTION", "PARTNER_CONTRIBUTION" -> "INCOME"
            "BANK_TRANSFER" -> "TRANSFER"
            else -> "EXPENSE"
        }

        val accCode = when (suggestedKind) {
            "TOOL_PURCHASE" -> AccountCodes.CAPITAL_TOOLS_EQUIPMENT
            "CREW_ADVANCE" -> AccountCodes.CREW_ADVANCE
            "CREW_PAYMENT" -> AccountCodes.EXP_CREW_LABOR
            "DAILY_WORKER_PAYMENT" -> AccountCodes.EXP_DAILY_LABOR
            "PARTNER_EXECUTIVE_WAGE" -> AccountCodes.EXP_PARTNER_EXEC_WAGE
            "EMPLOYER_RECEIPT", "RECEIVABLE_COLLECTION" -> AccountCodes.ACCOUNTS_RECEIVABLE
            "RETENTION_COLLECTION" -> AccountCodes.RETENTION_RECEIVABLE
            "PARTNER_CONTRIBUTION" -> AccountCodes.PARTNER_CAPITAL
            else -> AccountCodes.EXP_MISC
        }

        val amountObj = d.opt("amountRial")
        val amountRial = if (amountObj == null || amountObj == JSONObject.NULL) null else d.optLong("amountRial").takeIf { it > 0L }

        val dateRaw = d.optString("dateJalali", "نامشخص")
        val dateJalali = if (dateRaw.isBlank() || dateRaw == "نامشخص") JalaliCalendar.todayJalali() else dateRaw

        val projHint = d.optString("suggestedProjectName", "")
        val matchedProj = projects.firstOrNull { projHint.isNotBlank() && projHint != "نامشخص" && it.name.contains(projHint) }

        val personHint = d.optString("suggestedPartnerOrCrewName", "")
        val matchedCrew = crews.firstOrNull { personHint.isNotBlank() && personHint != "نامشخص" && it.name.contains(personHint) }
        val matchedPartner = partners.firstOrNull { personHint.isNotBlank() && personHint != "نامشخص" && it.name.contains(personHint) }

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
                items.add(
                    SmartDraftItem(
                        title = obj.optString("title", "قلم هزینه"),
                        amountRial = itAmt,
                        accountCode = accCode
                    )
                )
            }
        }

        SmartReceiptDraft(
            sourceBankName = d.optString("sourceBankName", "نامشخص"),
            destBankName = d.optString("destBankName", "نامشخص"),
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
