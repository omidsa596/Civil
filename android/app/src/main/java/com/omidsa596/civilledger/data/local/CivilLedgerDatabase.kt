package com.omidsa596.civilledger.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    // Projects
    @Query("SELECT * FROM projects ORDER BY code ASC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT COUNT(*) FROM projects")
    suspend fun getProjectCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    // Partners
    @Query("SELECT * FROM partners ORDER BY name ASC")
    fun observePartners(): Flow<List<PartnerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPartner(partner: PartnerEntity)

    // Bank Accounts
    @Query("SELECT * FROM bank_accounts ORDER BY bankName ASC")
    fun observeBankAccounts(): Flow<List<BankAccountEntity>>

    @Query("SELECT * FROM bank_accounts")
    suspend fun getBankAccountsOnce(): List<BankAccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBankAccount(bank: BankAccountEntity)

    // Crews
    @Query("SELECT * FROM crews ORDER BY name ASC")
    fun observeCrews(): Flow<List<CrewEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCrew(crew: CrewEntity)

    @Query("DELETE FROM crews WHERE id = :crewId")
    suspend fun deleteCrew(crewId: String)

    // Daily Workers
    @Query("SELECT * FROM daily_workers ORDER BY name ASC")
    fun observeDailyWorkers(): Flow<List<DailyWorkerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyWorker(worker: DailyWorkerEntity)

    // Journal Entries & Lines
    @Query("SELECT * FROM journal_entries ORDER BY dateJalali DESC, entryNumber DESC")
    fun observeJournalEntries(): Flow<List<JournalEntryEntity>>

    @Query("SELECT COUNT(*) FROM journal_entries")
    suspend fun getEntryCount(): Int

    @Query("SELECT * FROM journal_entries WHERE id = :entryId LIMIT 1")
    suspend fun getJournalEntryById(entryId: String): JournalEntryEntity?

    @Query("SELECT * FROM journal_lines")
    fun observeAllJournalLines(): Flow<List<JournalLineEntity>>

    @Query("SELECT * FROM journal_lines WHERE journalEntryId = :entryId")
    suspend fun getLinesForEntry(entryId: String): List<JournalLineEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJournalEntry(entry: JournalEntryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJournalLines(lines: List<JournalLineEntity>)

    @Query("UPDATE journal_entries SET status = 'REVERSED', reversedById = :reversedById WHERE id = :entryId")
    suspend fun markEntryReversed(entryId: String, reversedById: String)

    // Audit Logs
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("SELECT * FROM audit_logs ORDER BY timestampIso DESC LIMIT 200")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    // Receipts Archive
    @Query("SELECT * FROM receipts ORDER BY dateJalali DESC, id DESC")
    fun observeReceipts(): Flow<List<ReceiptEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReceipt(receipt: ReceiptEntity)

    // Aggregate Balances
    @Query("SELECT COALESCE(SUM(debitRial), 0) - COALESCE(SUM(creditRial), 0) FROM journal_lines WHERE accountCode = :code")
    fun observeAccountNetDebit(code: String): Flow<Long>

    @Transaction
    suspend fun postBalancedEntry(
        entry: JournalEntryEntity,
        lines: List<JournalLineEntity>,
        audit: AuditLogEntity
    ) {
        val drSum = lines.sumOf { it.debitRial }
        val crSum = lines.sumOf { it.creditRial }
        require(drSum > 0L && drSum == crSum) { "سند تراز نیست." }
        insertJournalEntry(entry)
        insertJournalLines(lines)
        insertAuditLog(audit)
    }

    @Transaction
    suspend fun postReceiptWithEntry(
        receipt: ReceiptEntity,
        entry: JournalEntryEntity,
        lines: List<JournalLineEntity>,
        audit: AuditLogEntity
    ) {
        val drSum = lines.sumOf { it.debitRial }
        val crSum = lines.sumOf { it.creditRial }
        require(drSum > 0L && drSum == crSum) { "سند تراز نیست." }
        insertJournalEntry(entry)
        insertJournalLines(lines)
        insertReceipt(receipt)
        insertAuditLog(audit)
    }

    @Transaction
    suspend fun reverseJournalEntry(
        originalEntryId: String,
        reversalEntry: JournalEntryEntity,
        reversalLines: List<JournalLineEntity>,
        audit: AuditLogEntity
    ) {
        val orig = getJournalEntryById(originalEntryId)
            ?: throw IllegalStateException("سند اصلی یافت نشد.")
        require(orig.status == "POSTED") { "این سند قبلاً برگشت خورده است." }
        val drSum = reversalLines.sumOf { it.debitRial }
        val crSum = reversalLines.sumOf { it.creditRial }
        require(drSum > 0L && drSum == crSum) { "سند برگشتی تراز نیست." }
        insertJournalEntry(reversalEntry)
        insertJournalLines(reversalLines)
        markEntryReversed(originalEntryId, reversalEntry.id)
        insertAuditLog(audit)
    }

    // Safe full wipe (child tables first due to RESTRICT foreign keys)
    @Query("DELETE FROM journal_lines")
    suspend fun deleteAllJournalLines()

    @Query("DELETE FROM journal_entries")
    suspend fun deleteAllJournalEntries()

    @Query("DELETE FROM receipts")
    suspend fun deleteAllReceipts()

    @Query("DELETE FROM crews")
    suspend fun deleteAllCrews()

    @Query("DELETE FROM daily_workers")
    suspend fun deleteAllDailyWorkers()

    @Query("DELETE FROM project_stages")
    suspend fun deleteAllProjectStages()

    @Query("DELETE FROM projects")
    suspend fun deleteAllProjects()

    @Query("DELETE FROM bank_accounts")
    suspend fun deleteAllBankAccounts()

    @Query("DELETE FROM partners")
    suspend fun deleteAllPartners()

    @Query("DELETE FROM audit_logs")
    suspend fun deleteAllAuditLogs()

    @Transaction
    suspend fun clearAllData() {
        deleteAllJournalLines()
        deleteAllJournalEntries()
        deleteAllReceipts()
        deleteAllCrews()
        deleteAllDailyWorkers()
        deleteAllProjectStages()
        deleteAllProjects()
        deleteAllBankAccounts()
        deleteAllPartners()
        deleteAllAuditLogs()
    }
}

@Database(
    entities = [
        ProjectEntity::class,
        ProjectStageEntity::class,
        PartnerEntity::class,
        BankAccountEntity::class,
        CrewEntity::class,
        DailyWorkerEntity::class,
        JournalEntryEntity::class,
        JournalLineEntity::class,
        ReceiptEntity::class,
        AuditLogEntity::class,
    ],
    version = 1,
    exportSchema = false
)
abstract class CivilLedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        @Volatile
        private var INSTANCE: CivilLedgerDatabase? = null

        fun getInstance(context: Context): CivilLedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CivilLedgerDatabase::class.java,
                    "civilledger_ai.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
