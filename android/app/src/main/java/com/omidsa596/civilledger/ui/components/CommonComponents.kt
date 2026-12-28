package com.omidsa596.civilledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omidsa596.civilledger.domain.MoneyUtils
import com.omidsa596.civilledger.ui.theme.BrandAmberBright
import com.omidsa596.civilledger.ui.theme.BrandCrimson
import com.omidsa596.civilledger.ui.theme.BrandEmerald
import com.omidsa596.civilledger.ui.theme.BrandNavy
import com.omidsa596.civilledger.ui.theme.BrandNavyDeep

@Composable
fun HeroBalanceCard(
    bankBalanceRial: Long,
    revenueRial: Long,
    expenseRial: Long,
    showToman: Boolean,
    onToggleUnit: () -> Unit,
    onQuickAdd: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(BrandNavyDeep, BrandNavy, Color(0xFF15517A))
                )
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "موجودی کل بانک و صندوق",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier.clickable { onToggleUnit() }
                ) {
                    Text(
                        text = if (showToman) "واحد: تومان ⇄" else "واحد: ریال ⇄",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandAmberBright,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Text(
                text = MoneyUtils.formatRial(bankBalanceRial, showToman),
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroSubStat(
                    modifier = Modifier.weight(1f),
                    label = "کل درآمد ثبت‌شده",
                    value = MoneyUtils.formatRial(revenueRial, showToman),
                    accent = Color(0xFF6EE7B7)
                )
                HeroSubStat(
                    modifier = Modifier.weight(1f),
                    label = "کل هزینه‌ها",
                    value = MoneyUtils.formatRial(expenseRial, showToman),
                    accent = Color(0xFFFCA5A5)
                )
            }

            Button(
                onClick = onQuickAdd,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandAmberBright,
                    contentColor = Color(0xFF1E1400)
                )
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("ثبت سریع سند مالی / پروژه", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HeroSubStat(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    accent: Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = accent,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconTint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onPrimaryClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(primaryLabel, fontWeight = FontWeight.SemiBold)
            }
            if (secondaryLabel != null && onSecondaryClick != null) {
                TextButton(onClick = onSecondaryClick) {
                    Text(secondaryLabel)
                }
            }
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    isPositive: Boolean = true,
    isNeutral: Boolean = false
) {
    val bg = when {
        isNeutral -> MaterialTheme.colorScheme.surfaceVariant
        isPositive -> BrandEmerald.copy(alpha = 0.14f)
        else -> BrandCrimson.copy(alpha = 0.14f)
    }
    val fg = when {
        isNeutral -> MaterialTheme.colorScheme.onSurfaceVariant
        isPositive -> BrandEmerald
        else -> BrandCrimson
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

@Composable
fun MoneyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    inputIsToman: Boolean,
    modifier: Modifier = Modifier
) {
    val parsedRial = MoneyUtils.parseInputToRial(value, inputIsToman)
    val unitLabel = if (inputIsToman) "تومان" else "ریال"
    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = { next ->
                val digitsOnly = MoneyUtils.toEnglishDigits(next).filter { it.isDigit() }
                onValueChange(digitsOnly)
            },
            label = { Text("$label ($unitLabel)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        if (parsedRial != null && parsedRial > 0L) {
            Text(
                text = "معادل: ${MoneyUtils.formatRial(parsedRial, showToman = true)} · ${MoneyUtils.formatRial(parsedRial, showToman = false)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 3.dp, start = 4.dp)
            )
        }
    }
}

data class SelectOption(
    val id: String,
    val label: String,
    val subtitle: String? = null
)

@Composable
fun SelectionField(
    label: String,
    selectedLabel: String,
    options: List<SelectOption>,
    onSelect: (SelectOption) -> Unit,
    modifier: Modifier = Modifier,
    allowEmpty: Boolean = false,
    emptyLabel: String = "بدون انتخاب"
) {
    var open by remember { mutableStateOf(false) }

    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable { open = true },
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
    }

    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                    if (allowEmpty) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelect(SelectOption("", emptyLabel))
                                        open = false
                                    }
                                    .padding(vertical = 12.dp, horizontal = 4.dp)
                            ) {
                                Text(emptyLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider()
                        }
                    }
                    items(options) { opt ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(opt)
                                    open = false
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp)
                        ) {
                            Text(opt.label, fontWeight = FontWeight.Medium)
                            if (!opt.subtitle.isNullOrBlank()) {
                                Text(
                                    opt.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text("بستن")
                }
            }
        )
    }
}

enum class QuickActionType {
    EXPENSE,
    INCOME,
    STATEMENT,
    TRANSFER,
    CAPITAL_TOOL,
    MANUAL_ENTRY,
    NEW_PROJECT,
    NEW_CREW,
    NEW_BANK,
    NEW_PARTNER
}

@Composable
fun QuickActionMenuDialog(
    onDismiss: () -> Unit,
    onAction: (QuickActionType) -> Unit
) {
    val actions = listOf(
        Triple(QuickActionType.EXPENSE, "ثبت هزینه / پرداخت", Icons.Default.Paid),
        Triple(QuickActionType.INCOME, "ثبت دریافت / درآمد", Icons.Default.ReceiptLong),
        Triple(QuickActionType.STATEMENT, "صورت‌وضعیت (۱۰٪ سپرده)", Icons.Default.Description),
        Triple(QuickActionType.TRANSFER, "انتقال بین‌بانکی", Icons.Default.SwapHoriz),
        Triple(QuickActionType.CAPITAL_TOOL, "خرید ابزار سرمایه‌ای", Icons.Default.Build),
        Triple(QuickActionType.MANUAL_ENTRY, "سند دوطرفه مرکب", Icons.Default.AccountBalance),
        Triple(QuickActionType.NEW_PROJECT, "افزودن پروژه جدید", Icons.Default.Apartment),
        Triple(QuickActionType.NEW_CREW, "افزودن اکیپ اجرایی", Icons.Default.Groups),
        Triple(QuickActionType.NEW_BANK, "افزودن حساب بانکی", Icons.Default.AccountBalance),
        Triple(QuickActionType.NEW_PARTNER, "افزودن شریک جدید", Icons.Default.PersonAdd)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("عملیات سریع", fontWeight = FontWeight.Bold)
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(actions) { (type, title, icon) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                onAction(type)
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}
