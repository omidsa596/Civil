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
    val source: String = "OFFLINE", // GEMINI | OFFLINE
    val rawOcrText: String = "",
    val ocrError: String? = null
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
        "639347" to "پاسارگاد",
        "622106" to "پارسیان",
        "639194" to "پارسیان",
        "627884" to "پارسیان",
        "628023" to "مسکن",
        "603770" to "کشاورزی",
        "639217" to "کشاورزی",
        "589463" to "رفاه",
        "502806" to "شهر",
        "504706" to "شهر",
        "636214" to "آینده",
        "606373" to "مهر ایران",
        "627412" to "اقتصاد نوین",
        "639346" to "سینا",
        "627488" to "کارآفرین",
        "502938" to "دی",
        "627760" to "پست بانک",
        "639607" to "سرمایه",
        "627381" to "انصار",
        "639599" to "قوامین",
        "505785" to "ایران زمین",
        "505416" to "گردشگری",
        "606256" to "ملل",
        "505801" to "کوثر",
        "636949" to "حکمت ایرانیان",
        "639370" to "مهر اقتصاد",
        "628157" to "توسعه تعاون",
        "627648" to "توسعه صادرات",
        "627961" to "صنعت و معدن",
        "502908" to "توسعه تعاون",
        "502910" to "کارآفرین"
    )

    private fun bankFromCard(maskedCard: String?): String? {
        if (maskedCard.isNullOrBlank()) return null
        val prefix = maskedCard.filter { it.isDigit() }.take(6)
        return if (prefix.length == 6) cardBinToBank[prefix] else null
    }

    /**
     * Normalizes common ML Kit Latin OCR misreads inside receipt text while preserving
     * lowercase/hex transaction IDs (e.g., "143511261262d") intact.
     */
    private fun normalizeOcrNoise(raw: String): String {
        return MoneyUtils.toEnglishDigits(raw)
            .replace('–', '-')
            .replace('—', '-')
            .replace('−', '-')
            .replace('×', 'x')
            .replace('•', '*')
            .replace('·', '*')
            .replace('٬', ',')
            .replace('،', ',')
    }

    /** Repairs 'O'/'o' read as '0' and 'l'/'I' read as '1' inside tokens dominated by digits/separators. */
    private fun repairNumericToken(tok: String): String {
        if (tok.startsWith("IR", ignoreCase = true)) return tok
        val digitCount = tok.count { it.isDigit() }
        if (digitCount < 2) return tok
        val suspicious = tok.count { it == 'O' || it == 'o' || it == 'l' || it == 'I' }
        return if (suspicious > 0 && digitCount >= suspicious * 2) {
            tok.replace('O', '0').replace('o', '0').replace('I', '1').replace('l', '1')
        } else {
            tok
        }
    }

    private fun canonicalizeCard(raw: String): String {
        val normalized = raw
            .replace(Regex("""\s*[-_]\s*"""), "-")
            .replace(Regex("""\s+"""), "-")
            .replace('X', 'x')
        // Unspaced 16-char masked card (e.g., 504172xxxxxx5832 -> 5041-72xx-xxxx-5832)
        val formatted = if (!normalized.contains("-") && normalized.length == 16) {
            "${normalized.substring(0, 4)}-${normalized.substring(4, 8)}-${normalized.substring(8, 12)}-${normalized.substring(12, 16)}"
        } else {
            normalized
        }
        // Detect RTL-reversed display order: group-reversed (5832-xxxx-72xx-5041) OR char-reversed (2385-xxxx-xx27-1405)
        val parts = formatted.split("-")
        if (parts.size == 4) {
            val forwardPrefix = (parts[0] + parts[1]).filter { it.isDigit() }.take(6)
            if (forwardPrefix !in cardBinToBank) {
                val groupReversed = parts.reversed().joinToString("-")
                val groupRevPrefix = groupReversed.filter { it.isDigit() }.take(6)
                if (groupRevPrefix.length == 6 && groupRevPrefix in cardBinToBank) {
                    return groupReversed
                }
                val charReversed = parts.reversed().map { it.reversed() }.joinToString("-")
                val charRevPrefix = charReversed.filter { it.isDigit() }.take(6)
                if (charRevPrefix.length == 6 && charRevPrefix in cardBinToBank) {
                    return charReversed
                }
            }
        }
        return formatted
    }

    fun parseOffline(
        userNote: String,
        voiceTranscript: String,
        projects: List<ProjectEntity>,
        crews: List<CrewEntity>,
        partners: List<PartnerEntity>,
        ocrImageText: String = "",
        ocrError: String? = null
    ): SmartReceiptDraft {
        val userCombined = listOf(userNote.trim(), voiceTranscript.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        val ocrClean = ocrImageText.trim()
        val combinedRaw = listOf(userCombined, ocrClean).filter { it.isNotEmpty() }.joinToString("\n")
        val text = normalizeOcrNoise(combinedRaw)
        val ocrTextEn = normalizeOcrNoise(ocrClean)
        val ocrRepairedLines = ocrTextEn.lineSequence().map { line ->
            line.split(" ").joinToString(" ") { part ->
                if (part.contains(Regex("""[xX*]"""))) part else repairNumericToken(part)
            }
        }.joinToString("\n")
        val searchText = if (ocrRepairedLines.isNotBlank()) {
            listOf(normalizeOcrNoise(userCombined), ocrRepairedLines).filter { it.isNotEmpty() }.joinToString("\n")
        } else {
            text
        }
        val warnings = mutableListOf<String>()

        if (combinedRaw.isBlank()) {
            if (!ocrError.isNullOrBlank()) {
                warnings.add("خطا در اجرای OCR آفلاین روی گوشی: $ocrError")
            } else {
                warnings.add("متن یا عدد قابل خواندنی از تصویر یافت نشد. روی رسیدهای فارسی، کیفیت تصویر، زوم/برش یا Gemini آنلاین دقیق‌تر است.")
            }
            return SmartReceiptDraft(
                amountRial = null,
                dateJalali = JalaliCalendar.todayJalali(),
                overallNote = "",
                warnings = warnings,
                source = "OFFLINE",
                rawOcrText = ocrClean,
                ocrError = ocrError
            )
        }

        // 1. Extract IBAN first (IR + 22..24 digits, even with spaces inside) so card matcher never captures IBAN segments
        val compactForIban = searchText.replace(" ", "").replace("-", "")
        val ibanMatch = Regex("""(IR\d{22,24})""", RegexOption.IGNORE_CASE).find(compactForIban)?.groupValues?.get(1)?.uppercase() ?: "نامشخص"
        val ibanDigitsOnly = if (ibanMatch != "نامشخص") ibanMatch.removePrefix("IR") else ""

        // 2. Extract masked/unmasked cards (dashed, spaced, unspaced, Unicode ×/•, short masked, or RTL group/char-reversed)
        val cardCandidates = mutableListOf<String>()
        val cardPatterns = listOf(
            Regex("""(?<!\d)(\d{4}\s*[-\s_]\s*[xX*\d]{4}\s*[-\s_]\s*[xX*\d]{4}\s*[-\s_]\s*\d{4})(?!\d)"""),
            Regex("""(?<!\d)(\d{6}[xX*]{4,6}\d{4})(?!\d)"""),
            Regex("""(?<!\d)(\d{4}\s*[-\s_]*[xX*]{2,8}[-\s_]*\d{4})(?!\d)""")
        )
        for (pat in cardPatterns) {
            for (m in pat.findAll(searchText)) {
                val raw = m.groupValues[1]
                val rawDigits = raw.filter { it.isDigit() }
                // Exclude IBAN segments (e.g., "0560 6118 2800 5212")
                if (ibanDigitsOnly.isNotEmpty() && rawDigits.length >= 12 && ibanDigitsOnly.contains(rawDigits)) {
                    continue
                }
                val isMasked = raw.any { it == 'x' || it == 'X' || it == '*' }
                val canon = canonicalizeCard(raw)
                // For fully unmasked 16-digit matches, require a known Iranian bank BIN prefix
                if (!isMasked && bankFromCard(canon) == null) {
                    continue
                }
                if (cardCandidates.none { it.equals(canon, ignoreCase = true) }) {
                    cardCandidates.add(canon)
                }
            }
        }
        val sourceCard = cardCandidates.getOrNull(0) ?: "نامشخص"
        val destCard = cardCandidates.getOrNull(1) ?: "نامشخص"
        val cardDigitsSet = cardCandidates.flatMap { it.split("-", " ") }.toSet()

        // 3. Extract Jalali date (supports /, -, \, |, . with optional spaces and O/0 or l/1 OCR misreads)
        val dateRegex = Regex("""([1Il][34][O0-9]{2})\s*[/\-\\|.]\s*([O0-9]{1,2})\s*[/\-\\|.]\s*([O0-9]{1,2})""")
        val dateMatch = dateRegex.findAll(searchText).firstOrNull { m ->
            val mo = m.groupValues[2].replace('O', '0').replace('o', '0').toIntOrNull() ?: 0
            val dy = m.groupValues[3].replace('O', '0').replace('o', '0').toIntOrNull() ?: 0
            mo in 1..12 && dy in 1..31
        }
        val dateJalali = if (dateMatch != null) {
            val y = dateMatch.groupValues[1].replace('O', '0').replace('o', '0').replace('I', '1').replace('l', '1')
            val m = dateMatch.groupValues[2].replace('O', '0').replace('o', '0').padStart(2, '0')
            val d = dateMatch.groupValues[3].replace('O', '0').replace('o', '0').padStart(2, '0')
            "$y/$m/$d"
        } else {
            warnings.add("تاریخ در متن/تصویر یافت نشد؛ تاریخ امروز جایگذاری شد.")
            JalaliCalendar.todayJalali()
        }

        // 4. Extract time (HH:MM:SS or HH:MM with optional spaces around colon)
        val timeText = Regex("""(?<!\d)([01]?\d|2[0-3])\s*:\s*([0-5]\d)(?:\s*:\s*([0-5]\d))?(?!\d)""")
            .find(searchText)
            ?.let { m ->
                val hh = m.groupValues[1].padStart(2, '0')
                val mm = m.groupValues[2]
                val ss = m.groupValues[3]
                if (ss.isNotEmpty()) "$hh:$mm:$ss" else "$hh:$mm"
            } ?: ""

        // 5. Extract amount (first explicit Persian unit text, then grouped Rial number from OCR including < 1,000,000!)
        val groupedAmountCandidates = Regex("""(?<!\d)(\d{1,3}(?:[,.'\s]\d{3}){1,4})(?!\d)""")
            .findAll(ocrRepairedLines)
            .mapNotNull { m ->
                val raw = m.groupValues[1]
                // Skip pure space-separated card numbers like "5041 7200 1111 5832"
                if (raw.contains(" ") && !raw.contains(",") && !raw.contains(".") && raw.length >= 16) return@mapNotNull null
                val digits = raw.filter { it.isDigit() }
                if (digits.startsWith("09") && digits.length == 11) return@mapNotNull null // mobile phone
                digits.toLongOrNull()
            }
            .filter { it in 10_000L..99_999_999_999L }
            .distinct()
            .toList()
        // Prefer values with >= 2 separators (like 11,500,000) or the largest plausible receipt amount
        val groupedAmountRial = groupedAmountCandidates.firstOrNull { it >= 1_000_000L }
            ?: groupedAmountCandidates.firstOrNull()

        val textAmountRial = extractAmountRial(normalizeOcrNoise(userCombined))
        val ocrLabeledAmountRial = extractAmountRial(ocrRepairedLines)
        val amountRial = textAmountRial ?: ocrLabeledAmountRial ?: groupedAmountRial

        if (amountRial == null) {
            warnings.add("مبلغ دقیق در متن یا تصویر تشخیص داده نشد؛ لطفاً مبلغ را دستی وارد کنید (هرگز حدس زده نمی‌شود).")
        } else if (textAmountRial == null && ocrLabeledAmountRial == null && groupedAmountRial != null) {
            warnings.add("مبلغ از تصویر (به فرض ریال) استخراج شد؛ لطفاً ریال/تومان بودن آن را بررسی و تأیید کنید.")
        }

        // 6. Extract distinct receipt numbers (labeled first, then smart OCR token classification)
        var tracking = Regex("""(?:پیگیری|کد پیگیری)\s*[:#\-]?\s*(\d{4,24})""").find(searchText)?.groupValues?.get(1) ?: "نامشخص"
        var reference = Regex("""(?:ارجاع|شماره ارجاع|مرجع)\s*[:#\-]?\s*(\d{4,24})""").find(searchText)?.groupValues?.get(1) ?: "نامشخص"
        var txNumber = Regex("""(?:تراکنش|شماره تراکنش)\s*[:#\-]?\s*([A-Za-z0-9]{6,32})""").find(searchText)?.groupValues?.get(1) ?: "نامشخص"
        val depositNumber = Regex("""(?:سپرده|شماره سپرده)\s*[:#\-]?\s*(\d{4,24})""").find(searchText)?.groupValues?.get(1) ?: "نامشخص"

        if (ocrTextEn.isNotBlank()) {
            // Keep original ocrTextEn tokens for alphanumeric tx IDs (so 'd'/'a'/'f' hex chars are never mutated)
            val rawTokens = Regex("""\b[A-Za-z0-9]{4,24}\b""").findAll(ocrTextEn).map { it.value }.distinct().toList()
            val repairedTokens = Regex("""\b[0-9]{4,20}\b""").findAll(ocrRepairedLines).map { it.value }.distinct().toList()
            val amountStr = groupedAmountRial?.toString() ?: ""
            val dateYear = dateMatch?.groupValues?.get(1) ?: ""

            if (txNumber == "نامشخص") {
                // Resalat/Iranian alphanumeric transaction IDs contain both digits and letters (excluding cards/IBAN)
                txNumber = rawTokens.firstOrNull { tok ->
                    tok.length in 8..24 &&
                        tok.count { it.isDigit() } >= 4 &&
                        tok.any { it.isLetter() } &&
                        !tok.contains("xx", ignoreCase = true) &&
                        !tok.startsWith("IR", ignoreCase = true) &&
                        !tok.endsWith("IRR", ignoreCase = true) &&
                        !tok.endsWith("Rial", ignoreCase = true)
                } ?: "نامشخص"
            }
            if (reference == "نامشخص") {
                // 10-16 digit pure numeric RRN/reference number (excluding mobile numbers, IBAN, card numbers)
                reference = repairedTokens.firstOrNull { tok ->
                    tok.length in 10..16 &&
                        tok != amountStr &&
                        tok != txNumber &&
                        !tok.startsWith("09") &&
                        (ibanMatch == "نامشخص" || !ibanMatch.contains(tok))
                } ?: "نامشخص"
            }
            if (tracking == "نامشخص") {
                // 4-9 digit pure numeric tracking code (excluding year/time/amount/card fragments)
                tracking = repairedTokens.firstOrNull { tok ->
                    tok.length in 5..9 &&
                        tok !in cardDigitsSet &&
                        tok != amountStr &&
                        tok != reference &&
                        tok != txNumber &&
                        tok != dateYear &&
                        !tok.startsWith("140") &&
                        !tok.startsWith("139") &&
                        (amountStr.isEmpty() || !amountStr.endsWith(tok))
                } ?: "نامشخص"
            }
        }

        // 7. Bank names (text match first, then card BIN detection)
        val matchedBanks = bankNames.filter { searchText.contains(it) }
        val sourceBank = matchedBanks.firstOrNull() ?: bankFromCard(sourceCard.takeUnless { it == "نامشخص" }) ?: "نامشخص"
        val destBank = matchedBanks.getOrNull(1) ?: bankFromCard(destCard.takeUnless { it == "نامشخص" }) ?: "نامشخص"

        // 8. Classify mode & account code using CivilLedger invariants
        val isCapitalTool = capitalToolKeywords.any { searchText.contains(it) }
        val isRepair = repairKeywords.any { searchText.contains(it) }
        val isStatement = searchText.contains("صورت‌وضعیت") || searchText.contains("صورت وضعیت")
        val isTransfer = searchText.contains("انتقال") || (searchText.contains("کارت به کارت") && searchText.contains("بین حساب"))
        val isIncome = searchText.contains("دریافت") || searchText.contains("واریز کارفرما") || searchText.contains("علی‌الحساب کارفرما")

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
            searchText.contains("کاتر") -> AccountCodes.EXP_REPAIR_HYD_CUTTER
            searchText.contains("ویبره بنزینی") || searchText.contains("ویبراتور بنزینی") -> AccountCodes.EXP_REPAIR_GAS_VIBRATOR
            searchText.contains("ویبره برقی") || searchText.contains("ویبراتور برقی") -> AccountCodes.EXP_REPAIR_ELEC_VIBRATOR
            searchText.contains("حمل ابزار") || searchText.contains("کرایه ابزار") -> AccountCodes.EXP_TOOL_TRANSPORT
            searchText.contains("ایاب و ذهاب") || searchText.contains("سرویس اکیپ") || searchText.contains("کرایه") -> AccountCodes.EXP_CREW_TRANSPORT
            searchText.contains("اسکان") || searchText.contains("غذا") || searchText.contains("ناهار") || searchText.contains("شام") -> AccountCodes.EXP_CREW_LODGING
            searchText.contains("اجاره") -> AccountCodes.EXP_TOOL_RENTAL
            searchText.contains("روزمزد") || searchText.contains("کارگر") -> AccountCodes.EXP_DAILY_LABOR
            searchText.contains("اکیپ") || searchText.contains("قالب") || searchText.contains("آرماتور") || searchText.contains("بتن‌ریزی") -> AccountCodes.EXP_CREW_LABOR
            searchText.contains("پیش‌بینی") || searchText.contains("متفرقه") -> AccountCodes.EXP_UNFORESEEN
            else -> AccountCodes.EXP_MISC
        }

        // 9. Match project, crew, partner by name substring
        val matchedProject = projects.firstOrNull { p ->
            searchText.contains(p.name) || searchText.contains(p.code) ||
                p.name.split(" ").any { word -> word.length >= 4 && searchText.contains(word) }
        }
        val matchedCrew = crews.firstOrNull { c ->
            searchText.contains(c.name) || searchText.contains(c.leaderName) ||
                c.name.split(" ").any { word -> word.length >= 4 && searchText.contains(word) }
        }
        val matchedPartner = partners.firstOrNull { p ->
            searchText.contains(p.name)
        }

        warnings.add(
            if (ocrClean.isNotBlank()) "تحلیل آفلاین با OCR چندمرحله‌ای روی گوشی انجام شد (متن فارسی توضیحات فقط با Gemini آنلاین خوانده می‌شود). لطفاً فیلدها را بررسی کنید."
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
                if (ocrClean.isNotBlank()) "استخراج‌شده از تصویر رسید (آفلاین OCR)" else ""
            }.take(160),
            warnings = warnings,
            source = "OFFLINE",
            rawOcrText = ocrClean,
            ocrError = ocrError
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
