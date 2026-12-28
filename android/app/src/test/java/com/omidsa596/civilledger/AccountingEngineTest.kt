package com.omidsa596.civilledger

import com.omidsa596.civilledger.domain.AccountCodes
import com.omidsa596.civilledger.domain.AccountingEngine
import com.omidsa596.civilledger.domain.DraftJournalLine
import com.omidsa596.civilledger.domain.JalaliCalendar
import com.omidsa596.civilledger.domain.MoneyUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountingEngineTest {
    @Test(expected = IllegalArgumentException::class)
    fun unbalancedEntryIsRejected() {
        AccountingEngine.validateBalanced(
            listOf(
                DraftJournalLine(AccountCodes.EXP_MISC, 100_000L, 0L),
                DraftJournalLine(AccountCodes.BANK_AND_CASH, 0L, 90_000L)
            )
        )
    }

    @Test
    fun progressStatementRecordsTenPercentRetentionAsReceivableAsset() {
        val lines = AccountingEngine.buildProgressStatementLines(
            grossRial = 4_500_000_000L,
            retentionBasisPoints = 1000
        )
        val retention = lines.first { it.accountCode == AccountCodes.RETENTION_RECEIVABLE }
        val ar = lines.first { it.accountCode == AccountCodes.ACCOUNTS_RECEIVABLE }
        assertEquals(450_000_000L, retention.debitRial)
        assertEquals(4_050_000_000L, ar.debitRial)
    }

    @Test
    fun interBankTransferIsBalancedAndNeutral() {
        val lines = AccountingEngine.buildInterBankTransferLines(200_000_000L, "b1", "b2")
        assertEquals(200_000_000L, lines.sumOf { it.debitRial })
        assertEquals(200_000_000L, lines.sumOf { it.creditRial })
        assertEquals(true, lines.all { it.accountCode == AccountCodes.BANK_AND_CASH })
    }

    @Test
    fun capitalToolPurchasePostsToAssetNotExpense() {
        val lines = AccountingEngine.buildToolCapitalPurchaseLines(380_000_000L, "b1")
        assertEquals(AccountCodes.CAPITAL_TOOLS_EQUIPMENT, lines.first().accountCode)
    }

    @Test
    fun reversalFlipsDebitAndCreditPreservingImmutability() {
        val orig = listOf(
            DraftJournalLine(AccountCodes.EXP_REPAIR_GAS_VIBRATOR, 50_000_000L, 0L),
            DraftJournalLine(AccountCodes.BANK_AND_CASH, 0L, 50_000_000L)
        )
        val rev = AccountingEngine.buildReversalLines(orig)
        assertEquals(50_000_000L, rev.first().creditRial)
        assertEquals(50_000_000L, rev.last().debitRial)
    }

    @Test
    fun exactJalaliConversionAndTomanTruncation() {
        val jalali = JalaliCalendar.gregorianToJalali(2024, 3, 20)
        assertEquals(Triple(1403, 1, 1), jalali)
        assertEquals(1_250_000L, MoneyUtils.rialToTomanTrunc(12_500_000L))
    }
}
