package com.omidsa596.civilledger.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.omidsa596.civilledger.data.local.AuditLogEntity
import com.omidsa596.civilledger.data.local.BankAccountEntity
import com.omidsa596.civilledger.data.local.CrewEntity
import com.omidsa596.civilledger.data.local.JournalEntryEntity
import com.omidsa596.civilledger.data.local.JournalLineEntity
import com.omidsa596.civilledger.data.local.PartnerEntity
import com.omidsa596.civilledger.data.local.ProjectEntity
import com.omidsa596.civilledger.domain.AccountCodes
import com.omidsa596.civilledger.domain.AccountingEngine
import com.omidsa596.civilledger.domain.ChartOfAccounts
import com.omidsa596.civilledger.domain.DraftJournalLine
import com.omidsa596.civilledger.domain.JalaliCalendar
import com.omidsa596.civilledger.domain.MoneyUtils
import com.omidsa596.civilledger.ui.components.MoneyTextField
import com.omidsa596.civilledger.ui.components.SelectOption
import com.omidsa596.civilledger.ui.components.SelectionField
import com.omidsa596.civilledger.ui.components.StatusBadge
import com.omidsa596.civilledger.ui.theme.BrandCrimson
import com.omidsa596.civilledger.ui.theme.BrandEmerald
import java.util.UUID

enum class TxMode(val titleFa: String) {
    EXPENSE("هزینه"),
    INCOME("دریافت / درآمد"),
    STATEMENT("صورت‌وضعیت"),
    TRANSFER("انتقال بانکی"),
    CAPITAL_TOOL("خرید ابزار"),
    MANUAL("سند مرکب")
}

@Composable
fun AddProjectDialog(
    nextIndex: Int,
    inputIsToman: Boolean,
    onDismiss: () -> Unit,
    onSave: (ProjectEntity) -> Unit
) {
    var code by remember { mutableStateOf("PRJ-${(100 + nextIndex)}") }
    var name by remember { mutableStateOf("") }
    var employer by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var contractText by remember { mutableStateOf("") }
    var retentionPct by remember { mutableStateOf("10") }
    var scope by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن پروژه جدید", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("کد پروژه") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("نام پروژه *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = employer,
                    onValueChange = { employer = it },
                    label = { Text("نام کارفرما") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("موقعیت / آدرس") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                MoneyTextField(
                    value = contractText,
                    onValueChange = { contractText = it },
                    label = "مبلغ کل قرارداد",
                    inputIsToman = inputIsToman
                )
                OutlinedTextField(
                    value = retentionPct,
                    onValueChange = { retentionPct = MoneyUtils.toEnglishDigits(it).filter { ch -> ch.isDigit() } },
                    label = { Text("درصد سپرده حسن انجام کار (٪)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = scope,
                    onValueChange = { scope = it },
                    label = { Text("شرح عملیات") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    if (trimmedName.isEmpty()) {
                        error = "نام پروژه را وارد کنید."
                        return@Button
                    }
                    val amountRial = MoneyUtils.parseInputToRial(contractText, inputIsToman) ?: 0L
                    val pct = (retentionPct.toIntOrNull() ?: 10).coerceIn(0, 100)
                    val today = JalaliCalendar.todayJalali()
                    onSave(
                        ProjectEntity(
                            id = UUID.randomUUID().toString(),
                            code = code.trim().ifEmpty { "PRJ-${100 + nextIndex}" },
                            name = trimmedName,
                            employerName = employer.trim().ifEmpty { "نامشخص" },
                            location = location.trim().ifEmpty { "نامشخص" },
                            startDateJalali = today,
                            expectedEndDateJalali = today,
                            status = "ACTIVE",
                            contractAmountRial = amountRial,
                            retentionPercentBasisPoints = pct * 100,
                            scopeDescription = scope.trim()
                        )
                    )
                }
            ) {
                Text("ذخیره پروژه")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
fun AddBankAccountDialog(
    partners: List<PartnerEntity>,
    inputIsToman: Boolean,
    onDismiss: () -> Unit,
    onSave: (bank: BankAccountEntity, openingBalanceRial: Long) -> Unit
) {
    var bankName by remember { mutableStateOf("") }
    var ownerName by remember { mutableStateOf("") }
    var accountNumber by remember { mutableStateOf("") }
    var cardNumber by remember { mutableStateOf("") }
    var openingText by remember { mutableStateOf("") }
    var selectedPartnerId by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val partnerOptions = remember(partners) {
        partners.map { SelectOption(it.id, it.name, it.role) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن حساب بانکی", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it; error = null },
                    label = { Text("نام بانک * (مثلاً بانک ملت)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = { Text("نام صاحب حساب *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (partnerOptions.isNotEmpty()) {
                    SelectionField(
                        label = "شریک مرتبط (اختیاری)",
                        selectedLabel = partners.find { it.id == selectedPartnerId }?.name ?: "بدون انتخاب",
                        options = partnerOptions,
                        allowEmpty = true,
                        onSelect = { selectedPartnerId = it.id }
                    )
                }
                OutlinedTextField(
                    value = accountNumber,
                    onValueChange = { accountNumber = MoneyUtils.toEnglishDigits(it) },
                    label = { Text("شماره حساب") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cardNumber,
                    onValueChange = { cardNumber = MoneyUtils.toEnglishDigits(it).filter { ch -> ch.isDigit() }.take(16) },
                    label = { Text("شماره کارت ۱۶ رقمی (اختیاری)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                MoneyTextField(
                    value = openingText,
                    onValueChange = { openingText = it },
                    label = "موجودی افتتاحیه (اختیاری)",
                    inputIsToman = inputIsToman
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (bankName.isBlank()) {
                        error = "نام بانک را وارد کنید."
                        return@Button
                    }
                    val openingRial = MoneyUtils.parseInputToRial(openingText, inputIsToman) ?: 0L
                    val bank = BankAccountEntity(
                        id = UUID.randomUUID().toString(),
                        bankName = bankName.trim(),
                        ownerName = ownerName.trim().ifEmpty { "صاحب حساب" },
                        partnerId = selectedPartnerId.ifBlank { null },
                        accountNumber = accountNumber.trim().ifEmpty { "نامشخص" },
                        cardNumber = cardNumber.trim().ifBlank { null },
                        openingBalanceRial = openingRial,
                        active = true
                    )
                    onSave(bank, openingRial)
                }
            ) {
                Text("ثبت حساب")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
fun AddCrewDialog(
    projects: List<ProjectEntity>,
    inputIsToman: Boolean,
    onDismiss: () -> Unit,
    onSave: (CrewEntity) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var leader by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var operationType by remember { mutableStateOf("قالب‌بندی و آرماتوربندی") }
    var selectedProjectId by remember { mutableStateOf(projects.firstOrNull()?.id ?: "") }
    var contractText by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val projectOptions = remember(projects) {
        projects.map { SelectOption(it.id, it.name, it.code) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن اکیپ اجرایی", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("نام اکیپ *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = leader,
                    onValueChange = { leader = it },
                    label = { Text("سرپرست اکیپ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = MoneyUtils.toEnglishDigits(it) },
                    label = { Text("شماره تماس") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = operationType,
                    onValueChange = { operationType = it },
                    label = { Text("نوع عملیات (قالب‌بندی / بتن / ...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (projectOptions.isNotEmpty()) {
                    SelectionField(
                        label = "پروژه مرتبط",
                        selectedLabel = projects.find { it.id == selectedProjectId }?.name ?: "بدون انتخاب",
                        options = projectOptions,
                        allowEmpty = true,
                        onSelect = { selectedProjectId = it.id }
                    )
                }
                MoneyTextField(
                    value = contractText,
                    onValueChange = { contractText = it },
                    label = "مبلغ کل قرارداد اکیپ",
                    inputIsToman = inputIsToman
                )
                MoneyTextField(
                    value = rateText,
                    onValueChange = { rateText = it },
                    label = "نرخ واحد (هر مترمربع)",
                    inputIsToman = inputIsToman
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "نام اکیپ را وارد کنید."
                        return@Button
                    }
                    onSave(
                        CrewEntity(
                            id = UUID.randomUUID().toString(),
                            name = name.trim(),
                            leaderName = leader.trim().ifEmpty { "نامشخص" },
                            phone = phone.trim(),
                            projectId = selectedProjectId,
                            operationType = operationType.trim().ifEmpty { "اجرایی" },
                            contractAmountRial = MoneyUtils.parseInputToRial(contractText, inputIsToman) ?: 0L,
                            ratePerMeterRial = MoneyUtils.parseInputToRial(rateText, inputIsToman) ?: 0L,
                            active = true
                        )
                    )
                }
            ) {
                Text("ذخیره اکیپ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
fun AddPartnerDialog(
    onDismiss: () -> Unit,
    onSave: (PartnerEntity) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("شریک اجرایی") }
    var phone by remember { mutableStateOf("") }
    var sharePct by remember { mutableStateOf("50") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن شریک", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("نام و نام خانوادگی *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("سمت / نقش") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = MoneyUtils.toEnglishDigits(it) },
                    label = { Text("شماره تماس") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sharePct,
                    onValueChange = { sharePct = MoneyUtils.toEnglishDigits(it).filter { ch -> ch.isDigit() } },
                    label = { Text("درصد سهم (۰ تا ۱۰۰)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "نام شریک را وارد کنید."
                        return@Button
                    }
                    val pct = (sharePct.toIntOrNull() ?: 50).coerceIn(0, 100)
                    onSave(
                        PartnerEntity(
                            id = UUID.randomUUID().toString(),
                            name = name.trim(),
                            role = role.trim().ifEmpty { "شریک" },
                            phone = phone.trim(),
                            ownershipShareBasisPoints = pct * 100
                        )
                    )
                }
            ) {
                Text("ثبت شریک")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

private data class ManualLineDraft(
    val id: String = UUID.randomUUID().toString(),
    val accountCode: String = AccountCodes.EXP_MISC,
    val isDebit: Boolean = true,
    val amountText: String = ""
)

@Composable
fun QuickTransactionDialog(
    initialMode: TxMode,
    projects: List<ProjectEntity>,
    banks: List<BankAccountEntity>,
    crews: List<CrewEntity>,
    inputIsToman: Boolean,
    initialProjectId: String? = null,
    onDismiss: () -> Unit,
    onPost: (kind: String, dateJalali: String, description: String, projectId: String?, lines: List<DraftJournalLine>) -> Unit
) {
    var mode by remember { mutableStateOf(initialMode) }
    var dateJalali by remember { mutableStateOf(JalaliCalendar.todayJalali()) }
    var description by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var selectedProjectId by remember { mutableStateOf(initialProjectId ?: projects.firstOrNull()?.id ?: "") }
    var selectedCrewId by remember { mutableStateOf("") }
    var selectedBankId by remember { mutableStateOf(banks.firstOrNull()?.id ?: "") }
    var destBankId by remember { mutableStateOf(banks.getOrNull(1)?.id ?: banks.firstOrNull()?.id ?: "") }
    var selectedExpenseCode by remember { mutableStateOf(AccountCodes.EXP_CREW_LABOR) }
    var selectedIncomeCode by remember { mutableStateOf(AccountCodes.CONTRACT_REVENUE) }
    var retentionPct by remember { mutableStateOf("10") }
    var deductionsText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val manualLines = remember {
        mutableStateListOf(
            ManualLineDraft(accountCode = AccountCodes.EXP_MISC, isDebit = true),
            ManualLineDraft(accountCode = AccountCodes.BANK_AND_CASH, isDebit = false)
        )
    }

    val projectOptions = remember(projects) { projects.map { SelectOption(it.id, it.name, it.code) } }
    val bankOptions = remember(banks) { banks.map { SelectOption(it.id, it.bankName, it.ownerName) } }
    val crewOptions = remember(crews) { crews.map { SelectOption(it.id, it.name, it.operationType) } }
    val expenseOptions = remember { ChartOfAccounts.expenseAccounts.map { SelectOption(it.code, it.titleFa, it.code) } }
    val incomeOptions = remember { ChartOfAccounts.incomeAccounts.map { SelectOption(it.code, it.titleFa, it.code) } }
    val allAccountOptions = remember { ChartOfAccounts.all.map { SelectOption(it.code, "${it.code} · ${it.titleFa}", it.category.titleFa) } }
    val modeOptions = remember { TxMode.entries.map { SelectOption(it.name, it.titleFa) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ثبت سند مالی جدید", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SelectionField(
                    label = "نوع سند",
                    selectedLabel = mode.titleFa,
                    options = modeOptions,
                    onSelect = { opt ->
                        mode = TxMode.valueOf(opt.id)
                        error = null
                    }
                )

                OutlinedTextField(
                    value = dateJalali,
                    onValueChange = { dateJalali = MoneyUtils.toEnglishDigits(it) },
                    label = { Text("تاریخ شمسی (مثلاً 1405/10/07)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; error = null },
                    label = { Text("شرح سند *") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (mode != TxMode.TRANSFER && projectOptions.isNotEmpty()) {
                    SelectionField(
                        label = "پروژه (اختیاری)",
                        selectedLabel = projects.find { it.id == selectedProjectId }?.name ?: "بدون انتخاب",
                        options = projectOptions,
                        allowEmpty = true,
                        onSelect = { selectedProjectId = it.id }
                    )
                }

                when (mode) {
                    TxMode.EXPENSE -> {
                        SelectionField(
                            label = "سرفصل هزینه",
                            selectedLabel = ChartOfAccounts.titleOf(selectedExpenseCode),
                            options = expenseOptions,
                            onSelect = { selectedExpenseCode = it.id }
                        )
                        if (crewOptions.isNotEmpty()) {
                            SelectionField(
                                label = "اکیپ مرتبط (اختیاری)",
                                selectedLabel = crews.find { it.id == selectedCrewId }?.name ?: "بدون انتخاب",
                                options = crewOptions,
                                allowEmpty = true,
                                onSelect = { selectedCrewId = it.id }
                            )
                        }
                        if (bankOptions.isNotEmpty()) {
                            SelectionField(
                                label = "حساب بانکی پرداخت‌کننده",
                                selectedLabel = banks.find { it.id == selectedBankId }?.let { "${it.bankName} (${it.ownerName})" } ?: "بانک و صندوق عمومی",
                                options = bankOptions,
                                allowEmpty = true,
                                emptyLabel = "صندوق / بانک عمومی",
                                onSelect = { selectedBankId = it.id }
                            )
                        }
                        MoneyTextField(
                            value = amountText,
                            onValueChange = { amountText = it; error = null },
                            label = "مبلغ هزینه",
                            inputIsToman = inputIsToman
                        )
                    }

                    TxMode.INCOME -> {
                        SelectionField(
                            label = "منبع دریافت / حساب بستانکار",
                            selectedLabel = ChartOfAccounts.titleOf(selectedIncomeCode),
                            options = incomeOptions,
                            onSelect = { selectedIncomeCode = it.id }
                        )
                        if (bankOptions.isNotEmpty()) {
                            SelectionField(
                                label = "حساب بانکی مقصد",
                                selectedLabel = banks.find { it.id == selectedBankId }?.let { "${it.bankName} (${it.ownerName})" } ?: "بانک و صندوق عمومی",
                                options = bankOptions,
                                allowEmpty = true,
                                emptyLabel = "صندوق / بانک عمومی",
                                onSelect = { selectedBankId = it.id }
                            )
                        }
                        MoneyTextField(
                            value = amountText,
                            onValueChange = { amountText = it; error = null },
                            label = "مبلغ دریافتی",
                            inputIsToman = inputIsToman
                        )
                    }

                    TxMode.STATEMENT -> {
                        MoneyTextField(
                            value = amountText,
                            onValueChange = { amountText = it; error = null },
                            label = "مبلغ ناخالص صورت‌وضعیت",
                            inputIsToman = inputIsToman
                        )
                        OutlinedTextField(
                            value = retentionPct,
                            onValueChange = { retentionPct = MoneyUtils.toEnglishDigits(it).filter { ch -> ch.isDigit() } },
                            label = { Text("درصد سپرده حسن انجام کار (٪)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        MoneyTextField(
                            value = deductionsText,
                            onValueChange = { deductionsText = it },
                            label = "کسورات / جریمه (اختیاری)",
                            inputIsToman = inputIsToman
                        )
                        val grossPreview = MoneyUtils.parseInputToRial(amountText, inputIsToman) ?: 0L
                        val dedPreview = MoneyUtils.parseInputToRial(deductionsText, inputIsToman) ?: 0L
                        val pctInt = (retentionPct.toIntOrNull() ?: 10).coerceIn(0, 100)
                        if (grossPreview > 0L) {
                            val retRial = MoneyUtils.computePercentRial(grossPreview, pctInt * 100)
                            val netRial = (grossPreview - retRial - dedPreview).coerceAtLeast(0L)
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("سپرده حسن انجام کار (دارایی ۱۲۲۰): ${MoneyUtils.formatRial(retRial, inputIsToman)}", style = MaterialTheme.typography.labelSmall)
                                    Text("مطالبه خالص از کارفرما (۱۲۱۰): ${MoneyUtils.formatRial(netRial, inputIsToman)}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    TxMode.TRANSFER -> {
                        if (banks.size < 2) {
                            Text(
                                "برای انتقال بین‌بانکی حداقل ۲ حساب بانکی ثبت کنید.",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            SelectionField(
                                label = "بانک مبدأ",
                                selectedLabel = banks.find { it.id == selectedBankId }?.let { "${it.bankName} (${it.ownerName})" } ?: "انتخاب کنید",
                                options = bankOptions,
                                onSelect = { selectedBankId = it.id }
                            )
                            SelectionField(
                                label = "بانک مقصد",
                                selectedLabel = banks.find { it.id == destBankId }?.let { "${it.bankName} (${it.ownerName})" } ?: "انتخاب کنید",
                                options = bankOptions,
                                onSelect = { destBankId = it.id }
                            )
                        }
                        MoneyTextField(
                            value = amountText,
                            onValueChange = { amountText = it; error = null },
                            label = "مبلغ انتقال",
                            inputIsToman = inputIsToman
                        )
                    }

                    TxMode.CAPITAL_TOOL -> {
                        Text(
                            "این خرید در سرفصل «دارایی ابزار و ادوات (۱۵۱۰)» ثبت می‌شود و هزینه جاری تلقی نمی‌شود.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (bankOptions.isNotEmpty()) {
                            SelectionField(
                                label = "پرداخت از حساب",
                                selectedLabel = banks.find { it.id == selectedBankId }?.let { "${it.bankName} (${it.ownerName})" } ?: "بانک و صندوق عمومی",
                                options = bankOptions,
                                allowEmpty = true,
                                emptyLabel = "صندوق / بانک عمومی",
                                onSelect = { selectedBankId = it.id }
                            )
                        }
                        MoneyTextField(
                            value = amountText,
                            onValueChange = { amountText = it; error = null },
                            label = "مبلغ خرید ابزار",
                            inputIsToman = inputIsToman
                        )
                    }

                    TxMode.MANUAL -> {
                        manualLines.forEachIndexed { idx, row ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("ردیف ${MoneyUtils.toPersianDigits((idx + 1).toString())}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            TextButton(
                                                onClick = { manualLines[idx] = row.copy(isDebit = !row.isDebit) }
                                            ) {
                                                Text(
                                                    if (row.isDebit) "بدهکار" else "بستانکار",
                                                    color = if (row.isDebit) BrandEmerald else BrandCrimson,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            if (manualLines.size > 2) {
                                                IconButton(onClick = { manualLines.removeAt(idx) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = null, tint = BrandCrimson)
                                                }
                                            }
                                        }
                                    }
                                    SelectionField(
                                        label = "سرفصل حساب",
                                        selectedLabel = "${row.accountCode} · ${ChartOfAccounts.titleOf(row.accountCode)}",
                                        options = allAccountOptions,
                                        onSelect = { opt -> manualLines[idx] = row.copy(accountCode = opt.id) }
                                    )
                                    MoneyTextField(
                                        value = row.amountText,
                                        onValueChange = { txt -> manualLines[idx] = row.copy(amountText = txt) },
                                        label = if (row.isDebit) "مبلغ بدهکار" else "مبلغ بستانکار",
                                        inputIsToman = inputIsToman
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { manualLines.add(ManualLineDraft()) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("افزودن ردیف حساب")
                        }

                        val sumDr = manualLines.filter { it.isDebit }.sumOf { MoneyUtils.parseInputToRial(it.amountText, inputIsToman) ?: 0L }
                        val sumCr = manualLines.filter { !it.isDebit }.sumOf { MoneyUtils.parseInputToRial(it.amountText, inputIsToman) ?: 0L }
                        val balanced = sumDr > 0L && sumDr == sumCr
                        StatusBadge(
                            text = if (balanced) "تراز است (${MoneyUtils.formatRial(sumDr, inputIsToman)})"
                            else "تراز نیست · بدهکار: ${MoneyUtils.formatPlainNumber(sumDr, inputIsToman)} / بستانکار: ${MoneyUtils.formatPlainNumber(sumCr, inputIsToman)}",
                            isPositive = balanced
                        )
                    }
                }

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val desc = description.trim()
                    if (desc.isEmpty()) {
                        error = "شرح سند را وارد کنید."
                        return@Button
                    }
                    val projId = selectedProjectId.ifBlank { null }
                    val bankId = selectedBankId.ifBlank { null }
                    val crewId = selectedCrewId.ifBlank { null }

                    try {
                        val draftLines = when (mode) {
                            TxMode.EXPENSE -> {
                                val amt = MoneyUtils.parseInputToRial(amountText, inputIsToman) ?: 0L
                                require(amt > 0L) { "مبلغ هزینه باید بزرگ‌تر از صفر باشد." }
                                listOf(
                                    DraftJournalLine(selectedExpenseCode, amt, 0L, projectId = projId, crewId = crewId, description = desc),
                                    DraftJournalLine(AccountCodes.BANK_AND_CASH, 0L, amt, projectId = projId, bankAccountId = bankId, description = desc)
                                )
                            }

                            TxMode.INCOME -> {
                                val amt = MoneyUtils.parseInputToRial(amountText, inputIsToman) ?: 0L
                                require(amt > 0L) { "مبلغ دریافتی باید بزرگ‌تر از صفر باشد." }
                                listOf(
                                    DraftJournalLine(AccountCodes.BANK_AND_CASH, amt, 0L, projectId = projId, bankAccountId = bankId, description = desc),
                                    DraftJournalLine(selectedIncomeCode, 0L, amt, projectId = projId, description = desc)
                                )
                            }

                            TxMode.STATEMENT -> {
                                val gross = MoneyUtils.parseInputToRial(amountText, inputIsToman) ?: 0L
                                val ded = MoneyUtils.parseInputToRial(deductionsText, inputIsToman) ?: 0L
                                val pct = (retentionPct.toIntOrNull() ?: 10).coerceIn(0, 100)
                                AccountingEngine.buildProgressStatementLines(
                                    grossRial = gross,
                                    retentionBasisPoints = pct * 100,
                                    deductionsRial = ded,
                                    projectId = projId
                                )
                            }

                            TxMode.TRANSFER -> {
                                val amt = MoneyUtils.parseInputToRial(amountText, inputIsToman) ?: 0L
                                require(selectedBankId.isNotBlank() && destBankId.isNotBlank()) { "بانک مبدأ و مقصد را انتخاب کنید." }
                                AccountingEngine.buildInterBankTransferLines(amt, selectedBankId, destBankId)
                            }

                            TxMode.CAPITAL_TOOL -> {
                                val amt = MoneyUtils.parseInputToRial(amountText, inputIsToman) ?: 0L
                                AccountingEngine.buildToolCapitalPurchaseLines(amt, bankId ?: "", projId)
                            }

                            TxMode.MANUAL -> {
                                manualLines.map { row ->
                                    val amt = MoneyUtils.parseInputToRial(row.amountText, inputIsToman) ?: 0L
                                    DraftJournalLine(
                                        accountCode = row.accountCode,
                                        debitRial = if (row.isDebit) amt else 0L,
                                        creditRial = if (!row.isDebit) amt else 0L,
                                        projectId = projId,
                                        bankAccountId = if (row.accountCode == AccountCodes.BANK_AND_CASH) bankId else null,
                                        description = desc
                                    )
                                }
                            }
                        }

                        AccountingEngine.validateBalanced(draftLines)
                        onPost(mode.name, dateJalali.trim().ifEmpty { JalaliCalendar.todayJalali() }, desc, projId, draftLines)
                    } catch (ex: IllegalArgumentException) {
                        error = ex.message ?: "اطلاعات سند نامعتبر یا ناتراز است."
                    }
                }
            ) {
                Text("ثبت سند تراز")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
fun EntryDetailDialog(
    entry: JournalEntryEntity,
    lines: List<JournalLineEntity>,
    showToman: Boolean,
    onDismiss: () -> Unit,
    onReverse: () -> Unit
) {
    var confirmReverse by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(entry.entryNumber, fontWeight = FontWeight.Bold)
                StatusBadge(
                    text = if (entry.status == "POSTED") "ثبت قطعی" else "برگشت‌خورده",
                    isPositive = entry.status == "POSTED"
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(entry.description, fontWeight = FontWeight.Medium)
                Text(
                    "تاریخ: ${MoneyUtils.toPersianDigits(entry.dateJalali)} · نوع: ${ChartOfAccounts.kindTitleFa(entry.kind)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                lines.forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ChartOfAccounts.titleOf(line.accountCode), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(line.accountCode, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (line.debitRial > 0L) {
                            Text(
                                "بدهکار: ${MoneyUtils.formatRial(line.debitRial, showToman)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Text(
                                "بستانکار: ${MoneyUtils.formatRial(line.creditRial, showToman)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandCrimson,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("جمع تراز سند", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                    Text(MoneyUtils.formatRial(entry.totalDebitRial, showToman), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                }
                if (entry.status == "POSTED" && entry.kind != "REVERSAL") {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { confirmReverse = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandCrimson)
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("برگشت سند (بدون حذف تاریخچه)")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("بستن") }
        }
    )

    if (confirmReverse) {
        AlertDialog(
            onDismissRequest = { confirmReverse = false },
            title = { Text("تأیید برگشت سند") },
            text = { Text("یک سند معکوس تراز جدید برای خنثی‌سازی «${entry.entryNumber}» ثبت می‌شود و سند اصلی برای حفظ ردپای حسابرسی باقی می‌ماند.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReverse = false
                        onReverse()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) {
                    Text("تأیید برگشت")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReverse = false }) { Text("انصراف") }
            }
        )
    }
}

@Composable
fun AuditLogDialog(
    logs: List<AuditLogEntity>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("گزارش ردپای تغییرات (Audit Log)", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (logs.isEmpty()) {
                    Text("هنوز رویدادی ثبت نشده است.", style = MaterialTheme.typography.bodySmall)
                } else {
                    logs.forEach { log ->
                        Column {
                            Text(log.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(
                                "${log.action} · ${log.timestampIso.take(19).replace('T', ' ')}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("بستن") }
        }
    )
}
