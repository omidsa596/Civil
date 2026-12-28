package com.omidsa596.civilledger.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val code: String,
    val name: String,
    val employerName: String,
    val location: String,
    val startDateJalali: String,
    val expectedEndDateJalali: String,
    val status: String,
    val contractAmountRial: Long,
    val retentionPercentBasisPoints: Int = 1000, // 10%
    val scopeDescription: String
)

@Entity(
    tableName = "project_stages",
    foreignKeys = [ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("projectId")]
)
data class ProjectStageEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val orderIndex: Int,
    val budgetRial: Long,
    val status: String
)

@Entity(tableName = "partners")
data class PartnerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String,
    val phone: String,
    val ownershipShareBasisPoints: Int // user-configurable
)

@Entity(tableName = "bank_accounts")
data class BankAccountEntity(
    @PrimaryKey val id: String,
    val bankName: String,
    val ownerName: String,
    val partnerId: String?,
    val accountNumber: String,
    val cardNumber: String?,
    val openingBalanceRial: Long,
    val active: Boolean
)

@Entity(
    tableName = "crews",
    indices = [Index("projectId")]
)
data class CrewEntity(
    @PrimaryKey val id: String,
    val name: String,
    val leaderName: String,
    val phone: String,
    val projectId: String,
    val operationType: String,
    val contractAmountRial: Long,
    val ratePerMeterRial: Long,
    val active: Boolean
)

@Entity(tableName = "daily_workers")
data class DailyWorkerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val defaultDailyRateRial: Long,
    val active: Boolean
)

@Entity(
    tableName = "journal_entries",
    indices = [Index(value = ["entryNumber"], unique = true), Index("dateJalali"), Index("projectId")]
)
data class JournalEntryEntity(
    @PrimaryKey val id: String,
    val entryNumber: String,
    val dateJalali: String,
    val kind: String,
    val description: String,
    val projectId: String?,
    val stageId: String?,
    val receiptId: String?,
    val totalDebitRial: Long,
    val totalCreditRial: Long,
    val status: String, // POSTED | REVERSED
    val reversalOfId: String?,
    val reversedById: String?,
    val createdAtIso: String
)

@Entity(
    tableName = "journal_lines",
    foreignKeys = [ForeignKey(entity = JournalEntryEntity::class, parentColumns = ["id"], childColumns = ["journalEntryId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("journalEntryId"), Index("accountCode"), Index("projectId"), Index("crewId"), Index("partnerId")]
)
data class JournalLineEntity(
    @PrimaryKey val id: String,
    val journalEntryId: String,
    val accountCode: String,
    val debitRial: Long,
    val creditRial: Long,
    val projectId: String?,
    val stageId: String?,
    val partnerId: String?,
    val crewId: String?,
    val workerId: String?,
    val bankAccountId: String?,
    val description: String
)

@Entity(
    tableName = "receipts",
    indices = [Index("trackingNumber"), Index("referenceNumber"), Index("transactionNumber"), Index("dateJalali")]
)
data class ReceiptEntity(
    @PrimaryKey val id: String,
    val imageLocalPath: String?,
    val imageHash: String?,
    val sourceBankName: String?,
    val destBankName: String?,
    val trackingNumber: String?,
    val referenceNumber: String?,
    val transactionNumber: String?,
    val depositNumber: String?,
    val amountRial: Long,
    val dateJalali: String?,
    val timeText: String?,
    val userNote: String?,
    val voiceTranscript: String?,
    val journalEntryId: String
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val timestampIso: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val summary: String
)
