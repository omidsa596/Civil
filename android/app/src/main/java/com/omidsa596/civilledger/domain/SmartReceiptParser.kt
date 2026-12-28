package com.omidsa596.civilledger.domain

import com.omidsa596.civilledger.data.local.CrewEntity
import com.omidsa596.civilledger.data.local.PartnerEntity
import com.omidsa596.civilledger.data.local.ProjectEntity
import com.omidsa596.civilledger.data.local.ReceiptEntity

data class SmartDraftItem(
    val title: String,
    val amountRial: Long?,
    val accountCode: String
)

data class SmartReceiptDraft(
    val sourceBankName: String = "نامشخص",
    val destBankName: String = "نامشخص",
    val sourceCardNumber: String = "نامشخص",
    val destCardNumber: String = "نامشخص",
    val sourceHolderName: String = "نامشخص",
    val destHolderName: String = "نامشخص",
    val accountNumber: String = "نامشخص",
    val iban: String = "نامشخص",
    val bankStatus: String = "نامشخص",
    val currencyDetected: String = "نامشخص",
    val trackingNumber: String = "نامشخص",
    val referenceNumber: String = "نامشخص",
    val transactionNumber: String = "نامشخص",
    val depositNumber: String = "نامشخص",
    val amountRial: Long? = null,
    val dateJalali: String = JalaliCalendar.todayJalali(),
    val timeText: String = "",
    val suggestedMode: String = "EXPENSE", // EXPENSE | INCOME | TRANSFER | CAPITAL_TOOL | STATEMENT
    val suggestedAccountCode: String = AccountCodes.EXP_MISC,
    val suggestedProjectId: String? = null,
    val suggestedCrewId: String? = null,
    val suggestedPartnerId: String? = null,
    val overallNote: String = "",
    val warnings: List<String> = emptyList(),
    val items: List<SmartDraftItem> = emptyList(),
    val source: String = "OFFLINE" // GEMINI | OFFLINE
)

data class DuplicateCheckResult(
    val isLikelyDuplicate: Boolean,
    val reasons: List<String>
)

/**
 * Deterministic offline Persian parser & duplicate receipt detector.
 * Guarantees smart extraction works even with zero internet connection or no AI backend configured.
 * Never invents or guesses unreadable amounts — leaves null when absent.
 */
object SmartReceiptParser {
    private val bankNames = listOf(
        "قرض‌الحسنه رسالت", "رسالت", "ملت", "ملی", "تجارت", "صادرات",
        "سپه", "پاسارگاد", "پارسیان", "سامان", "کشاورزی", "مسکن",
        "رفاه", "شهر", "آینده", "بلوبانک", "بلو", "سینا", "اقتصاد نوین",
        "کارآفرین", "دی", "مهر ایران", "قوامین", "انصار", "پست بانک"
    )

    private val capitalToolKeywords = listOf(
        "خرید ابزار", "خرید دریل", "خرید دستگاه", "خرید ویبره", "خرید ویبراتور",
        "خرید قیچی", "خرید کاتر", "خرید قالب", "خرید تراز", "خرید ماله",
        "خرید پمپ", "خرید سنگ فرز", "خرید بتنیر", "خرید فرغون", "سرمایه‌ای"
    )

    private val repairKeywords = listOf(
        "تعمیر", "سرویس", "تعویض قطعه", "روغن", "تعمیرگاه", "تعمیر کاتر", "تعمیر ویبره", "تعمیر ویبراتور"
    )

    fun parseOffline(
        userNote: String,
        voiceTranscript: String,
        projects: List<ProjectEntity>,
        crews: List<CrewEntity>,
        partners: List<PartnerEntity>
    ): SmartReceiptDraft {
        val combinedRaw = listOf(userNote.trim(), voiceTranscript.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        val text = MoneyUtils.toEnglishDigits(combinedRaw)
        val warnings = mutableListOf<String>()

        if (combinedRaw.isBlank()) {
            warnings.add("متنی وارد نشده است. برای استخراج هوشمند می‌توانید توضیح صوتی/متنی وارد کنید یا سرور AI را متصل نمایید.")
            return SmartReceiptDraft(
                amountRial = null,
                dateJalali = JalaliCalendar.todayJalali(),
                overallNote = "",
                warnings = warnings,
                source = "OFFLINE"
            )
        }

        // 1. Extract amount (Toman/Rial/Million/Hezar)
        val amountRial = extractAmountRial(text)
        if (amountRial == null) {
            warnings.add("مبلغ دقیق در متن تشخیص داده نشد؛ لطفاً مبلغ را دستی وارد کنید (هرگز حدس زده نمی‌شود).")
        }

        // 2. Extract Jalali date (140x/xx/xx or 139x/xx/xx)
        val dateRegex = Regex("""(1[34]\d{2})[/\-](\d{1,2})[/\-](\d{1,2})""")
        val dateMatch = dateRegex.find(text)
        val dateJalali = if (dateMatch != null) {
            val y = dateMatch.groupValues[1]
            val m = dateMatch.groupValues[2].padStart(2, '0')
            val d = dateMatch.groupValues[3].padStart(2, '0')
            "$y/$m/$d"
        } else {
            warnings.add("تاریخ در متن یافت نشد؛ تاریخ امروز جایگذاری شد.")
            JalaliCalendar.todayJalali()
        }

        // 3. Extract time (HH:MM)
        val timeText = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""").find(text)?.value ?: ""

        // 4. Extract distinct receipt numbers
        val tracking = Regex("""(?:پیگیری|کد پیگیری)\s*[:#\-]?\s*(\d{4,24})""").find(text)?.groupValues?.get(1) ?: "نامشخص"
        val reference = Regex("""(?:ارجاع|شماره ارجاع|مرجع)\s*[:#\-]?\s*(\d{4,24})""").find(text)?.groupValues?.get(1) ?: "نامشخص"
        val txNumber = Regex("""(?:تراکنش|شماره تراکنش)\s*[:#\-]?\s*(\d{4,24})""").find(text)?.groupValues?.get(1) ?: "نامشخص"
        val depositNumber = Regex("""(?:سپرده|شماره سپرده)\s*[:#\-]?\s*(\d{4,24})""").find(text)?.groupValues?.get(1) ?: "نامشخص"

        // 5. Bank names
        val matchedBanks = bankNames.filter { text.contains(it) }
        val sourceBank = matchedBanks.firstOrNull() ?: "نامشخص"
        val destBank = matchedBanks.getOrNull(1) ?: "نامشخص"

        // 6. Classify mode & account code using CivilLedger invariants
        val isCapitalTool = capitalToolKeywords.any { text.contains(it) }
        val isRepair = repairKeywords.any { text.contains(it) }
        val isStatement = text.contains("صورت‌وضعیت") || text.contains("صورت وضعیت")
        val isTransfer = text.contains("انتقال") || text.contains("کارت به کارت") && text.contains("بین حساب")
        val isIncome = text.contains("دریافت") || text.contains("واریز کارفرما") || text.contains("علی‌الحساب کارفرما")

        val mode = when {
            isStatement -> "STATEMENT"
            isTransfer -> "TRANSFER"
            isCapitalTool && !isRepair -> "CAPITAL_TOOL"
            isIncome -> "INCOME"
            else -> "EXPENSE"
        }

        val accountCode = when {
            mode == "CAPITAL_TOOL" -> AccountCodes.CAPITAL_TOOLS_EQUIPMENT
            mode == "INCOME" -> AccountCodes.CONTRACT_REVENUE
            text.contains("کاتر") -> AccountCodes.EXP_REPAIR_HYD_CUTTER
            text.contains("ویبره بنزینی") || text.contains("ویبراتور بنزینی") -> AccountCodes.EXP_REPAIR_GAS_VIBRATOR
            text.contains("ویبره برقی") || text.contains("ویبراتور برقی") -> AccountCodes.EXP_REPAIR_ELEC_VIBRATOR
            text.contains("حمل ابزار") || text.contains("کرایه ابزار") -> AccountCodes.EXP_TOOL_TRANSPORT
            text.contains("ایاب و ذهاب") || text.contains("سرویس اکیپ") || text.contains("کرایه") -> AccountCodes.EXP_CREW_TRANSPORT
            text.contains("اسکان") || text.contains("غذا") || text.contains("ناهار") || text.contains("شام") -> AccountCodes.EXP_CREW_LODGING
            text.contains("اجاره") -> AccountCodes.EXP_TOOL_RENTAL
            text.contains("روزمزد") || text.contains("کارگر") -> AccountCodes.EXP_DAILY_LABOR
            text.contains("اکیپ") || text.contains("قالب") || text.contains("آرماتور") || text.contains("بتن‌ریزی") -> AccountCodes.EXP_CREW_LABOR
            text.contains("پیش‌بینی") || text.contains("متفرقه") -> AccountCodes.EXP_UNFORESEEN
            else -> AccountCodes.EXP_MISC
        }

        // 7. Match project, crew, partner by name substring
        val matchedProject = projects.firstOrNull { p ->
            text.contains(p.name) || text.contains(p.code) ||
                p.name.split(" ").any { word -> word.length >= 4 && text.contains(word) }
        }
        val matchedCrew = crews.firstOrNull { c ->
            text.contains(c.name) || text.contains(c.leaderName) ||
                c.name.split(" ").any { word -> word.length >= 4 && text.contains(word) }
        }
        val matchedPartner = partners.firstOrNull { p ->
            text.contains(p.name)
        }

        warnings.add("تحلیل آفلاین انجام شد؛ لطفاً پیش از ثبت قطعی تمام فیلدها را بررسی و تأیید کنید.")

        return SmartReceiptDraft(
            sourceBankName = sourceBank,
            destBankName = destBank,
            trackingNumber = tracking,
            referenceNumber = reference,
            transactionNumber = txNumber,
            depositNumber = depositNumber,
            amountRial = amountRial,
            dateJalali = dateJalali,
            timeText = timeText,
            suggestedMode = mode,
            suggestedAccountCode = accountCode,
            suggestedProjectId = matchedProject?.id,
            suggestedCrewId = matchedCrew?.id,
            suggestedPartnerId = matchedPartner?.id,
            overallNote = combinedRaw.take(160),
            warnings = warnings,
            source = "OFFLINE"
        )
    }

    fun extractAmountRial(textRaw: String): Long? {
        val text = MoneyUtils.toEnglishDigits(textRaw)
            .replace(",", "")
            .replace("٬", "")

        // Pattern: e.g. "12 میلیون تومان" or "2.5 میلیون"
        val millionMatch = Regex("""(\d+(?:\.\d+)?)\s*میلیون(?:\s*(تومان|ریال))?""").find(text)
        if (millionMatch != null) {
            val num = millionMatch.groupValues[1].toDoubleOrNull() ?: return null
            val unit = millionMatch.groupValues[2]
            val base = Math.round(num * 1_000_000.0)
            return if (unit == "ریال") base else Math.multiplyExact(base, 10L)
        }

        // Pattern: e.g. "850 هزار تومان"
        val thousandMatch = Regex("""(\d+(?:\.\d+)?)\s*هزار(?:\s*(تومان|ریال))?""").find(text)
        if (thousandMatch != null) {
            val num = thousandMatch.groupValues[1].toDoubleOrNull() ?: return null
            val unit = thousandMatch.groupValues[2]
            val base = Math.round(num * 1_000.0)
            return if (unit == "ریال") base else Math.multiplyExact(base, 10L)
        }

        // Pattern: e.g. "5000000 ریال" or "500000 تومان"
        val explicitMatch = Regex("""(\d{3,15})\s*(تومان|ریال)""").find(text)
        if (explicitMatch != null) {
            val n = explicitMatch.groupValues[1].toLongOrNull() ?: return null
            val unit = explicitMatch.groupValues[2]
            return if (unit == "ریال") n else try { Math.multiplyExact(n, 10L) } catch (_: ArithmeticException) { null }
        }

        // Pattern: "مبلغ 5000000" (assume Toman unless >= 10 digits)
        val labeledMatch = Regex("""مبلغ\s*[:\-]?\s*(\d{4,15})""").find(text)
        if (labeledMatch != null) {
            val n = labeledMatch.groupValues[1].toLongOrNull() ?: return null
            return try { Math.multiplyExact(n, 10L) } catch (_: ArithmeticException) { null }
        }

        return null
    }

    fun checkDuplicate(
        existing: List<ReceiptEntity>,
        trackingNumber: String,
        referenceNumber: String,
        transactionNumber: String,
        amountRial: Long,
        dateJalali: String,
        imageHash: String?
    ): DuplicateCheckResult {
        val reasons = mutableListOf<String>()
        val clean = { s: String? ->
            val t = s?.trim() ?: ""
            if (t.isEmpty() || t == "نامشخص") "" else MoneyUtils.toEnglishDigits(t)
        }
        val trk = clean(trackingNumber)
        val ref = clean(referenceNumber)
        val tx = clean(transactionNumber)
        val dt = clean(dateJalali)

        for (r in existing) {
            if (!imageHash.isNullOrBlank() && r.imageHash == imageHash) {
                reasons.add("تصویر رسید دقیقاً مشابه رسید ثبت‌شده در ${MoneyUtils.toPersianDigits(r.dateJalali ?: "")} است.")
                break
            }
            if (trk.isNotEmpty() && clean(r.trackingNumber) == trk) {
                reasons.add("شماره پیگیری $trk قبلاً ثبت شده است.")
            }
            if (ref.isNotEmpty() && clean(r.referenceNumber) == ref) {
                reasons.add("شماره ارجاع $ref قبلاً ثبت شده است.")
            }
            if (tx.isNotEmpty() && clean(r.transactionNumber) == tx) {
                reasons.add("شماره تراکنش $tx قبلاً ثبت شده است.")
            }
            if (amountRial > 0L && r.amountRial == amountRial && dt.isNotEmpty() && clean(r.dateJalali) == dt) {
                reasons.add("مبلغ و تاریخ این رسید با یک رسید قبلی یکسان است.")
            }
        }
        val uniqueReasons = reasons.distinct()
        return DuplicateCheckResult(uniqueReasons.isNotEmpty(), uniqueReasons)
    }
}
