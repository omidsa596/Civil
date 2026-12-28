export type CurrencyUnit = 'IRR' | 'IRT';

export type ProjectStatus = 'ACTIVE' | 'PAUSED' | 'COMPLETED' | 'ARCHIVED';

export type AccountType = 'ASSET' | 'LIABILITY' | 'EQUITY' | 'REVENUE' | 'EXPENSE';

export type NormalBalance = 'DEBIT' | 'CREDIT';

export type TransactionKind =
  | 'EMPLOYER_RECEIPT'
  | 'CREW_PAYMENT'
  | 'CREW_ADVANCE'
  | 'DAILY_WORKER_PAYMENT'
  | 'PROJECT_EXPENSE'
  | 'TOOL_PURCHASE'
  | 'PARTNER_CONTRIBUTION'
  | 'PARTNER_EXPENSE_PAYMENT'
  | 'PARTNER_DRAWING'
  | 'PARTNER_EXECUTIVE_WAGE'
  | 'BANK_TRANSFER'
  | 'DEBT_PAYMENT'
  | 'RECEIVABLE_COLLECTION'
  | 'RETENTION_COLLECTION'
  | 'PENALTY_CONTRACTOR'
  | 'PENALTY_EMPLOYER'
  | 'REVERSAL_ENTRY'
  | 'ADJUSTMENT';

export interface ProjectStage {
  id: string;
  projectId: string;
  name: string;
  orderIndex: number;
  budgetRial: number;
  status: 'PENDING' | 'IN_PROGRESS' | 'CONCRETED' | 'DELIVERED';
  expectedReleaseJalali?: string;
}

export interface Project {
  id: string;
  code: string;
  name: string;
  employerName: string;
  location: string;
  startDateJalali: string;
  expectedEndDateJalali: string;
  status: ProjectStatus;
  contractAmountRial: number;
  retentionPercent: number; // default 10, user-configurable
  scopeDescription: string;
  stages: ProjectStage[];
  createdAt: string;
  isDemo?: boolean;
}

export interface Partner {
  id: string;
  name: string;
  role: 'ENGINEER' | 'PARTNER';
  phone: string;
  ownershipSharePercent: number; // user-configurable, never hardcoded
  notes: string;
  createdAt: string;
}

export interface BankAccount {
  id: string;
  bankName: string;
  ownerName: string;
  partnerId?: string;
  accountNumber: string; // masked in general display
  cardNumber?: string; // masked in general display
  iban?: string;
  openingBalanceRial: number;
  active: boolean;
  createdAt: string;
}

export interface Crew {
  id: string;
  name: string;
  leaderName: string;
  phone: string;
  projectId: string;
  operationType: string;
  contractAmountRial: number;
  ratePerMeterRial: number;
  settlementMethodNote: string;
  active: boolean;
  createdAt: string;
}

export interface CrewWorkRecord {
  id: string;
  crewId: string;
  projectId: string;
  stageId?: string;
  dateJalali: string;
  description: string;
  quantityMeter: number; // integer or scaled *100? keep display string/number for qty, amount is integer Rial
  rateRial: number;
  grossAmountRial: number;
  deductionRial: number;
  netAmountRial: number;
  journalEntryId: string;
  createdAt: string;
}

export interface CrewAdvance {
  id: string;
  crewId: string;
  projectId: string;
  stageId?: string;
  bankAccountId?: string;
  partnerId?: string;
  dateJalali: string;
  amountRial: number;
  settledAmountRial: number;
  description: string;
  journalEntryId: string;
  receiptId?: string;
  createdAt: string;
}

export interface DailyWorker {
  id: string;
  name: string;
  phone: string;
  defaultDailyRateRial: number;
  active: boolean;
}

export interface DailyWageRecord {
  id: string;
  workerId: string;
  projectId: string;
  stageId?: string;
  dateJalali: string;
  unitType: 'DAY' | 'HOUR';
  units: number;
  rateRial: number;
  totalAmountRial: number;
  paidAmountRial: number;
  description: string;
  journalEntryId: string;
  paymentJournalEntryIds: string[];
  createdAt: string;
}

export interface Contract {
  id: string;
  contractNumber: string;
  dateJalali: string;
  employerName: string;
  projectId: string;
  stageId?: string;
  subject: string;
  amountRial: number;
  durationText: string;
  startDateJalali: string;
  endDateJalali: string;
  paymentTerms: string;
  retentionPercent: number;
  penaltyTerms: string;
  description: string;
  attachmentDataUrl?: string;
  attachmentName?: string;
  createdAt: string;
}

export interface ProgressStatement {
  id: string;
  statementNumber: string;
  projectId: string;
  stageId?: string;
  contractId?: string;
  dateJalali: string;
  dueDateJalali: string;
  grossAmountRial: number;
  deductionsRial: number;
  retentionPercent: number;
  retentionAmountRial: number;
  penaltyAmountRial: number;
  netPayableRial: number;
  receivedAmountRial: number;
  description: string;
  journalEntryId: string;
  createdAt: string;
}

export interface RetentionRecord {
  id: string;
  projectId: string;
  stageId?: string;
  statementId: string;
  amountRial: number;
  collectedAmountRial: number;
  expectedReleaseJalali: string;
  status: 'HELD' | 'PARTIAL' | 'COLLECTED';
  createdAt: string;
}

export interface PenaltyRecord {
  id: string;
  projectId: string;
  stageId?: string;
  contractId?: string;
  party: 'EMPLOYER' | 'CONTRACTOR';
  dateJalali: string;
  amountRial: number;
  basisDescription: string;
  journalEntryId: string;
  createdAt: string;
}

export interface ExpenseCategory {
  id: string;
  code: string;
  name: string;
  accountCode: string;
  isUnforeseen?: boolean;
  isCapital?: boolean;
  systemDefault?: boolean;
}

export interface AssetCapitalRecord {
  id: string;
  title: string;
  dateJalali: string;
  projectId?: string;
  amountRial: number;
  paidFromBankId?: string;
  paidByPartnerId?: string;
  vendor: string;
  description: string;
  receiptId?: string;
  journalEntryId: string;
  createdAt: string;
}

export interface ReceiptItem {
  id: string;
  title: string;
  amountRial: number;
  projectId?: string;
  stageId?: string;
  categoryId?: string;
  transactionKind: TransactionKind;
  note?: string;
}

export interface ReceiptRecord {
  id: string;
  imageDataUrl?: string;
  imageHash?: string;
  sourceBankName?: string;
  destBankName?: string;
  sourceCardMasked?: string;
  destCardMasked?: string;
  sourceHolderName?: string;
  destHolderName?: string;
  accountNumber?: string;
  iban?: string;
  transactionNumber?: string;
  trackingNumber?: string;
  referenceNumber?: string;
  depositNumber?: string;
  amountRial: number;
  originalCurrencyText?: string;
  dateJalali?: string;
  timeText?: string;
  sourceDescription?: string;
  destDescription?: string;
  bankStatus?: string;
  bankNote?: string;
  userNote?: string;
  voiceTranscript?: string;
  items: ReceiptItem[];
  journalEntryId: string;
  createdAt: string;
}

export interface ChartAccount {
  code: string;
  name: string;
  type: AccountType;
  normalBalance: NormalBalance;
  parentCode?: string;
  isGroup?: boolean;
  description?: string;
}

export interface JournalLine {
  id: string;
  accountCode: string;
  debitRial: number;
  creditRial: number;
  projectId?: string;
  stageId?: string;
  partnerId?: string;
  crewId?: string;
  workerId?: string;
  bankAccountId?: string;
  categoryId?: string;
  description?: string;
}

export interface JournalEntry {
  id: string;
  entryNumber: string; // unique sequential e.g., CL-1405-0001
  dateJalali: string;
  kind: TransactionKind;
  description: string;
  projectId?: string;
  stageId?: string;
  receiptId?: string;
  lines: JournalLine[];
  totalDebitRial: number;
  totalCreditRial: number;
  status: 'POSTED' | 'REVERSED';
  reversalOfId?: string;
  reversedById?: string;
  createdBy: string;
  createdAt: string;
  confirmedByUser: true;
}

export interface AuditLog {
  id: string;
  timestamp: string;
  action: string;
  entityType: string;
  entityId: string;
  summary: string;
  details?: string;
}

export interface BackupHistoryItem {
  id: string;
  createdAt: string;
  dateJalali: string;
  entryCount: number;
  projectCount: number;
  fileName: string;
}

export interface AppSettings {
  displayUnit: CurrencyUnit;
  pinEnabled: boolean;
  pinHash?: string;
  theme: 'light' | 'dark';
  defaultRetentionPercent: number;
  fiscalYearLabel: string;
  maskBankNumbers: boolean;
  organizationName: string;
}

export interface AiReceiptDraft {
  sourceBankName: string;
  destBankName: string;
  sourceCardNumber: string;
  destCardNumber: string;
  sourceHolderName: string;
  destHolderName: string;
  accountNumber: string;
  iban: string;
  transactionNumber: string;
  trackingNumber: string;
  referenceNumber: string;
  depositNumber: string;
  amountRial: number | null;
  currencyDetected: string;
  dateJalali: string;
  timeText: string;
  sourceDescription: string;
  destDescription: string;
  bankStatus: string;
  bankNote: string;
  suggestedKind: TransactionKind;
  suggestedProjectName: string;
  suggestedStageName: string;
  suggestedCategoryName: string;
  suggestedPartnerOrCrewName: string;
  warnings: string[];
  items: Array<{
    title: string;
    amountRial: number | null;
    suggestedCategoryName: string;
    note: string;
  }>;
  overallNote: string;
}

export interface AppState {
  version: number;
  settings: AppSettings;
  accounts: ChartAccount[];
  projects: Project[];
  partners: Partner[];
  bankAccounts: BankAccount[];
  crews: Crew[];
  crewWorkRecords: CrewWorkRecord[];
  crewAdvances: CrewAdvance[];
  dailyWorkers: DailyWorker[];
  dailyWages: DailyWageRecord[];
  contracts: Contract[];
  statements: ProgressStatement[];
  retentions: RetentionRecord[];
  penalties: PenaltyRecord[];
  categories: ExpenseCategory[];
  capitalAssets: AssetCapitalRecord[];
  receipts: ReceiptRecord[];
  journalEntries: JournalEntry[];
  auditLogs: AuditLog[];
  backupHistory: BackupHistoryItem[];
  nextEntrySeq: number;
  hasDemoData?: boolean;
}
