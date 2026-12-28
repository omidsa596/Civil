package com.omidsa596.civilledger.domain

/**
 * Exact integer money helpers using Long (Rial base unit).
 * Floating-point types (Float / Double) are strictly prohibited in accounting math.
 */
object MoneyUtils {
    fun rialToTomanTrunc(rial: Long): Long = rial / 10L

    fun tomanToRialExact(toman: Long): Long = Math.multiplyExact(toman, 10L)

    fun computePercentRial(amountRial: Long, percentBasisPoints: Int): Long {
        // 10% = 1000 basis points (avoids floating point rounding)
        return (amountRial.toBigInteger() * percentBasisPoints.toBigInteger() / 10000.toBigInteger()).toLong()
    }

    fun formatRial(amountRial: Long, showToman: Boolean = true): String {
        val abs = if (amountRial < 0) -amountRial else amountRial
        val display = if (showToman) rialToTomanTrunc(abs) else abs
        val grouped = display.toString().reversed().chunked(3).joinToString("٬").reversed()
        val sign = if (amountRial < 0) "−" else ""
        val unit = if (showToman) "تومان" else "ریال"
        return "$sign${toPersianDigits(grouped)} $unit"
    }

    fun formatPlainNumber(amountRial: Long, showToman: Boolean = true): String {
        val abs = if (amountRial < 0) -amountRial else amountRial
        val display = if (showToman) rialToTomanTrunc(abs) else abs
        val grouped = display.toString().reversed().chunked(3).joinToString("٬").reversed()
        val sign = if (amountRial < 0) "−" else ""
        return "$sign${toPersianDigits(grouped)}"
    }

    fun toEnglishDigits(text: String): String {
        return buildString(text.length) {
            for (ch in text) {
                when (ch) {
                    in '۰'..'۹' -> append(('0' + (ch - '۰')))
                    in '٠'..'٩' -> append(('0' + (ch - '٠')))
                    else -> append(ch)
                }
            }
        }
    }

    fun parseInputToRial(raw: String, inputIsToman: Boolean = true): Long? {
        val cleaned = toEnglishDigits(raw)
            .replace(",", "")
            .replace("٬", "")
            .replace("_", "")
            .replace(" ", "")
            .trim()
        if (cleaned.isEmpty()) return null
        val parsed = cleaned.toLongOrNull() ?: return null
        if (parsed < 0L) return null
        return try {
            if (inputIsToman) tomanToRialExact(parsed) else parsed
        } catch (_: ArithmeticException) {
            null
        }
    }

    fun toPersianDigits(text: String): String {
        val persian = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        return buildString(text.length) {
            for (ch in text) {
                append(if (ch in '0'..'9') persian[ch - '0'] else ch)
            }
        }
    }

    fun maskCard(card: String?): String {
        if (card.isNullOrBlank()) return "نامشخص"
        val clean = toEnglishDigits(card).filter { it.isDigit() }
        if (clean.length < 10) return toPersianDigits(clean)
        return toPersianDigits("${clean.take(4)}-****-****-${clean.takeLast(4)}")
    }
}
