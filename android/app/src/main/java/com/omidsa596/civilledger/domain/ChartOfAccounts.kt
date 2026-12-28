package com.omidsa596.civilledger.domain

enum class AccountCategory(val titleFa: String, val normalDebit: Boolean) {
    ASSET("دارایی", true),
    LIABILITY("بدهی", false),
    EQUITY("سرمایه و حقوق مالکانه", false),
    REVENUE("درآمد", false),
    EXPENSE("هزینه", true)
}

data class AccountDefinition(
    val code: String,
    val titleFa: String,
    val category: AccountCategory
)

object ChartOfAccounts {
    val all: List<AccountDefinition> = listOf(
        AccountDefinition(AccountCodes.BANK_AND_CASH, "بانک و صندوق", AccountCategory.ASSET),
        AccountDefinition(AccountCodes.ACCOUNTS_RECEIVABLE, "دریافتنی از کارفرما", AccountCategory.ASSET),
        AccountDefinition(AccountCodes.RETENTION_RECEIVABLE, "سپرده حسن انجام کار (۱۰٪)", AccountCategory.ASSET),
        AccountDefinition(AccountCodes.EMPLOYER_PENALTY_RECEIVABLE, "مطالبات خسارت از کارفرما", AccountCategory.ASSET),
        AccountDefinition(AccountCodes.CREW_ADVANCE, "مساعده پرداختی به اکیپ", AccountCategory.ASSET),
        AccountDefinition(AccountCodes.PARTNER_RECEIVABLE, "دریافتنی از شرکا", AccountCategory.ASSET),
        AccountDefinition(AccountCodes.CAPITAL_TOOLS_EQUIPMENT, "سرمایه ابزار و ادوات", AccountCategory.ASSET),

        AccountDefinition(AccountCodes.CREW_PAYABLE, "بدهی به اکیپ‌ها", AccountCategory.LIABILITY),
        AccountDefinition(AccountCodes.DAILY_WORKER_PAYABLE, "بدهی به کارگران روزمزد", AccountCategory.LIABILITY),
        AccountDefinition(AccountCodes.PARTNER_PAYABLE, "بدهی به شرکا", AccountCategory.LIABILITY),
        AccountDefinition(AccountCodes.GENERAL_PAYABLE, "بستانکاران متفرقه", AccountCategory.LIABILITY),
        AccountDefinition(AccountCodes.CONTRACTOR_PENALTY_PAYABLE, "ذخیره جریمه پیمانکار", AccountCategory.LIABILITY),

        AccountDefinition(AccountCodes.PARTNER_CAPITAL, "سرمایه شرکا", AccountCategory.EQUITY),
        AccountDefinition(AccountCodes.PARTNER_DRAWING, "برداشت شرکا", AccountCategory.EQUITY),

        AccountDefinition(AccountCodes.CONTRACT_REVENUE, "درآمد قرارداد و صورت‌وضعیت", AccountCategory.REVENUE),
        AccountDefinition(AccountCodes.EMPLOYER_PENALTY_INCOME, "درآمد خسارت کارفرما", AccountCategory.REVENUE),

        AccountDefinition(AccountCodes.EXP_CREW_LABOR, "دستمزد اکیپ اجرایی", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_DAILY_LABOR, "دستمزد کارگر روزمزد", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_PARTNER_EXEC_WAGE, "حق‌الزحمه اجرایی شریک", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_TOOL_TRANSPORT, "حمل ابزار و ادوات", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_CREW_TRANSPORT, "ایاب و ذهاب اکیپ", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_CREW_LODGING, "اسکان و تغذیه اکیپ", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_REPAIR_HYD_CUTTER, "تعمیر کاتر هیدرولیک", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_REPAIR_GAS_VIBRATOR, "تعمیر ویبراتور بنزینی", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_REPAIR_ELEC_VIBRATOR, "تعمیر ویبراتور برقی", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_TOOL_RENTAL, "اجاره ابزار و ماشین‌آلات", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_MISC, "هزینه‌های متفرقه کارگاه", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_UNFORESEEN, "هزینه‌های پیش‌بینی‌نشده", AccountCategory.EXPENSE),
        AccountDefinition(AccountCodes.EXP_CONTRACTOR_PENALTY, "کسورات و جرایم پیمانکار", AccountCategory.EXPENSE)
    )

    private val byCode: Map<String, AccountDefinition> = all.associateBy { it.code }

    val expenseAccounts: List<AccountDefinition> = all.filter { it.category == AccountCategory.EXPENSE }
    val incomeAccounts: List<AccountDefinition> = listOf(
        byCode.getValue(AccountCodes.CONTRACT_REVENUE),
        byCode.getValue(AccountCodes.EMPLOYER_PENALTY_INCOME),
        byCode.getValue(AccountCodes.ACCOUNTS_RECEIVABLE),
        byCode.getValue(AccountCodes.RETENTION_RECEIVABLE),
        byCode.getValue(AccountCodes.PARTNER_CAPITAL)
    )

    fun titleOf(code: String): String = byCode[code]?.titleFa ?: "حساب $code"
    fun find(code: String): AccountDefinition? = byCode[code]

    fun kindTitleFa(kind: String): String = when (kind) {
        "OPENING" -> "افتتاحیه"
        "EXPENSE" -> "هزینه"
        "INCOME" -> "دریافت / درآمد"
        "STATEMENT" -> "صورت‌وضعیت"
        "TRANSFER" -> "انتقال بین‌بانکی"
        "CAPITAL_TOOL" -> "خرید ابزار"
        "CREW_PAYMENT" -> "پرداخت اکیپ"
        "REVERSAL" -> "برگشت سند"
        "MANUAL" -> "سند مرکب"
        else -> kind
    }
}
