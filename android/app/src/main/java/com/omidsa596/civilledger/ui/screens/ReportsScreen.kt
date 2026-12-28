package com.omidsa596.civilledger.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omidsa596.civilledger.data.ReceiptStorage
import com.omidsa596.civilledger.data.local.CrewEntity
import com.omidsa596.civilledger.data.local.JournalEntryEntity
import com.omidsa596.civilledger.data.local.JournalLineEntity
import com.omidsa596.civilledger.data.local.PartnerEntity
import com.omidsa596.civilledger.data.local.ProjectEntity
import com.omidsa596.civilledger.data.local.ReceiptEntity
import com.omidsa596.civilledger.domain.AccountCategory
import com.omidsa596.civilledger.domain.AccountCodes
import com.omidsa596.civilledger.domain.ChartOfAccounts
import com.omidsa596.civilledger.domain.MoneyUtils
import com.omidsa596.civilledger.ui.components.SelectOption
import com.omidsa596.civilledger.ui.components.SelectionField
import com.omidsa596.civilledger.ui.theme.BrandAmber
import com.omidsa596.civilledger.ui.theme.BrandCrimson
import com.omidsa596.civilledger.ui.theme.BrandEmerald

private data class ReportRow(
    val title: String,
    val subtitle: String,
    val amountRial: Long,
    val isPositive: Boolean? = null
)

@Composable
fun ReportsScreen(
    projects: List<ProjectEntity>,
    crews: List<CrewEntity>,
    partners: List<PartnerEntity>,
    entries: List<JournalEntryEntity>,
    allLines: List<JournalLineEntity>,
    receipts: List<ReceiptEntity>,
    showToman: Boolean,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val unitLabel = if (showToman) "تومان" else "ریال"

    val reportTypes = remember {
        listOf(
            SelectOption("project-pl", "۱. سود و زیان هر پروژه"),
            SelectOption("exp-by-cat", "۲. هزینه‌ها بر اساس دسته‌بندی"),
            SelectOption("all-cashflow", "۳. گردش مالی کل (دفتر روزنامه)"),
            SelectOption("crews", "۴. دستمزد و مانده اکیپ‌ها"),
            SelectOption("partners", "۵. حساب جاری و سرمایه شرکا"),
            SelectOption("capital-tools", "۶. سرمایه ابزار و ادوات"),
            SelectOption("retentions", "۷. سپرده حسن انجام کار (۱۰٪)"),
            SelectOption("trial-balance", "۸. تراز آزمایشی حساب‌ها"),
            SelectOption("receipts", "۹. آرشیو رسیدهای بانکی")
        )
    }

    var selectedReportId by remember { mutableStateOf("project-pl") }
    var selectedProjectId by remember { mutableStateOf("") }

    val projectOptions = remember(projects) { projects.map { SelectOption(it.id, it.name, it.code) } }

    val rows = remember(selectedReportId, selectedProjectId, projects, crews, partners, entries, allLines, receipts) {
        val scopedLines = if (selectedProjectId.isBlank()) allLines else allLines.filter { it.projectId == selectedProjectId }
        val scopedEntries = if (selectedProjectId.isBlank()) entries else entries.filter { it.projectId == selectedProjectId }

        when (selectedReportId) {
            "project-pl" -> projects
                .filter { selectedProjectId.isBlank() || it.id == selectedProjectId }
                .map { p ->
                    val pl = allLines.filter { it.projectId == p.id }
                    val rev = pl.filter { it.accountCode == AccountCodes.CONTRACT_REVENUE }.sumOf { it.creditRial - it.debitRial }
                    val exp = pl.filter { ChartOfAccounts.find(it.accountCode)?.category == AccountCategory.EXPENSE }.sumOf { it.debitRial - it.creditRial }
                    val ret = pl.filter { it.accountCode == AccountCodes.RETENTION_RECEIVABLE }.sumOf { it.debitRial - it.creditRial }
                    val profit = rev - exp
                    ReportRow(
                        title = p.name,
                        subtitle = "درآمد: ${MoneyUtils.formatPlainNumber(rev, showToman)} · هزینه: ${MoneyUtils.formatPlainNumber(exp, showToman)} · سپرده: ${MoneyUtils.formatPlainNumber(ret, showToman)}",
                        amountRial = profit,
                        isPositive = profit >= 0L
                    )
                }

            "exp-by-cat" -> ChartOfAccounts.expenseAccounts.mapNotNull { acc ->
                val sum = scopedLines.filter { it.accountCode == acc.code }.sumOf { it.debitRial - it.creditRial }
                if (sum == 0L) null else ReportRow(acc.titleFa, "کد ${acc.code}", sum, false)
            }

            "crews" -> crews
                .filter { selectedProjectId.isBlank() || it.projectId == selectedProjectId }
                .map { c ->
                    val paid = allLines.filter { it.crewId == c.id && it.accountCode == AccountCodes.EXP_CREW_LABOR }.sumOf { it.debitRial - it.creditRial }
                    val rem = c.contractAmountRial - paid
                    ReportRow(
                        title = c.name,
                        subtitle = "قرارداد: ${MoneyUtils.formatPlainNumber(c.contractAmountRial, showToman)} · پرداخت‌شده: ${MoneyUtils.formatPlainNumber(paid, showToman)}",
                        amountRial = rem,
                        isPositive = rem <= 0L
                    )
                }

            "partners" -> partners.map { prt ->
                val cap = allLines.filter { it.partnerId == prt.id && it.accountCode == AccountCodes.PARTNER_CAPITAL }.sumOf { it.creditRial - it.debitRial }
                val draw = allLines.filter { it.partnerId == prt.id && it.accountCode == AccountCodes.PARTNER_DRAWING }.sumOf { it.debitRial - it.creditRial }
                ReportRow(
                    title = prt.name,
                    subtitle = "سهم ${MoneyUtils.toPersianDigits((prt.ownershipShareBasisPoints / 100).toString())}٪ · برداشت: ${MoneyUtils.formatPlainNumber(draw, showToman)}",
                    amountRial = cap - draw,
                    isPositive = true
                )
            }

            "capital-tools" -> scopedEntries
                .filter { it.kind == "CAPITAL_TOOL" }
                .map { je ->
                    ReportRow(je.description, "${je.entryNumber} · ${MoneyUtils.toPersianDigits(je.dateJalali)}", je.totalDebitRial, true)
                }

            "retentions" -> projects
                .filter { selectedProjectId.isBlank() || it.id == selectedProjectId }
                .mapNotNull { p ->
                    val ret = allLines.filter { it.projectId == p.id && it.accountCode == AccountCodes.RETENTION_RECEIVABLE }.sumOf { it.debitRial - it.creditRial }
                    if (ret == 0L) null else ReportRow(p.name, "سپرده حسن انجام کار نزد کارفرما", ret, null)
                }

            "trial-balance" -> ChartOfAccounts.all.mapNotNull { acc ->
                val net = scopedLines.filter { it.accountCode == acc.code }.sumOf { it.debitRial - it.creditRial }
                if (net == 0L) null else ReportRow("${acc.code} · ${acc.titleFa}", acc.category.titleFa, if (acc.category.normalDebit) net else -net, null)
            }

            "receipts" -> receipts.map { r ->
                ReportRow(
                    title = r.userNote ?: r.voiceTranscript ?: "رسید بانکی",
                    subtitle = listOfNotNull(r.dateJalali, r.trackingNumber?.takeUnless { it == "نامشخص" }?.let { "پیگیری: $it" }).joinToString(" · "),
                    amountRial = r.amountRial,
                    isPositive = null
                )
            }

            else -> scopedEntries.map { je ->
                ReportRow(
                    title = je.description,
                    subtitle = "${je.entryNumber} · ${MoneyUtils.toPersianDigits(je.dateJalali)} · ${ChartOfAccounts.kindTitleFa(je.kind)}",
                    amountRial = je.totalDebitRial,
                    isPositive = null
                )
            }
        }
    }

    val totalRial = remember(rows) { rows.sumOf { it.amountRial } }
    val activeTitle = reportTypes.find { it.id == selectedReportId }?.label ?: "گزارش"

    fun exportCsv() {
        try {
            val sb = StringBuilder()
            // UTF-8 BOM so Microsoft Excel opens Persian text cleanly without garbling
            sb.append('\uFEFF')
            sb.append("عنوان,جزئیات,مبلغ ($unitLabel)\n")
            rows.forEach { r ->
                val disp = if (showToman) MoneyUtils.rialToTomanTrunc(r.amountRial) else r.amountRial
                val safeTitle = r.title.replace("\"", "\"\"")
                val safeSub = r.subtitle.replace("\"", "\"\"")
                sb.append("\"$safeTitle\",\"$safeSub\",$disp\n")
            }
            ReceiptStorage.shareTextFile(
                context = context,
                fileName = "CivilLedger_${selectedReportId}.csv",
                content = sb.toString(),
                mimeType = "text/csv",
                title = "خروجی گزارش — $activeTitle"
            )
        } catch (ex: Exception) {
            onNotify("خطا در خروجی فایل: ${ex.message ?: "نامشخص"}")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SelectionField(
                        label = "نوع گزارش",
                        selectedLabel = activeTitle,
                        options = reportTypes,
                        onSelect = { selectedReportId = it.id }
                    )
                    if (projectOptions.isNotEmpty()) {
                        SelectionField(
                            label = "فیلتر پروژه",
                            selectedLabel = projects.find { it.id == selectedProjectId }?.name ?: "همه پروژه‌ها",
                            options = projectOptions,
                            allowEmpty = true,
                            emptyLabel = "همه پروژه‌ها",
                            onSelect = { selectedProjectId = it.id }
                        )
                    }
                    Button(
                        onClick = ::exportCsv,
                        enabled = rows.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("خروجی اکسل (CSV) / اشتراک‌گذاری", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("جمع کل ($activeTitle)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(MoneyUtils.formatRial(totalRial, showToman), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (rows.isEmpty()) {
            item {
                Text(
                    "داده‌ای برای این گزارش ثبت نشده است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            items(rows) { r ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(r.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(r.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            MoneyUtils.formatRial(r.amountRial, showToman),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = when (r.isPositive) {
                                true -> BrandEmerald
                                false -> BrandCrimson
                                null -> BrandAmber
                            }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            }
        }
    }
}
