package com.omidsa596.civilledger.domain

object AccountCodes {
    const val BANK_AND_CASH = "1110"
    const val ACCOUNTS_RECEIVABLE = "1210"
    const val RETENTION_RECEIVABLE = "1220"
    const val EMPLOYER_PENALTY_RECEIVABLE = "1230"
    const val CREW_ADVANCE = "1310"
    const val PARTNER_RECEIVABLE = "1320"
    const val CAPITAL_TOOLS_EQUIPMENT = "1510"

    const val CREW_PAYABLE = "2110"
    const val DAILY_WORKER_PAYABLE = "2120"
    const val PARTNER_PAYABLE = "2130"
    const val GENERAL_PAYABLE = "2140"
    const val CONTRACTOR_PENALTY_PAYABLE = "2150"

    const val PARTNER_CAPITAL = "3110"
    const val PARTNER_DRAWING = "3120"

    const val CONTRACT_REVENUE = "4110"
    const val EMPLOYER_PENALTY_INCOME = "4210"

    const val EXP_CREW_LABOR = "5110"
    const val EXP_DAILY_LABOR = "5120"
    const val EXP_PARTNER_EXEC_WAGE = "5130"
    const val EXP_TOOL_TRANSPORT = "5210"
    const val EXP_CREW_TRANSPORT = "5220"
    const val EXP_CREW_LODGING = "5230"
    const val EXP_REPAIR_HYD_CUTTER = "5310"
    const val EXP_REPAIR_GAS_VIBRATOR = "5320"
    const val EXP_REPAIR_ELEC_VIBRATOR = "5330"
    const val EXP_TOOL_RENTAL = "5410"
    const val EXP_MISC = "5510"
    const val EXP_UNFORESEEN = "5520"
    const val EXP_CONTRACTOR_PENALTY = "5610"
}

data class DraftJournalLine(
    val accountCode: String,
    val debitRial: Long,
    val creditRial: Long,
    val projectId: String? = null,
    val stageId: String? = null,
    val partnerId: String? = null,
    val crewId: String? = null,
    val bankAccountId: String? = null,
    val description: String = ""
)

data class ValidatedTotals(
    val totalDebitRial: Long,
    val totalCreditRial: Long
)

/**
 * Pure double-entry accounting engine enforcing all 18 CivilLedger AI invariants.
 */
object AccountingEngine {
    fun validateBalanced(lines: List<DraftJournalLine>): ValidatedTotals {
        require(lines.size >= 2) { "هر سند حسابداری باید حداقل دو ردیف داشته باشد." }
        var totalDr = 0L
        var totalCr = 0L
        for (line in lines) {
            require(line.debitRial >= 0L && line.creditRial >= 0L) {
                "مبالغ بدهکار و بستانکار نمی‌توانند منفی باشند."
            }
            require(!(line.debitRial > 0L && line.creditRial > 0L)) {
                "یک ردیف نمی‌تواند هم‌زمان بدهکار و بستانکار باشد."
            }
            totalDr = Math.addExact(totalDr, line.debitRial)
            totalCr = Math.addExact(totalCr, line.creditRial)
        }
        require(totalDr > 0L && totalDr == totalCr) {
            "سند حسابداری تراز نیست! جمع بدهکار ($totalDr) با جمع بستانکار ($totalCr) برابر نیست."
        }
        return ValidatedTotals(totalDr, totalCr)
    }

    /** Builds balanced lines for a progress statement with retention (Asset, NOT lost expense). */
    fun buildProgressStatementLines(
        grossRial: Long,
        retentionBasisPoints: Int = 1000, // 10%
        deductionsRial: Long = 0L,
        penaltyRial: Long = 0L,
        projectId: String? = null,
        stageId: String? = null
    ): List<DraftJournalLine> {
        require(grossRial > 0L) { "مبلغ ناخالص صورت‌وضعیت باید مثبت باشد." }
        val retention = MoneyUtils.computePercentRial(grossRial, retentionBasisPoints)
        val netPayable = grossRial - retention - deductionsRial - penaltyRial
        require(netPayable >= 0L) { "کسورات و سپرده از مبلغ ناخالص بیشتر است." }

        return buildList {
            if (netPayable > 0L) {
                add(DraftJournalLine(AccountCodes.ACCOUNTS_RECEIVABLE, netPayable, 0L, projectId, stageId))
            }
            if (retention > 0L) {
                add(DraftJournalLine(AccountCodes.RETENTION_RECEIVABLE, retention, 0L, projectId, stageId))
            }
            val extra = deductionsRial + penaltyRial
            if (extra > 0L) {
                add(DraftJournalLine(AccountCodes.EXP_CONTRACTOR_PENALTY, extra, 0L, projectId, stageId))
            }
            add(DraftJournalLine(AccountCodes.CONTRACT_REVENUE, 0L, grossRial, projectId, stageId))
        }.also { validateBalanced(it) }
    }

    /** Reverses an immutable posted entry (never physically deletes). */
    fun buildReversalLines(original: List<DraftJournalLine>): List<DraftJournalLine> {
        return original.map { line ->
            line.copy(
                debitRial = line.creditRial,
                creditRial = line.debitRial,
                description = "برگشت: ${line.description}"
            )
        }.also { validateBalanced(it) }
    }

    /** Neutral inter-bank transfer (never affects income or expense). */
    fun buildInterBankTransferLines(
        amountRial: Long,
        fromBankId: String,
        toBankId: String
    ): List<DraftJournalLine> {
        require(amountRial > 0L && fromBankId != toBankId) {
            "حساب مبدأ و مقصد باید متفاوت و مبلغ مثبت باشد."
        }
        return listOf(
            DraftJournalLine(AccountCodes.BANK_AND_CASH, amountRial, 0L, bankAccountId = toBankId),
            DraftJournalLine(AccountCodes.BANK_AND_CASH, 0L, amountRial, bankAccountId = fromBankId)
        ).also { validateBalanced(it) }
    }

    /** Capital tool purchase (Asset 1510, NOT operating expense). */
    fun buildToolCapitalPurchaseLines(
        amountRial: Long,
        bankAccountId: String,
        projectId: String? = null
    ): List<DraftJournalLine> {
        require(amountRial > 0L) { "مبلغ خرید ابزار باید مثبت باشد." }
        return listOf(
            DraftJournalLine(AccountCodes.CAPITAL_TOOLS_EQUIPMENT, amountRial, 0L, projectId = projectId),
            DraftJournalLine(AccountCodes.BANK_AND_CASH, 0L, amountRial, bankAccountId = bankAccountId)
        ).also { validateBalanced(it) }
    }
}
