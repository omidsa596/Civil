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

    private val cardBinToBank = mapOf(
        "504172" to "قرض‌الحسنه رسالت",
        "610433" to "ملت",
        "991975" to "ملت",
        "603799" to "ملی",
        "585983" to "تجارت",
        "627353" to "تجارت",
        "603769" to "صادرات",
        "589210" to "سپه",
        "621986" to "بلوبانک / سامان",
        "502229" to "پاسارگاد",
        "622106" to "پارسیان",
        "628023" to "مسکن",
        "603770" to "کشاورزی",
        "589463" to "رفاه",
        "502806" to "شهر",
        "636214" to "آینده",
        "606373" to "مهر ایران",
        "627412" to "اقتصاد نوین",
        "639346" to "سینا",
        "627488" to "کارآفرین",
        "502938" to "دی",
        "627760" to "پست بانک"
    )

    private fun bankFromCard(maskedCard: String?): String? {
        if (maskedCard.isNullOrBlank()) return null
        val prefix = maskedCard.filter { it.isDigit() }.take(6)
        return if (prefix.length == 6) cardBinToBank[prefix] else null
    }

    fun parseOffline(
        userNote: String,
        voiceTranscript: String,
        projects: List<ProjectEntity>,
        crews: List<CrewEntity>,
        partners: List<PartnerEntity>,
        ocrImageText: String = ""
    ): SmartReceiptDraft {
        val userCombined = listOf(userNote.trim(), voiceTranscript.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        val ocrClean = ocrImageText.trim()
        val combinedRaw = listOf(userCombined, ocrClean).filter { it.isNotEmpty() }.joinToString("\n")
        val text = MoneyUtils.toEnglishDigits(combinedRaw)
        val ocrTextEn = MoneyUtils.toEnglishDigits(ocrClean)
        val warnings = mutableListOf<String>()

        if (combinedRaw.isBlank()) {
            warnings.add("متن یا عدد قابل خواندنی یافت نشد. می‌توانید توضیح صوتی/متنی وارد کنید یا از Gemini آنلاین استفاده نمایید.")
            return SmartReceiptDraft(
                amountRial = null,
                dateJalali = JalaliCalendar.todayJalali(),
                overallNote = "",
                warnings = warnings,
                source = "OFFLINE"
            )
        }

        // 1. Extract cards (e.g. 5041-72xx-xxxx-5832 or 6104-33**-****-0850)
        val cardMatches = Regex("""\b(\d{4}[-\s]\d{2}[xX*\d]{2}[-\s][xX*\d]{4}[-\s]\d{4})\b""")
            .findAll(text)
            .map { it.value.replace(" ", "-") }
            .distinct()
            .toList()
        val sourceCard = cardMatches.getOrNull(0) ?: "نامشخص"
        val destCard = cardMatches.getOrNull(1) ?: "نامشخص"

        // 2. Extract IBAN (IR + 24 digits)
        val ibanMatch = Regex("""\b(IR\d{22,24})\b""", RegexOption.IGNORE_CASE).find(text.replace(" ", ""))?.value?.uppercase() ?: "نامشخص"

        // 3. Extract amount (first explicit Persian unit text, then comma-grouped Rial number from OCR)
        val commaAmountRial = Regex("""\b(\d{1,3}(?:,\d{3}){2,4})\b""")
            .findAll(ocrTextEn)
            .mapNotNull { it.groupValues[1].replace(",", "").toLongOrNull() }
            .firstOrNull { it >= 10_000L }
        val amountRial = extractAmountRial(MoneyUtils.toEnglishDigits(userCombined)) ?: commaAmountRial
        if (amountRial == null) {
            warnings.add("مبلغ دقیق در متن یا تصویر تشخیص داده نشد؛ لطفاً مبلغ را دستی وارد کنید (هرگز حدس زده نمی‌شود).")
        } else if (extractAmountRial(MoneyUtils.toEnglishDigits(userCombined)) == null && commaAmountRial != null) {
            warnings.add("مبلغ از تصویر (به فرض ریال) استخراج شد؛ لطفاً ریال/تومان بودن آن را بررسی و تأیید کنید.")
        }

        // 4. Extract Jalali date (140x/xx/xx or 139x/xx/xx)
        val dateRegex = Regex("""(1[34]\d{2})[/\-](\d{1,2})[/\-](\d{1,2})""")
        val dateMatch = dateRegex.find(text)
        val dateJalali = if (dateMatch != null) {
            val y = dateMatch.groupValues[1]
            val m = dateMatch.groupValues[2].padStart(2, '0')
            val d = dateMatch.groupValues[3].padStart(2, '0')
            "$y/$m/$d"
        } else {
            warnings.add("تاریخ در متن/تصویر یافت نشد؛ تاریخ امروز جایگذاری شد.")
            JalaliCalendar.todayJalali()
        }

        // 5. Extract time (HH:MM or HH:MM:SS)
        val timeText = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)(?::[0-5]\d)?\b""").find(text)?.value ?: ""

        // 6. Extract distinct receipt numbers (labeled first, then smart OCR token classification)
        var tracking = Regex("""(?:پیگیری|کد پیگیری)\s*[:#\-]?\s*(\d{4,24})""").find(text)?.groupValues?.get(1) ?: "نامشخص"
        var reference = Regex("""(?:ارجاع|شماره ارجاع|مرجع)\s*[:#\-]?\s*(\d{4,24})""").find(text)?.groupValues?.get(1) ?: "نامشخص"
        var txNumber = Regex("""(?:تراکنش|شماره تراکنش)\s*[:#\-]?\s*([A-Za-z0-9]{6,32})""").find(text)?.groupValues?.get(1) ?: "نامشخص"
        val depositNumber = Regex("""(?:سپرده|شماره سپرده)\s*[:#\-]?\s*(\d{4,24})""").find(text)?.groupValues?.get(1) ?: "نامشخص"

        if (ocrTextEn.isNotBlank()) {
            val tokens = Regex("""\b[A-Za-z0-9]{5,24}\b""").findAll(ocrTextEn).map { it.value }.distinct().toList()
            val cardDigitFragments = cardMatches.flatMap { it.split("-", " ") }.toSet()
            val amountStr = commaAmountRial?.toString() ?: ""

            if (txNumber == "نامشخص") {
                // Resalat/Iranian alphanumeric transaction IDs contain both digits and letters (excluding cards like 72xx)
                txNumber = tokens.firstOrNull { tok ->
                    tok.length in 8..24 &&
                        tok.any { it.isDigit() } &&
                        tok.any { it.isLetter() } &&
                        !tok.contains("xx", ignoreCase = true) &&
                        !tok.startsWith("IR", ignoreCase = true)
                } ?: "نامشخص"
            }
            if (reference == "نامشخص") {
                // 11-16 digit pure numeric RRN/reference number
                reference = tokens.firstOrNull { tok ->
                    tok.length in 10..16 && tok.all { it.isDigit() } && tok != amountStr && tok != txNumber
                } ?: "نامشخص"
            }
            if (tracking == "نامشخص") {
                // 5-7 digit pure numeric tracking code (excluding year/time/amount/card fragments)
                tracking = tokens.firstOrNull { tok ->
                    tok.length in 5..7 &&
                        tok.all { it.isDigit() } &&
                        tok !in cardDigitFragments &&
                        tok != amountStr &&
                        tok != reference &&
                        tok != txNumber &&
                        !tok.startsWith("140") &&
                        !tok.startsWith("139")
                } ?: "نامشخص"
            }
        }

        // 7. Bank names (text match first, then card BIN detection)
        val matchedBanks = bankNames.filter { text.contains(it) }
        val sourceBank = matchedBanks.firstOrNull() ?: bankFromCard(sourceCard.takeUnless { it == "نامشخص" }) ?: "نامشخص"
        val destBank = matchedBanks.getOrNull(1) ?: bankFromCard(destCard.takeUnless { it == "نامشخص" }) ?: "نامشخص"

        // 8. Classify mode & account code using CivilLedger invariants
        val isCapitalTool = capitalToolKeywords.any { text.contains(it) }
        val isRepair = repairKeywords.any { text.contains(it) }
        val isStatement = text.contains("صورت‌وضعیت") || text.contains("صورت وضعیت")
        val isTransfer = text.contains("انتقال") || (text.contains("کارت به کارت") && text.contains("بین حساب"))
        val isIncome = text.contains("دریافت") || text.contains("واریز کارفرما") || text.contains("علی‌الحساب کارفرما")

        val mode = when {
            isStatement -> "STATEMENT"
            isTransfer && destCard != "نامشخص" -> "EXPENSE" // default safe until user chooses transfer banks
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

        // 9. Match project, crew, partner by name substring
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

        warnings.add(
            if (ocrClean.isNotBlank()) "تحلیل آفلاین با OCR روی گوشی انجام شد (برای خواندن توضیحات فارسی، Gemini آنلاین دقیق‌تر است). لطفاً همه فیلدها را بررسی کنید."
            else "تحلیل آفلاین انجام شد؛ لطفاً پیش از ثبت قطعی تمام فیلدها را بررسی و تأیید کنید."
        )

        return SmartReceiptDraft(
            sourceBankName = sourceBank,
            destBankName = destBank,
            sourceCardNumber = sourceCard,
            destCardNumber = destCard,
            iban = ibanMatch,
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
            overallNote = userCombined.ifBlank {
                if (ocrClean.isNotBlank()) "استخراج‌شده از تصویر رسید (آفلاین)" else ""
            }.take(160),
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
