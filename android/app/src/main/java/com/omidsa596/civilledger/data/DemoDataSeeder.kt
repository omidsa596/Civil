package com.omidsa596.civilledger.data

import com.omidsa596.civilledger.data.local.AuditLogEntity
import com.omidsa596.civilledger.data.local.BankAccountEntity
import com.omidsa596.civilledger.data.local.CrewEntity
import com.omidsa596.civilledger.data.local.JournalEntryEntity
import com.omidsa596.civilledger.data.local.JournalLineEntity
import com.omidsa596.civilledger.data.local.LedgerDao
import com.omidsa596.civilledger.data.local.PartnerEntity
import com.omidsa596.civilledger.data.local.ProjectEntity
import com.omidsa596.civilledger.domain.AccountCodes
import com.omidsa596.civilledger.domain.AccountingEngine
import com.omidsa596.civilledger.domain.DraftJournalLine
import com.omidsa596.civilledger.domain.JalaliCalendar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Optional one-tap demo dataset seeder. Never runs automatically on first launch.
 */
object DemoDataSeeder {
    private fun nowIso(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        return sdf.format(Date())
    }

    suspend fun seedIfEmpty(dao: LedgerDao): Boolean {
        if (dao.getProjectCount() > 0 || dao.getEntryCount() > 0) {
            return false
        }

        val today = JalaliCalendar.todayJalali()
        val p1Id = "demo-prj-1"
        val p2Id = "demo-prj-2"
        val b1Id = "demo-bank-1"
        val b2Id = "demo-bank-2"
        val prt1Id = "demo-partner-1"
        val prt2Id = "demo-partner-2"
        val c1Id = "demo-crew-1"
        val c2Id = "demo-crew-2"

        dao.upsertPartner(
            PartnerEntity(prt1Id, "امید سعیدی", "مدیر اجرا و شریک فنی", "09120001122", 6000)
        )
        dao.upsertPartner(
            PartnerEntity(prt2Id, "حسین کریمی", "شریک مالی و تجهیز کارگاه", "09120003344", 4000)
        )

        dao.upsertBankAccount(
            BankAccountEntity(b1Id, "بانک ملت", "امید سعیدی", prt1Id, "4568901234", "6104337812345678", 0L, true)
        )
        dao.upsertBankAccount(
            BankAccountEntity(b2Id, "بانک ملی", "حسین کریمی", prt2Id, "0102938475", "6037997112349876", 0L, true)
        )

        dao.upsertProject(
            ProjectEntity(
                id = p1Id,
                code = "PRJ-101",
                name = "ساختمان مسکونی آسمان (بتن و اسکلت)",
                employerName = "شرکت عمران پارس",
                location = "تهران، منطقه ۲۲",
                startDateJalali = today,
                expectedEndDateJalali = today,
                status = "ACTIVE",
                contractAmountRial = 12_000_000_000L, // 1.2B Toman
                retentionPercentBasisPoints = 1000,
                scopeDescription = "اجرای کامل فونداسیون، ستون و سقف‌های وافل ۶ طبقه"
            )
        )
        dao.upsertProject(
            ProjectEntity(
                id = p2Id,
                code = "PRJ-102",
                name = "سوله صنعتی البرز",
                employerName = "گروه صنعتی مهر",
                location = "کرج، شهرک بهارستان",
                startDateJalali = today,
                expectedEndDateJalali = today,
                status = "ACTIVE",
                contractAmountRial = 6_500_000_000L, // 650M Toman
                retentionPercentBasisPoints = 1000,
                scopeDescription = "اجرای فونداسیون نواری و کفسازی بتنی لیزری"
            )
        )

        dao.upsertCrew(
            CrewEntity(c1Id, "اکیپ قالب‌بندی رحیمی", "محمد رحیمی", "09190001234", p1Id, "قالب‌بندی", 2_400_000_000L, 6_500_000L, true)
        )
        dao.upsertCrew(
            CrewEntity(c2Id, "اکیپ آرماتوربندی رضایی", "رضا رضایی", "09190005678", p1Id, "آرماتوربندی", 1_800_000_000L, 4_200_000L, true)
        )

        suspend fun post(
            number: String,
            kind: String,
            desc: String,
            projectId: String?,
            drafts: List<DraftJournalLine>
        ) {
            val totals = AccountingEngine.validateBalanced(drafts)
            val jeId = UUID.randomUUID().toString()
            val entry = JournalEntryEntity(
                id = jeId,
                entryNumber = number,
                dateJalali = today,
                kind = kind,
                description = desc,
                projectId = projectId,
                stageId = null,
                receiptId = null,
                totalDebitRial = totals.totalDebitRial,
                totalCreditRial = totals.totalCreditRial,
                status = "POSTED",
                reversalOfId = null,
                reversedById = null,
                createdAtIso = nowIso()
            )
            val lines = drafts.map {
                JournalLineEntity(
                    id = UUID.randomUUID().toString(),
                    journalEntryId = jeId,
                    accountCode = it.accountCode,
                    debitRial = it.debitRial,
                    creditRial = it.creditRial,
                    projectId = it.projectId ?: projectId,
                    stageId = it.stageId,
                    partnerId = it.partnerId,
                    crewId = it.crewId,
                    workerId = null,
                    bankAccountId = it.bankAccountId,
                    description = it.description.ifBlank { desc }
                )
            }
            val audit = AuditLogEntity(
                id = UUID.randomUUID().toString(),
                timestampIso = nowIso(),
                action = "DEMO_SEED",
                entityType = "JOURNAL_ENTRY",
                entityId = jeId,
                summary = "$number · $desc"
            )
            dao.postBalancedEntry(entry, lines, audit)
        }

        // 1. Opening partner capital
        post(
            "JE-0001", "OPENING", "آورده اولیه سرمایه شرکا به بانک ملت و ملی", null,
            listOf(
                DraftJournalLine(AccountCodes.BANK_AND_CASH, 3_000_000_000L, 0L, bankAccountId = b1Id, description = "واریز سرمایه امید سعیدی"),
                DraftJournalLine(AccountCodes.BANK_AND_CASH, 2_000_000_000L, 0L, bankAccountId = b2Id, description = "واریز سرمایه حسین کریمی"),
                DraftJournalLine(AccountCodes.PARTNER_CAPITAL, 0L, 3_000_000_000L, partnerId = prt1Id, description = "سرمایه امید سعیدی"),
                DraftJournalLine(AccountCodes.PARTNER_CAPITAL, 0L, 2_000_000_000L, partnerId = prt2Id, description = "سرمایه حسین کریمی")
            )
        )

        // 2. Progress statement #1 with 10% retention asset
        post(
            "JE-0002", "STATEMENT", "صورت‌وضعیت شماره ۱ پروژه آسمان (با ۱۰٪ سپرده حسن انجام کار)", p1Id,
            AccountingEngine.buildProgressStatementLines(
                grossRial = 4_500_000_000L,
                retentionBasisPoints = 1000,
                projectId = p1Id
            )
        )

        // 3. Employer payment received against AR
        post(
            "JE-0003", "INCOME", "دریافت علی‌الحساب صورت‌وضعیت ۱ از شرکت عمران پارس", p1Id,
            listOf(
                DraftJournalLine(AccountCodes.BANK_AND_CASH, 2_500_000_000L, 0L, projectId = p1Id, bankAccountId = b1Id),
                DraftJournalLine(AccountCodes.ACCOUNTS_RECEIVABLE, 0L, 2_500_000_000L, projectId = p1Id)
            )
        )

        // 4. Capital tool purchase (Asset 1510, NOT expense)
        post(
            "JE-0004", "CAPITAL_TOOL", "خرید دستگاه ویبراتور بنزینی و شلنگ (سرمایه ابزار)", p1Id,
            AccountingEngine.buildToolCapitalPurchaseLines(380_000_000L, b1Id, p1Id)
        )

        // 5. Crew labor expense & payment
        post(
            "JE-0005", "CREW_PAYMENT", "پرداخت حق‌الزحمه مرحله اول اکیپ قالب‌بندی رحیمی", p1Id,
            listOf(
                DraftJournalLine(AccountCodes.EXP_CREW_LABOR, 850_000_000L, 0L, projectId = p1Id, crewId = c1Id),
                DraftJournalLine(AccountCodes.BANK_AND_CASH, 0L, 850_000_000L, projectId = p1Id, bankAccountId = b1Id)
            )
        )

        // 6. Repair & transport expenses
        post(
            "JE-0006", "EXPENSE", "تعمیر کاتر هیدرولیک و حمل ابزار به کارگاه البرز", p2Id,
            listOf(
                DraftJournalLine(AccountCodes.EXP_REPAIR_HYD_CUTTER, 95_000_000L, 0L, projectId = p2Id),
                DraftJournalLine(AccountCodes.EXP_TOOL_TRANSPORT, 65_000_000L, 0L, projectId = p2Id),
                DraftJournalLine(AccountCodes.BANK_AND_CASH, 0L, 160_000_000L, projectId = p2Id, bankAccountId = b2Id)
            )
        )

        // 7. Neutral inter-bank transfer
        post(
            "JE-0007", "TRANSFER", "انتقال بین‌بانکی از ملت به ملی برای تنخواه کارگاه", null,
            AccountingEngine.buildInterBankTransferLines(400_000_000L, b1Id, b2Id)
        )

        return true
    }
}
