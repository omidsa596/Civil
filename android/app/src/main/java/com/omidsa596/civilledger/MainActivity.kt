package com.omidsa596.civilledger

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.omidsa596.civilledger.data.AiReceiptClient
import com.omidsa596.civilledger.data.DemoDataSeeder
import com.omidsa596.civilledger.data.ReceiptStorage
import com.omidsa596.civilledger.data.local.AuditLogEntity
import com.omidsa596.civilledger.data.local.BankAccountEntity
import com.omidsa596.civilledger.data.local.CivilLedgerDatabase
import com.omidsa596.civilledger.data.local.CrewEntity
import com.omidsa596.civilledger.data.local.JournalEntryEntity
import com.omidsa596.civilledger.data.local.JournalLineEntity
import com.omidsa596.civilledger.data.local.PartnerEntity
import com.omidsa596.civilledger.data.local.ProjectEntity
import com.omidsa596.civilledger.data.local.ReceiptEntity
import com.omidsa596.civilledger.domain.AccountCategory
import com.omidsa596.civilledger.domain.AccountCodes
import com.omidsa596.civilledger.domain.AccountingEngine
import com.omidsa596.civilledger.domain.ChartOfAccounts
import com.omidsa596.civilledger.domain.DraftJournalLine
import com.omidsa596.civilledger.domain.JalaliCalendar
import com.omidsa596.civilledger.domain.MoneyUtils
import com.omidsa596.civilledger.ui.components.EmptyStateCard
import com.omidsa596.civilledger.ui.components.HeroBalanceCard
import com.omidsa596.civilledger.ui.components.QuickActionMenuDialog
import com.omidsa596.civilledger.ui.components.QuickActionType
import com.omidsa596.civilledger.ui.components.SectionHeader
import com.omidsa596.civilledger.ui.components.StatTile
import com.omidsa596.civilledger.ui.components.StatusBadge
import com.omidsa596.civilledger.ui.dialogs.AddBankAccountDialog
import com.omidsa596.civilledger.ui.dialogs.AddCrewDialog
import com.omidsa596.civilledger.ui.dialogs.AddPartnerDialog
import com.omidsa596.civilledger.ui.dialogs.AddProjectDialog
import com.omidsa596.civilledger.ui.dialogs.AuditLogDialog
import com.omidsa596.civilledger.ui.dialogs.EntryDetailDialog
import com.omidsa596.civilledger.ui.dialogs.QuickTransactionDialog
import com.omidsa596.civilledger.ui.dialogs.TxMode
import com.omidsa596.civilledger.ui.screens.ReceiptScannerScreen
import com.omidsa596.civilledger.ui.screens.ReportsScreen
import com.omidsa596.civilledger.ui.theme.BrandAmber
import com.omidsa596.civilledger.ui.theme.BrandCrimson
import com.omidsa596.civilledger.ui.theme.BrandEmerald
import com.omidsa596.civilledger.ui.theme.BrandNavy
import com.omidsa596.civilledger.ui.theme.CivilLedgerTheme
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val prefs = remember { getSharedPreferences("civilledger_prefs", Context.MODE_PRIVATE) }
            var darkMode by remember { mutableStateOf(prefs.getBoolean("dark_mode", false)) }
            var showToman by remember { mutableStateOf(prefs.getBoolean("show_toman", true)) }
            val rawSavedUrl = prefs.getString("ai_server_url", "") ?: ""
            val initialServerUrl = if (AiReceiptClient.hasDirectKey() || !(rawSavedUrl.startsWith("https://") || rawSavedUrl.startsWith("http://"))) {
                prefs.edit().remove("ai_server_url").apply()
                ""
            } else {
                rawSavedUrl
            }
            var serverUrl by remember { mutableStateOf(initialServerUrl) }
            var pinHash by remember { mutableStateOf(prefs.getString("pin_hash", "") ?: "") }
            var unlocked by remember { mutableStateOf(pinHash.isEmpty()) }

            CivilLedgerTheme(darkTheme = darkMode) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    if (pinHash.isNotEmpty() && !unlocked) {
                        PinLockScreen(
                            expectedHash = pinHash,
                            onUnlocked = { unlocked = true }
                        )
                    } else {
                        CivilLedgerApp(
                            darkMode = darkMode,
                            showToman = showToman,
                            serverUrl = serverUrl,
                            pinEnabled = pinHash.isNotEmpty(),
                            onToggleDarkMode = { next ->
                                darkMode = next
                                prefs.edit().putBoolean("dark_mode", next).apply()
                            },
                            onToggleUnit = {
                                val next = !showToman
                                showToman = next
                                prefs.edit().putBoolean("show_toman", next).apply()
                            },
                            onSaveServerUrl = { url ->
                                serverUrl = url.trim().trimEnd('/')
                                prefs.edit().putString("ai_server_url", serverUrl).apply()
                            },
                            onSetPin = { newPin ->
                                val h = if (newPin.isNullOrBlank()) "" else ReceiptStorage.sha256Hex(newPin.toByteArray(Charsets.UTF_8))
                                pinHash = h
                                prefs.edit().putString("pin_hash", h).apply()
                                unlocked = true
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinLockScreen(
    expectedHash: String,
    onUnlocked: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.brand_icon),
                        contentDescription = "CivilLedger AI",
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Text("CivilLedger AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("برای دسترسی به اطلاعات مالی رمز عبور را وارد کنید.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = MoneyUtils.toEnglishDigits(it); error = "" },
                        label = { Text("رمز ورود") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error.isNotEmpty()) {
                        Text(error, color = BrandCrimson, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        onClick = {
                            val h = ReceiptStorage.sha256Hex(input.toByteArray(Charsets.UTF_8))
                            if (h == expectedHash) {
                                onUnlocked()
                            } else {
                                error = "رمز عبور نادرست است."
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ورود به برنامه", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun nowIso(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    return sdf.format(Date())
}

private fun nextEntryNumber(existing: List<JournalEntryEntity>): String {
    val maxNum = existing.mapNotNull { je ->
        MoneyUtils.toEnglishDigits(je.entryNumber).removePrefix("JE-").toIntOrNull()
    }.maxOrNull() ?: 0
    return String.format(Locale.US, "JE-%04d", maxNum + 1)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CivilLedgerApp(
    darkMode: Boolean,
    showToman: Boolean,
    serverUrl: String,
    pinEnabled: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleUnit: () -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onSetPin: (String?) -> Unit
) {
    val context = LocalContext.current
    val db = remember { CivilLedgerDatabase.getInstance(context) }
    val dao = remember { db.ledgerDao() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val projects by dao.observeProjects().collectAsState(initial = emptyList())
    val partners by dao.observePartners().collectAsState(initial = emptyList())
    val banks by dao.observeBankAccounts().collectAsState(initial = emptyList())
    val crews by dao.observeCrews().collectAsState(initial = emptyList())
    val entries by dao.observeJournalEntries().collectAsState(initial = emptyList())
    val allLines by dao.observeAllJournalLines().collectAsState(initial = emptyList())
    val receipts by dao.observeReceipts().collectAsState(initial = emptyList())
    val auditLogs by dao.observeAuditLogs().collectAsState(initial = emptyList())

    // Derived real-time double-entry totals
    val netDebitByAccount = remember(allLines) {
        allLines.groupBy { it.accountCode }
            .mapValues { (_, list) -> list.sumOf { it.debitRial } - list.sumOf { it.creditRial } }
    }
    val bankNet = netDebitByAccount[AccountCodes.BANK_AND_CASH] ?: 0L
    val retentionNet = netDebitByAccount[AccountCodes.RETENTION_RECEIVABLE] ?: 0L
    val capitalTools = netDebitByAccount[AccountCodes.CAPITAL_TOOLS_EQUIPMENT] ?: 0L
    val receivableNet = netDebitByAccount[AccountCodes.ACCOUNTS_RECEIVABLE] ?: 0L
    val revenueTotal = remember(netDebitByAccount) {
        ChartOfAccounts.all
            .filter { it.category == AccountCategory.REVENUE }
            .sumOf { -(netDebitByAccount[it.code] ?: 0L) }
    }
    val expenseTotal = remember(netDebitByAccount) {
        ChartOfAccounts.all
            .filter { it.category == AccountCategory.EXPENSE }
            .sumOf { netDebitByAccount[it.code] ?: 0L }
    }
    val netProfit = revenueTotal - expenseTotal

    // Navigation state:
    // 0 = Dashboard, 1 = Projects, 2 = Smart Receipt Scanner (center!), 3 = Journal, 4 = More (Manage/Reports/Settings)
    var selectedTab by remember { mutableIntStateOf(0) }
    var moreSubTab by remember { mutableIntStateOf(0) } // 0 = Reports, 1 = Manage, 2 = Settings & About
    var manageSubTab by remember { mutableIntStateOf(0) } // 0 = Crews, 1 = Banks, 2 = Partners
    var menuExpanded by remember { mutableStateOf(false) }

    var showQuickActionMenu by remember { mutableStateOf(false) }
    var showAddProject by remember { mutableStateOf(false) }
    var showAddBank by remember { mutableStateOf(false) }
    var showAddCrew by remember { mutableStateOf(false) }
    var showAddPartner by remember { mutableStateOf(false) }
    var txDialogMode by remember { mutableStateOf<TxMode?>(null) }
    var txInitialProjectId by remember { mutableStateOf<String?>(null) }
    var selectedEntryDetail by remember { mutableStateOf<Pair<JournalEntryEntity, List<JournalLineEntity>>?>(null) }
    var showAuditLogs by remember { mutableStateOf(false) }
    var showConfirmReset by remember { mutableStateOf(false) }

    fun notify(msg: String) {
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun handleQuickAction(action: QuickActionType) {
        when (action) {
            QuickActionType.EXPENSE -> { txInitialProjectId = null; txDialogMode = TxMode.EXPENSE }
            QuickActionType.INCOME -> { txInitialProjectId = null; txDialogMode = TxMode.INCOME }
            QuickActionType.STATEMENT -> { txInitialProjectId = null; txDialogMode = TxMode.STATEMENT }
            QuickActionType.TRANSFER -> { txInitialProjectId = null; txDialogMode = TxMode.TRANSFER }
            QuickActionType.CAPITAL_TOOL -> { txInitialProjectId = null; txDialogMode = TxMode.CAPITAL_TOOL }
            QuickActionType.MANUAL_ENTRY -> { txInitialProjectId = null; txDialogMode = TxMode.MANUAL }
            QuickActionType.NEW_PROJECT -> showAddProject = true
            QuickActionType.NEW_CREW -> showAddCrew = true
            QuickActionType.NEW_BANK -> showAddBank = true
            QuickActionType.NEW_PARTNER -> showAddPartner = true
        }
    }

    fun loadDemoData() {
        scope.launch {
            try {
                val seeded = DemoDataSeeder.seedIfEmpty(dao)
                if (seeded) {
                    notify("داده‌های نمونه با موفقیت بارگذاری شد.")
                } else {
                    notify("پایگاه داده خالی نیست؛ برای بارگذاری نمونه ابتدا داده‌ها را پاک‌سازی کنید.")
                }
            } catch (ex: Exception) {
                notify("خطا در بارگذاری نمونه: ${ex.message ?: "نامشخص"}")
            }
        }
    }

    fun exportFullBackupJson() {
        try {
            val root = JSONObject().apply {
                put("app", "CivilLedger AI")
                put("developer", "Omidsa596")
                put("exportedAt", nowIso())
                put("projects", JSONArray().apply {
                    projects.forEach { p ->
                        put(JSONObject().apply {
                            put("id", p.id); put("code", p.code); put("name", p.name)
                            put("employerName", p.employerName); put("location", p.location)
                            put("contractAmountRial", p.contractAmountRial)
                            put("retentionPercentBasisPoints", p.retentionPercentBasisPoints)
                            put("status", p.status)
                        })
                    }
                })
                put("crews", JSONArray().apply {
                    crews.forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id); put("name", c.name); put("leaderName", c.leaderName)
                            put("projectId", c.projectId); put("contractAmountRial", c.contractAmountRial)
                        })
                    }
                })
                put("banks", JSONArray().apply {
                    banks.forEach { b ->
                        put(JSONObject().apply {
                            put("id", b.id); put("bankName", b.bankName); put("ownerName", b.ownerName)
                            put("accountNumber", b.accountNumber)
                        })
                    }
                })
                put("partners", JSONArray().apply {
                    partners.forEach { p ->
                        put(JSONObject().apply {
                            put("id", p.id); put("name", p.name); put("role", p.role)
                            put("ownershipShareBasisPoints", p.ownershipShareBasisPoints)
                        })
                    }
                })
                put("journalEntries", JSONArray().apply {
                    entries.forEach { je ->
                        put(JSONObject().apply {
                            put("id", je.id); put("entryNumber", je.entryNumber)
                            put("dateJalali", je.dateJalali); put("kind", je.kind)
                            put("description", je.description); put("totalDebitRial", je.totalDebitRial)
                            put("status", je.status)
                        })
                    }
                })
                put("journalLines", JSONArray().apply {
                    allLines.forEach { jl ->
                        put(JSONObject().apply {
                            put("id", jl.id); put("journalEntryId", jl.journalEntryId)
                            put("accountCode", jl.accountCode); put("debitRial", jl.debitRial)
                            put("creditRial", jl.creditRial); put("projectId", jl.projectId)
                            put("crewId", jl.crewId); put("partnerId", jl.partnerId)
                            put("bankAccountId", jl.bankAccountId); put("description", jl.description)
                        })
                    }
                })
                put("receipts", JSONArray().apply {
                    receipts.forEach { r ->
                        put(JSONObject().apply {
                            put("id", r.id); put("dateJalali", r.dateJalali)
                            put("amountRial", r.amountRial); put("trackingNumber", r.trackingNumber)
                            put("referenceNumber", r.referenceNumber); put("transactionNumber", r.transactionNumber)
                            put("userNote", r.userNote); put("voiceTranscript", r.voiceTranscript)
                        })
                    }
                })
            }
            ReceiptStorage.shareTextFile(
                context = context,
                fileName = "CivilLedger_Backup_${JalaliCalendar.todayJalali().replace('/', '-')}.json",
                content = root.toString(2),
                mimeType = "application/json",
                title = "پشتیبان کامل CivilLedger AI"
            )
        } catch (ex: Exception) {
            notify("خطا در تهیه پشتیبان: ${ex.message ?: "نامشخص"}")
        }
    }

    fun postBalanced(
        kind: String,
        dateJalali: String,
        description: String,
        projectId: String?,
        drafts: List<DraftJournalLine>
    ) {
        scope.launch {
            try {
                val totals = AccountingEngine.validateBalanced(drafts)
                val jeId = UUID.randomUUID().toString()
                val number = nextEntryNumber(entries)
                val entry = JournalEntryEntity(
                    id = jeId,
                    entryNumber = number,
                    dateJalali = dateJalali,
                    kind = kind,
                    description = description,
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
                        description = it.description.ifBlank { description }
                    )
                }
                val audit = AuditLogEntity(
                    id = UUID.randomUUID().toString(),
                    timestampIso = nowIso(),
                    action = "POST_ENTRY",
                    entityType = "JOURNAL_ENTRY",
                    entityId = jeId,
                    summary = "$number · $description"
                )
                dao.postBalancedEntry(entry, lines, audit)
                txDialogMode = null
                notify("سند تراز $number با موفقیت ثبت شد.")
            } catch (ex: Exception) {
                notify("خطا در ثبت سند: ${ex.message ?: "نامشخص"}")
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.brand_icon),
                                contentDescription = "CivilLedger AI",
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Column {
                                Text(
                                    text = "CivilLedger AI",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when (selectedTab) {
                                        0 -> "داشبورد مالی"
                                        1 -> "مدیریت پروژه‌ها"
                                        2 -> "رسیدخوان و نوت صوتی"
                                        3 -> "دفتر اسناد دوطرفه"
                                        else -> when (moreSubTab) {
                                            0 -> "گزارش‌ها و خروجی اکسل"
                                            1 -> "اکیپ، بانک و شرکا"
                                            else -> "تنظیمات و درباره"
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { selectedTab = 2 }) {
                            Icon(
                                Icons.Default.CameraAlt,
                                contentDescription = "رسیدخوان هوشمند",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.clickable { onToggleUnit() }
                        ) {
                            Text(
                                text = if (showToman) "تومان" else "ریال",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "منو")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("رسیدخوان و نوت صوتی") },
                                    leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
                                    onClick = { menuExpanded = false; selectedTab = 2 }
                                )
                                DropdownMenuItem(
                                    text = { Text("ثبت سند مالی جدید") },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                    onClick = { menuExpanded = false; showQuickActionMenu = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("گزارش‌ها و خروجی اکسل") },
                                    leadingIcon = { Icon(Icons.Default.TrendingUp, contentDescription = null) },
                                    onClick = { menuExpanded = false; selectedTab = 4; moreSubTab = 0 }
                                )
                                DropdownMenuItem(
                                    text = { Text("بارگذاری داده‌های نمونه") },
                                    leadingIcon = { Icon(Icons.Default.Storage, contentDescription = null) },
                                    onClick = { menuExpanded = false; loadDemoData() }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (darkMode) "حالت روشن" else "حالت شب") },
                                    leadingIcon = {
                                        Icon(
                                            if (darkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = { menuExpanded = false; onToggleDarkMode(!darkMode) }
                                )
                                DropdownMenuItem(
                                    text = { Text("ردپای تغییرات (Audit)") },
                                    leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                                    onClick = { menuExpanded = false; showAuditLogs = true }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("درباره (Omidsa596)") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                    onClick = { menuExpanded = false; selectedTab = 4; moreSubTab = 2 }
                                )
                            }
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        floatingActionButton = {
            if (selectedTab != 2 && selectedTab != 4) {
                FloatingActionButton(
                    onClick = { showQuickActionMenu = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "افزودن")
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
                    label = { Text("داشبورد", maxLines = 1) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Apartment, contentDescription = null) },
                    label = { Text("پروژه‌ها", maxLines = 1) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
                    label = { Text("رسیدخوان", maxLines = 1) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.ReceiptLong, contentDescription = null) },
                    label = { Text("اسناد", maxLines = 1) }
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Default.Menu, contentDescription = null) },
                    label = { Text("بیشتر", maxLines = 1) }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> DashboardTab(
                    bankNet = bankNet,
                    revenueTotal = revenueTotal,
                    expenseTotal = expenseTotal,
                    retentionNet = retentionNet,
                    capitalTools = capitalTools,
                    receivableNet = receivableNet,
                    netProfit = netProfit,
                    projectsCount = projects.size,
                    entries = entries,
                    showToman = showToman,
                    onToggleUnit = onToggleUnit,
                    onOpenQuickMenu = { showQuickActionMenu = true },
                    onOpenScanner = { selectedTab = 2 },
                    onQuickAction = ::handleQuickAction,
                    onLoadDemo = ::loadDemoData,
                    onSeeAllEntries = { selectedTab = 3 },
                    onOpenEntry = { je ->
                        scope.launch {
                            val lines = dao.getLinesForEntry(je.id)
                            selectedEntryDetail = je to lines
                        }
                    }
                )

                1 -> ProjectsTab(
                    projects = projects,
                    allLines = allLines,
                    showToman = showToman,
                    onAddProject = { showAddProject = true },
                    onLoadDemo = ::loadDemoData,
                    onAddStatementForProject = { projId ->
                        txInitialProjectId = projId
                        txDialogMode = TxMode.STATEMENT
                    },
                    onAddExpenseForProject = { projId ->
                        txInitialProjectId = projId
                        txDialogMode = TxMode.EXPENSE
                    }
                )

                2 -> ReceiptScannerScreen(
                    projects = projects,
                    banks = banks,
                    crews = crews,
                    partners = partners,
                    receipts = receipts,
                    showToman = showToman,
                    serverUrl = serverUrl,
                    onNotify = ::notify,
                    onOpenSettings = {
                        selectedTab = 4
                        moreSubTab = 2
                    },
                    onPostReceipt = { recEntity, kind, dateJalali, description, projectId, drafts ->
                        scope.launch {
                            try {
                                val totals = AccountingEngine.validateBalanced(drafts)
                                val jeId = UUID.randomUUID().toString()
                                val number = nextEntryNumber(entries)
                                val entry = JournalEntryEntity(
                                    id = jeId,
                                    entryNumber = number,
                                    dateJalali = dateJalali,
                                    kind = kind,
                                    description = description,
                                    projectId = projectId,
                                    stageId = null,
                                    receiptId = recEntity.id,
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
                                        description = it.description.ifBlank { description }
                                    )
                                }
                                val linkedRec = recEntity.copy(journalEntryId = jeId)
                                val audit = AuditLogEntity(
                                    id = UUID.randomUUID().toString(),
                                    timestampIso = nowIso(),
                                    action = "POST_RECEIPT",
                                    entityType = "RECEIPT",
                                    entityId = linkedRec.id,
                                    summary = "ثبت رسید و سند $number · $description"
                                )
                                dao.postReceiptWithEntry(linkedRec, entry, lines, audit)
                                notify("رسید و سند تراز $number با موفقیت ثبت و بایگانی شد.")
                            } catch (ex: Exception) {
                                notify("خطا در ثبت رسید: ${ex.message ?: "نامشخص"}")
                            }
                        }
                    }
                )

                3 -> JournalTab(
                    entries = entries,
                    showToman = showToman,
                    onAddEntry = { showQuickActionMenu = true },
                    onLoadDemo = ::loadDemoData,
                    onOpenEntry = { je ->
                        scope.launch {
                            val lines = dao.getLinesForEntry(je.id)
                            selectedEntryDetail = je to lines
                        }
                    }
                )

                4 -> Column(modifier = Modifier.fillMaxSize()) {
                    TabRow(selectedTabIndex = moreSubTab) {
                        Tab(selected = moreSubTab == 0, onClick = { moreSubTab = 0 }, text = { Text("گزارش‌ها") })
                        Tab(selected = moreSubTab == 1, onClick = { moreSubTab = 1 }, text = { Text("مدیریت") })
                        Tab(selected = moreSubTab == 2, onClick = { moreSubTab = 2 }, text = { Text("تنظیمات") })
                    }
                    when (moreSubTab) {
                        0 -> ReportsScreen(
                            projects = projects,
                            crews = crews,
                            partners = partners,
                            entries = entries,
                            allLines = allLines,
                            receipts = receipts,
                            showToman = showToman,
                            onNotify = ::notify
                        )

                        1 -> ManageTab(
                            subTab = manageSubTab,
                            onSubTabChange = { manageSubTab = it },
                            crews = crews,
                            projects = projects,
                            banks = banks,
                            partners = partners,
                            allLines = allLines,
                            showToman = showToman,
                            onAddCrew = { showAddCrew = true },
                            onDeleteCrew = { crewId ->
                                scope.launch {
                                    dao.deleteCrew(crewId)
                                    notify("اکیپ حذف شد.")
                                }
                            },
                            onAddBank = { showAddBank = true },
                            onAddPartner = { showAddPartner = true }
                        )

                        else -> SettingsAboutTab(
                            showToman = showToman,
                            darkMode = darkMode,
                            serverUrl = serverUrl,
                            pinEnabled = pinEnabled,
                            projectsCount = projects.size,
                            entriesCount = entries.size,
                            banksCount = banks.size,
                            crewsCount = crews.size,
                            receiptsCount = receipts.size,
                            onToggleUnit = onToggleUnit,
                            onToggleDarkMode = onToggleDarkMode,
                            onSaveServerUrl = { url ->
                                onSaveServerUrl(url)
                                notify(if (url.isBlank()) "سرور AI غیرفعال شد (حالت آفلاین فعال است)." else "آدرس سرور AI ذخیره شد.")
                            },
                            onTestServerUrl = { url ->
                                scope.launch {
                                    val (ok, msg) = AiReceiptClient.checkHealth(url)
                                    notify(if (ok) "✓ $msg" else "✗ $msg")
                                }
                            },
                            onSetPin = { newPin ->
                                onSetPin(newPin)
                                notify(if (newPin.isNullOrBlank()) "قفل رمز برنامه غیرفعال شد." else "قفل رمز برنامه فعال شد.")
                            },
                            onExportBackup = ::exportFullBackupJson,
                            onLoadDemo = ::loadDemoData,
                            onOpenAuditLogs = { showAuditLogs = true },
                            onRequestReset = { showConfirmReset = true }
                        )
                    }
                }
            }
        }
    }

    // Dialogs
    if (showQuickActionMenu) {
        QuickActionMenuDialog(
            onDismiss = { showQuickActionMenu = false },
            onAction = ::handleQuickAction
        )
    }

    if (showAddProject) {
        AddProjectDialog(
            nextIndex = projects.size + 1,
            inputIsToman = showToman,
            onDismiss = { showAddProject = false },
            onSave = { proj ->
                scope.launch {
                    dao.upsertProject(proj)
                    dao.insertAuditLog(
                        AuditLogEntity(
                            id = UUID.randomUUID().toString(),
                            timestampIso = nowIso(),
                            action = "ADD_PROJECT",
                            entityType = "PROJECT",
                            entityId = proj.id,
                            summary = "ایجاد پروژه ${proj.code} · ${proj.name}"
                        )
                    )
                    showAddProject = false
                    notify("پروژه «${proj.name}» ثبت شد.")
                }
            }
        )
    }

    if (showAddBank) {
        AddBankAccountDialog(
            partners = partners,
            inputIsToman = showToman,
            onDismiss = { showAddBank = false },
            onSave = { bank, openingRial ->
                scope.launch {
                    dao.upsertBankAccount(bank)
                    if (openingRial > 0L) {
                        val drafts = listOf(
                            DraftJournalLine(AccountCodes.BANK_AND_CASH, openingRial, 0L, bankAccountId = bank.id, description = "افتتاحیه ${bank.bankName}"),
                            DraftJournalLine(AccountCodes.PARTNER_CAPITAL, 0L, openingRial, partnerId = bank.partnerId, description = "سرمایه افتتاحیه ${bank.bankName}")
                        )
                        val totals = AccountingEngine.validateBalanced(drafts)
                        val jeId = UUID.randomUUID().toString()
                        val number = nextEntryNumber(entries)
                        dao.postBalancedEntry(
                            JournalEntryEntity(
                                id = jeId,
                                entryNumber = number,
                                dateJalali = JalaliCalendar.todayJalali(),
                                kind = "OPENING",
                                description = "موجودی افتتاحیه ${bank.bankName} (${bank.ownerName})",
                                projectId = null,
                                stageId = null,
                                receiptId = null,
                                totalDebitRial = totals.totalDebitRial,
                                totalCreditRial = totals.totalCreditRial,
                                status = "POSTED",
                                reversalOfId = null,
                                reversedById = null,
                                createdAtIso = nowIso()
                            ),
                            drafts.map {
                                JournalLineEntity(
                                    id = UUID.randomUUID().toString(),
                                    journalEntryId = jeId,
                                    accountCode = it.accountCode,
                                    debitRial = it.debitRial,
                                    creditRial = it.creditRial,
                                    projectId = null,
                                    stageId = null,
                                    partnerId = it.partnerId,
                                    crewId = null,
                                    workerId = null,
                                    bankAccountId = it.bankAccountId,
                                    description = it.description
                                )
                            },
                            AuditLogEntity(
                                id = UUID.randomUUID().toString(),
                                timestampIso = nowIso(),
                                action = "ADD_BANK_OPENING",
                                entityType = "BANK_ACCOUNT",
                                entityId = bank.id,
                                summary = "افزودن حساب ${bank.bankName} با موجودی افتتاحیه"
                            )
                        )
                    }
                    showAddBank = false
                    notify("حساب «${bank.bankName}» ثبت شد.")
                }
            }
        )
    }

    if (showAddCrew) {
        AddCrewDialog(
            projects = projects,
            inputIsToman = showToman,
            onDismiss = { showAddCrew = false },
            onSave = { crew ->
                scope.launch {
                    dao.upsertCrew(crew)
                    dao.insertAuditLog(
                        AuditLogEntity(
                            id = UUID.randomUUID().toString(),
                            timestampIso = nowIso(),
                            action = "ADD_CREW",
                            entityType = "CREW",
                            entityId = crew.id,
                            summary = "افزودن اکیپ ${crew.name}"
                        )
                    )
                    showAddCrew = false
                    notify("اکیپ «${crew.name}» ثبت شد.")
                }
            }
        )
    }

    if (showAddPartner) {
        AddPartnerDialog(
            onDismiss = { showAddPartner = false },
            onSave = { partner ->
                scope.launch {
                    dao.upsertPartner(partner)
                    showAddPartner = false
                    notify("شریک «${partner.name}» ثبت شد.")
                }
            }
        )
    }

    txDialogMode?.let { mode ->
        QuickTransactionDialog(
            initialMode = mode,
            projects = projects,
            banks = banks,
            crews = crews,
            inputIsToman = showToman,
            initialProjectId = txInitialProjectId,
            onDismiss = { txDialogMode = null },
            onPost = ::postBalanced
        )
    }

    selectedEntryDetail?.let { (entry, lines) ->
        EntryDetailDialog(
            entry = entry,
            lines = lines,
            showToman = showToman,
            onDismiss = { selectedEntryDetail = null },
            onReverse = {
                scope.launch {
                    try {
                        val draftOrig = lines.map {
                            DraftJournalLine(
                                accountCode = it.accountCode,
                                debitRial = it.debitRial,
                                creditRial = it.creditRial,
                                projectId = it.projectId,
                                stageId = it.stageId,
                                partnerId = it.partnerId,
                                crewId = it.crewId,
                                bankAccountId = it.bankAccountId,
                                description = it.description
                            )
                        }
                        val revDrafts = AccountingEngine.buildReversalLines(draftOrig)
                        val totals = AccountingEngine.validateBalanced(revDrafts)
                        val revId = UUID.randomUUID().toString()
                        val revNum = nextEntryNumber(entries)
                        val revEntry = JournalEntryEntity(
                            id = revId,
                            entryNumber = revNum,
                            dateJalali = JalaliCalendar.todayJalali(),
                            kind = "REVERSAL",
                            description = "برگشت سند ${entry.entryNumber}: ${entry.description}",
                            projectId = entry.projectId,
                            stageId = entry.stageId,
                            receiptId = null,
                            totalDebitRial = totals.totalDebitRial,
                            totalCreditRial = totals.totalCreditRial,
                            status = "POSTED",
                            reversalOfId = entry.id,
                            reversedById = null,
                            createdAtIso = nowIso()
                        )
                        val revLines = revDrafts.map {
                            JournalLineEntity(
                                id = UUID.randomUUID().toString(),
                                journalEntryId = revId,
                                accountCode = it.accountCode,
                                debitRial = it.debitRial,
                                creditRial = it.creditRial,
                                projectId = it.projectId,
                                stageId = it.stageId,
                                partnerId = it.partnerId,
                                crewId = it.crewId,
                                workerId = null,
                                bankAccountId = it.bankAccountId,
                                description = it.description
                            )
                        }
                        dao.reverseJournalEntry(
                            originalEntryId = entry.id,
                            reversalEntry = revEntry,
                            reversalLines = revLines,
                            audit = AuditLogEntity(
                                id = UUID.randomUUID().toString(),
                                timestampIso = nowIso(),
                                action = "REVERSE_ENTRY",
                                entityType = "JOURNAL_ENTRY",
                                entityId = entry.id,
                                summary = "برگشت ${entry.entryNumber} با سند $revNum"
                            )
                        )
                        selectedEntryDetail = null
                        notify("سند ${entry.entryNumber} با سند $revNum برگشت خورد.")
                    } catch (ex: Exception) {
                        notify("خطا در برگشت سند: ${ex.message ?: "نامشخص"}")
                    }
                }
            }
        )
    }

    if (showAuditLogs) {
        AuditLogDialog(
            logs = auditLogs,
            onDismiss = { showAuditLogs = false }
        )
    }

    if (showConfirmReset) {
        AlertDialog(
            onDismissRequest = { showConfirmReset = false },
            title = { Text("پاک‌سازی کامل اطلاعات", fontWeight = FontWeight.Bold) },
            text = { Text("آیا مطمئن هستید؟ تمامی پروژه‌ها، اسناد، رسیدها، بانک‌ها و اکیپ‌های ذخیره‌شده روی این گوشی حذف می‌شوند و این عمل قابل بازگشت نیست.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            dao.clearAllData()
                            showConfirmReset = false
                            notify("تمامی اطلاعات محلی پاک‌سازی شد.")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) {
                    Text("بله، حذف همه")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmReset = false }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun DashboardTab(
    bankNet: Long,
    revenueTotal: Long,
    expenseTotal: Long,
    retentionNet: Long,
    capitalTools: Long,
    receivableNet: Long,
    netProfit: Long,
    projectsCount: Int,
    entries: List<JournalEntryEntity>,
    showToman: Boolean,
    onToggleUnit: () -> Unit,
    onOpenQuickMenu: () -> Unit,
    onOpenScanner: () -> Unit,
    onQuickAction: (QuickActionType) -> Unit,
    onLoadDemo: () -> Unit,
    onSeeAllEntries: () -> Unit,
    onOpenEntry: (JournalEntryEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "امروز ${MoneyUtils.toPersianDigits(JalaliCalendar.todayJalali())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusBadge(
                    text = "${MoneyUtils.toPersianDigits(projectsCount.toString())} پروژه · ${MoneyUtils.toPersianDigits(entries.size.toString())} سند",
                    isNeutral = true
                )
            }
        }

        item {
            HeroBalanceCard(
                bankBalanceRial = bankNet,
                revenueRial = revenueTotal,
                expenseRial = expenseTotal,
                showToman = showToman,
                onToggleUnit = onToggleUnit,
                onQuickAdd = onOpenQuickMenu
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    QuickPillButton("اسکن رسید / صدا", Icons.Default.CameraAlt, highlighted = true) { onOpenScanner() }
                }
                item {
                    QuickPillButton("نوت صوتی", Icons.Default.Mic) { onOpenScanner() }
                }
                item {
                    QuickPillButton("ثبت هزینه", Icons.Default.Paid) { onQuickAction(QuickActionType.EXPENSE) }
                }
                item {
                    QuickPillButton("صورت‌وضعیت", Icons.Default.ReceiptLong) { onQuickAction(QuickActionType.STATEMENT) }
                }
                item {
                    QuickPillButton("پروژه جدید", Icons.Default.Apartment) { onQuickAction(QuickActionType.NEW_PROJECT) }
                }
                item {
                    QuickPillButton("بانک جدید", Icons.Default.AccountBalance) { onQuickAction(QuickActionType.NEW_BANK) }
                }
                item {
                    QuickPillButton("اکیپ جدید", Icons.Default.Groups) { onQuickAction(QuickActionType.NEW_CREW) }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Savings,
                    iconTint = BrandAmber,
                    label = "سپرده حسن انجام کار",
                    value = MoneyUtils.formatRial(retentionNet, showToman)
                )
                StatTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.TrendingUp,
                    iconTint = if (netProfit >= 0L) BrandEmerald else BrandCrimson,
                    label = "سود / زیان خالص",
                    value = MoneyUtils.formatRial(netProfit, showToman)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Build,
                    iconTint = BrandNavy,
                    label = "سرمایه ابزار و ادوات",
                    value = MoneyUtils.formatRial(capitalTools, showToman)
                )
                StatTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.AccountBalanceWallet,
                    iconTint = Color(0xFF0284C7),
                    label = "مطالبات از کارفرما",
                    value = MoneyUtils.formatRial(receivableNet, showToman)
                )
            }
        }

        if (entries.isEmpty() && projectsCount == 0) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Storage,
                    title = "شروع سریع کار با برنامه",
                    description = "از تب «رسیدخوان» می‌توانید عکس رسید بگیرید یا با صدا توضیح دهید، یا با یک کلیک داده‌های نمونه واقعی پیمانکاری را برای آزمایش بارگذاری کنید.",
                    primaryLabel = "بارگذاری داده‌های نمونه (تست)",
                    onPrimaryClick = onLoadDemo,
                    secondaryLabel = "باز کردن رسیدخوان هوشمند",
                    onSecondaryClick = onOpenScanner
                )
            }
        } else {
            item {
                SectionHeader(
                    title = "آخرین اسناد ثبت‌شده",
                    actionLabel = "مشاهده همه",
                    onAction = onSeeAllEntries
                )
            }
            items(entries.take(5), key = { it.id }) { je ->
                JournalEntryRowCard(
                    entry = je,
                    showToman = showToman,
                    onClick = { onOpenEntry(je) }
                )
            }
        }
    }
}

@Composable
private fun QuickPillButton(
    label: String,
    icon: ImageVector,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ProjectsTab(
    projects: List<ProjectEntity>,
    allLines: List<JournalLineEntity>,
    showToman: Boolean,
    onAddProject: () -> Unit,
    onLoadDemo: () -> Unit,
    onAddStatementForProject: (String) -> Unit,
    onAddExpenseForProject: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(projects, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) projects else projects.filter {
            it.name.lowercase().contains(q) || it.code.lowercase().contains(q) || it.employerName.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("جستجو در پروژه‌ها...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = onAddProject, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("جدید")
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Apartment,
                    title = if (projects.isEmpty()) "هنوز پروژه‌ای ثبت نشده است" else "پروژه‌ای با این جستجو یافت نشد",
                    description = "با افزودن پروژه می‌توانید صورت‌وضعیت‌ها، ۱۰٪ سپرده حسن انجام کار، اکیپ‌ها و سود هر پروژه را دقیق پیگیری کنید.",
                    primaryLabel = "افزودن پروژه جدید",
                    onPrimaryClick = onAddProject,
                    secondaryLabel = if (projects.isEmpty()) "بارگذاری داده‌های نمونه" else null,
                    onSecondaryClick = if (projects.isEmpty()) onLoadDemo else null
                )
            }
        } else {
            items(filtered, key = { it.id }) { p ->
                val projLines = allLines.filter { it.projectId == p.id }
                val rev = projLines.filter { it.accountCode == AccountCodes.CONTRACT_REVENUE }.sumOf { it.creditRial - it.debitRial }
                val ret = projLines.filter { it.accountCode == AccountCodes.RETENTION_RECEIVABLE }.sumOf { it.debitRial - it.creditRial }
                val exp = projLines.filter { ChartOfAccounts.find(it.accountCode)?.category == AccountCategory.EXPENSE }
                    .sumOf { it.debitRial - it.creditRial }
                val profit = rev - exp

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${p.code} · کارفرما: ${p.employerName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(text = if (p.status == "ACTIVE") "فعال" else "تکمیل", isPositive = p.status == "ACTIVE")
                        }

                        if (p.location.isNotBlank() && p.location != "نامشخص") {
                            Text(
                                "موقعیت: ${p.location}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("مبلغ قرارداد", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(MoneyUtils.formatRial(p.contractAmountRial, showToman), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("درآمد / هزینه", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${MoneyUtils.formatPlainNumber(rev, showToman)} / ${MoneyUtils.formatPlainNumber(exp, showToman)}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("سپرده حسن انجام کار", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(MoneyUtils.formatRial(ret, showToman), style = MaterialTheme.typography.labelMedium, color = BrandAmber, fontWeight = FontWeight.SemiBold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("سود خالص پروژه", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                MoneyUtils.formatRial(profit, showToman),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (profit >= 0L) BrandEmerald else BrandCrimson,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onAddStatementForProject(p.id) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("صورت‌وضعیت", style = MaterialTheme.typography.labelMedium)
                            }
                            Button(
                                onClick = { onAddExpenseForProject(p.id) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("ثبت هزینه", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JournalTab(
    entries: List<JournalEntryEntity>,
    showToman: Boolean,
    onAddEntry: () -> Unit,
    onLoadDemo: () -> Unit,
    onOpenEntry: (JournalEntryEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }

    val filtered = remember(entries, query, filter) {
        val q = query.trim().lowercase()
        entries.filter { je ->
            val matchFilter = when (filter) {
                "POSTED" -> je.status == "POSTED"
                "REVERSED" -> je.status == "REVERSED" || je.kind == "REVERSAL"
                "EXPENSE" -> je.kind == "EXPENSE" || je.kind == "CREW_PAYMENT"
                "INCOME" -> je.kind == "INCOME" || je.kind == "STATEMENT"
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                je.description.lowercase().contains(q) ||
                je.entryNumber.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("جستجوی شماره یا شرح سند...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = onAddEntry, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("ثبت")
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chips = listOf(
                    "ALL" to "همه",
                    "POSTED" to "ثبت قطعی",
                    "INCOME" to "درآمد/صورت‌وضعیت",
                    "EXPENSE" to "هزینه",
                    "REVERSED" to "برگشتی"
                )
                items(chips) { (key, label) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.ReceiptLong,
                    title = if (entries.isEmpty()) "هنوز سند حسابداری ثبت نشده است" else "سندی با این فیلتر یافت نشد",
                    description = "تمام اسناد به صورت دوطرفه و تراز (بدهکار = بستانکار) با عدد صحیح ریال در پایگاه داده محلی گوشی ذخیره می‌شوند.",
                    primaryLabel = "ثبت اولین سند مالی",
                    onPrimaryClick = onAddEntry,
                    secondaryLabel = if (entries.isEmpty()) "بارگذاری داده‌های نمونه" else null,
                    onSecondaryClick = if (entries.isEmpty()) onLoadDemo else null
                )
            }
        } else {
            items(filtered, key = { it.id }) { je ->
                JournalEntryRowCard(
                    entry = je,
                    showToman = showToman,
                    onClick = { onOpenEntry(je) }
                )
            }
        }
    }
}

@Composable
private fun JournalEntryRowCard(
    entry: JournalEntryEntity,
    showToman: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    entry.description,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${entry.entryNumber} · ${MoneyUtils.toPersianDigits(entry.dateJalali)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusBadge(
                        text = ChartOfAccounts.kindTitleFa(entry.kind),
                        isNeutral = true
                    )
                    if (entry.status != "POSTED") {
                        StatusBadge(text = "برگشت‌خورده", isPositive = false)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                MoneyUtils.formatRial(entry.totalDebitRial, showToman),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (entry.status == "POSTED") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ManageTab(
    subTab: Int,
    onSubTabChange: (Int) -> Unit,
    crews: List<CrewEntity>,
    projects: List<ProjectEntity>,
    banks: List<BankAccountEntity>,
    partners: List<PartnerEntity>,
    allLines: List<JournalLineEntity>,
    showToman: Boolean,
    onAddCrew: () -> Unit,
    onDeleteCrew: (String) -> Unit,
    onAddBank: () -> Unit,
    onAddPartner: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { onSubTabChange(0) }, text = { Text("اکیپ‌ها") })
            Tab(selected = subTab == 1, onClick = { onSubTabChange(1) }, text = { Text("بانک‌ها") })
            Tab(selected = subTab == 2, onClick = { onSubTabChange(2) }, text = { Text("شرکا") })
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (subTab) {
                0 -> {
                    item { SectionHeader("اکیپ‌های اجرایی", "+ افزودن", onAddCrew) }
                    if (crews.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.Groups,
                                title = "هنوز اکیپی ثبت نشده است",
                                description = "اکیپ‌های قالب‌بندی، آرماتوربندی یا بتن‌ریزی را ثبت کنید تا پرداخت‌ها و مانده قرارداد آن‌ها خودکار محاسبه شود.",
                                primaryLabel = "افزودن اکیپ جدید",
                                onPrimaryClick = onAddCrew
                            )
                        }
                    } else {
                        items(crews, key = { it.id }) { crew ->
                            val projName = projects.find { it.id == crew.projectId }?.name ?: "پروژه عمومی"
                            val paid = allLines
                                .filter { it.crewId == crew.id && it.accountCode == AccountCodes.EXP_CREW_LABOR }
                                .sumOf { it.debitRial - it.creditRial }
                            val remaining = crew.contractAmountRial - paid
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(crew.name, fontWeight = FontWeight.Bold)
                                            Text("${crew.operationType} · سرپرست: ${crew.leaderName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(projName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                        TextButton(onClick = { onDeleteCrew(crew.id) }) {
                                            Text("حذف", color = BrandCrimson)
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("قرارداد / پرداخت‌شده", style = MaterialTheme.typography.labelSmall)
                                        Text("${MoneyUtils.formatPlainNumber(crew.contractAmountRial, showToman)} / ${MoneyUtils.formatPlainNumber(paid, showToman)}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("مانده قرارداد", style = MaterialTheme.typography.labelSmall)
                                        Text(MoneyUtils.formatRial(remaining, showToman), style = MaterialTheme.typography.labelSmall, color = BrandAmber, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item { SectionHeader("حساب‌های بانکی", "+ افزودن", onAddBank) }
                    if (banks.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.AccountBalance,
                                title = "هنوز حساب بانکی ثبت نشده است",
                                description = "حساب‌های بانکی را تعریف کنید تا موجودی هر بانک و انتقال‌های بین‌بانکی دقیق ردیابی شوند.",
                                primaryLabel = "افزودن حساب بانکی",
                                onPrimaryClick = onAddBank
                            )
                        }
                    } else {
                        items(banks, key = { it.id }) { bank ->
                            val bal = allLines
                                .filter { it.bankAccountId == bank.id && it.accountCode == AccountCodes.BANK_AND_CASH }
                                .sumOf { it.debitRial - it.creditRial }
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(bank.bankName, fontWeight = FontWeight.Bold)
                                        Text("صاحب حساب: ${bank.ownerName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("کارت: ${MoneyUtils.maskCard(bank.cardNumber)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        MoneyUtils.formatRial(bal, showToman),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (bal >= 0L) BrandEmerald else BrandCrimson,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    item { SectionHeader("شرکای پیمانکاری", "+ افزودن", onAddPartner) }
                    if (partners.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.Person,
                                title = "هنوز شریکی ثبت نشده است",
                                description = "درصد سهم شرکا را تعریف کنید تا سرمایه و مطالبات هر شریک شفاف نمایش داده شود.",
                                primaryLabel = "افزودن شریک جدید",
                                onPrimaryClick = onAddPartner
                            )
                        }
                    } else {
                        items(partners, key = { it.id }) { prt ->
                            val cap = allLines
                                .filter { it.partnerId == prt.id && it.accountCode == AccountCodes.PARTNER_CAPITAL }
                                .sumOf { it.creditRial - it.debitRial }
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(prt.name, fontWeight = FontWeight.Bold)
                                        Text("${prt.role} · سهم ${MoneyUtils.toPersianDigits((prt.ownershipShareBasisPoints / 100).toString())}٪", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("سرمایه", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(MoneyUtils.formatRial(cap, showToman), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsAboutTab(
    showToman: Boolean,
    darkMode: Boolean,
    serverUrl: String,
    pinEnabled: Boolean,
    projectsCount: Int,
    entriesCount: Int,
    banksCount: Int,
    crewsCount: Int,
    receiptsCount: Int,
    onToggleUnit: () -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onTestServerUrl: (String) -> Unit,
    onSetPin: (String?) -> Unit,
    onExportBackup: () -> Unit,
    onLoadDemo: () -> Unit,
    onOpenAuditLogs: () -> Unit,
    onRequestReset: () -> Unit
) {
    var serverDraft by remember(serverUrl) { mutableStateOf(serverUrl) }
    var showPinDialog by remember { mutableStateOf(false) }
    var newPinText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.brand_icon),
                        contentDescription = "CivilLedger AI Logo",
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(18.dp))
                    )
                    Text("CivilLedger AI", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "نسخه ۱.۷.۰ · حسابداری دوطرفه و رسیدخوان هوشمند پیمانکاری",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("توسعه‌دهنده (Developer)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Omidsa596", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("پایگاه داده محلی", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Room SQLite · عدد صحیح ریال (Long)", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        item { SectionHeader("وضعیت هوش مصنوعی Gemini") }
        item {
            val aiReady = AiReceiptClient.isAiConfigured(serverUrl)
            val modeLabel = AiReceiptClient.activeModeLabel(serverUrl)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("موتور تحلیل رسید و صوت", fontWeight = FontWeight.SemiBold)
                        StatusBadge(
                            text = modeLabel,
                            isPositive = aiReady,
                            isNeutral = !aiReady
                        )
                    }
                    Text(
                        when {
                            AiReceiptClient.hasDirectKey() ->
                                "✓ کلید مستقیم Gemini داخل این بیلد فعال است و بدون هیچ تنظیمی کار می‌کند."
                            serverUrl.isNotBlank() ->
                                "متصل به سرور هوش مصنوعی سفارشی شما."
                            else ->
                                "✗ کلید GEMINI_API_KEY در این بیلد وجود ندارد. آن را با نام دقیق GEMINI_API_KEY در GitHub Secrets ذخیره کنید و بیلد جدید بگیرید. (فعلاً OCR آفلاین روی گوشی فعال است.)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { onTestServerUrl(serverDraft) },
                        enabled = aiReady || serverDraft.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تست زنده اتصال Gemini")
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("تنظیم پیشرفته سرور واسط (اختیاری)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = serverDraft,
                        onValueChange = { serverDraft = it },
                        label = { Text("آدرس سرور (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { onSaveServerUrl(serverDraft) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("ذخیره / پاک کردن آدرس سرور")
                    }
                }
            }
        }

        item { SectionHeader("تنظیمات نمایش و امنیت") }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("نمایش مبالغ به تومان", fontWeight = FontWeight.SemiBold)
                            Text("خاموش = نمایش به ریال", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = showToman, onCheckedChange = { onToggleUnit() })
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("حالت شب (Dark Mode)", fontWeight = FontWeight.SemiBold)
                            Text("مناسب کار در محیط‌های کم‌نور", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = darkMode, onCheckedChange = onToggleDarkMode)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("قفل رمز عبور (PIN)", fontWeight = FontWeight.SemiBold)
                            Text(if (pinEnabled) "فعال است (رمزگذاری SHA-256)" else "غیرفعال", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = { showPinDialog = true }) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (pinEnabled) "تغییر/حذف" else "تنظیم")
                        }
                    }
                }
            }
        }

        item { SectionHeader("پشتیبان‌گیری و ابزارها") }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "آمار: ${MoneyUtils.toPersianDigits(projectsCount.toString())} پروژه · ${MoneyUtils.toPersianDigits(entriesCount.toString())} سند · ${MoneyUtils.toPersianDigits(receiptsCount.toString())} رسید · ${MoneyUtils.toPersianDigits(banksCount.toString())} بانک · ${MoneyUtils.toPersianDigits(crewsCount.toString())} اکیپ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onExportBackup, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("خروجی پشتیبان کامل (JSON)")
                    }
                    OutlinedButton(onClick = onLoadDemo, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Default.Storage, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("بارگذاری داده‌های نمونه پیمانکاری")
                    }
                    OutlinedButton(onClick = onOpenAuditLogs, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Default.History, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("مشاهده ردپای تغییرات (Audit Log)")
                    }
                    OutlinedButton(
                        onClick = onRequestReset,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandCrimson)
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("پاک‌سازی کامل اطلاعات")
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("تنظیم قفل رمز ورود", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("رمز عددی حداقل ۴ رقمی وارد کنید (خالی بگذارید تا قفل غیرفعال شود).", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = newPinText,
                        onValueChange = { newPinText = MoneyUtils.toEnglishDigits(it).filter { ch -> ch.isDigit() } },
                        label = { Text("رمز جدید") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPinText.isEmpty() || newPinText.length >= 4) {
                            onSetPin(newPinText.ifEmpty { null })
                            newPinText = ""
                            showPinDialog = false
                        }
                    }
                ) {
                    Text("ذخیره")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("انصراف") }
            }
        )
    }
}
