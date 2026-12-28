package com.omidsa596.civilledger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.omidsa596.civilledger.data.local.CivilLedgerDatabase
import com.omidsa596.civilledger.domain.AccountCodes
import com.omidsa596.civilledger.domain.JalaliCalendar
import com.omidsa596.civilledger.domain.MoneyUtils
import com.omidsa596.civilledger.ui.theme.CivilLedgerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CivilLedgerTheme {
                // Full RTL layout direction enforced for Persian UI
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    CivilLedgerApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CivilLedgerApp() {
    val context = LocalContext.current
    val db = remember { CivilLedgerDatabase.getInstance(context) }
    val dao = remember { db.ledgerDao() }

    val projects by dao.observeProjects().collectAsState(initial = emptyList())
    val entries by dao.observeJournalEntries().collectAsState(initial = emptyList())
    val bankNet by dao.observeAccountNetDebit(AccountCodes.BANK_AND_CASH).collectAsState(initial = 0L)
    val retentionNet by dao.observeAccountNetDebit(AccountCodes.RETENTION_RECEIVABLE).collectAsState(initial = 0L)
    val capitalTools by dao.observeAccountNetDebit(AccountCodes.CAPITAL_TOOLS_EQUIPMENT).collectAsState(initial = 0L)

    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "CivilLedger AI",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
                    label = { Text("داشبورد") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Folder, contentDescription = null) },
                    label = { Text("پروژه‌ها") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.AccountBalance, contentDescription = null) },
                    label = { Text("اسناد") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Info, contentDescription = null) },
                    label = { Text("درباره") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    Text(
                        text = "تاریخ امروز: ${MoneyUtils.toPersianDigits(JalaliCalendar.todayJalali())}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(12.dp))
                    MetricCard("موجودی کل بانک و نقد", MoneyUtils.formatRial(bankNet, showToman = true))
                    Spacer(Modifier.height(8.dp))
                    MetricCard("سپرده حسن انجام کار نزد کارفرما (۱۰٪)", MoneyUtils.formatRial(retentionNet, showToman = true))
                    Spacer(Modifier.height(8.dp))
                    MetricCard("سرمایه ابزار و ادوات", MoneyUtils.formatRial(capitalTools, showToman = true))
                    Spacer(Modifier.height(8.dp))
                    MetricCard("تعداد پروژه‌ها / اسناد ثبت‌شده", "${MoneyUtils.toPersianDigits(projects.size.toString())} پروژه · ${MoneyUtils.toPersianDigits(entries.size.toString())} سند")
                }

                1 -> {
                    if (projects.isEmpty()) {
                        Text("هنوز پروژه‌ای در پایگاه داده محلی ثبت نشده است.")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                            items(projects) { p ->
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                                    Text(p.name, fontWeight = FontWeight.SemiBold)
                                    Text("${p.code} · کارفرما: ${p.employerName}", style = MaterialTheme.typography.bodySmall)
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }

                2 -> {
                    if (entries.isEmpty()) {
                        Text("هنوز سند حسابداری قطعی ثبت نشده است.")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                            items(entries) { je ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(je.description, fontWeight = FontWeight.Medium)
                                        Text("${je.entryNumber} · ${MoneyUtils.toPersianDigits(je.dateJalali)}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(MoneyUtils.formatRial(je.totalDebitRial, showToman = true), fontWeight = FontWeight.Bold)
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }

                3 -> {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("CivilLedger AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("سیستم حسابداری دوطرفه و مدیریت مالی پیمانکاری اجرای سازه (Offline First)")
                            HorizontalDivider()
                            Text("توسعه‌دهنده (Developer)", style = MaterialTheme.typography.labelSmall)
                            Text("Omidsa596", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            HorizontalDivider()
                            Text("حداقل نسخه پشتیبانی: Android 10 (API 29)", style = MaterialTheme.typography.bodySmall)
                            Text("ذخیره‌سازی مالی: عدد صحیح ریال (Long)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
