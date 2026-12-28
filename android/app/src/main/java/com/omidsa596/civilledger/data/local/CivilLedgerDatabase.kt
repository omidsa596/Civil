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
    @Query("SELECT * FROM projects ORDER BY code ASC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("SELECT * FROM bank_accounts ORDER BY bankName ASC")
    fun observeBankAccounts(): Flow<List<BankAccountEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBankAccount(bank: BankAccountEntity)

    @Query("SELECT * FROM journal_entries ORDER BY dateJalali DESC, entryNumber DESC")
    fun observeJournalEntries(): Flow<List<JournalEntryEntity>>

    @Query("SELECT * FROM journal_lines WHERE journalEntryId = :entryId")
    suspend fun getLinesForEntry(entryId: String): List<JournalLineEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJournalEntry(entry: JournalEntryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJournalLines(lines: List<JournalLineEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("SELECT * FROM audit_logs ORDER BY timestampIso DESC")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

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
