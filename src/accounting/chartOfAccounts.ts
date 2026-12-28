import type { ChartAccount, ExpenseCategory } from '../types/ledger';

export const ACCOUNT_CODES = {
  // Assets (1xxx)
  BANK_AND_CASH: '1110',
  ACCOUNTS_RECEIVABLE: '1210',
  RETENTION_RECEIVABLE: '1220',
  EMPLOYER_PENALTY_RECEIVABLE: '1230',
  CREW_ADVANCE: '1310',
  PARTNER_RECEIVABLE: '1320',
  CAPITAL_TOOLS_EQUIPMENT: '1510',

  // Liabilities (2xxx)
  CREW_PAYABLE: '2110',
  DAILY_WORKER_PAYABLE: '2120',
  PARTNER_PAYABLE: '2130',
  GENERAL_PAYABLE: '2140',
  CONTRACTOR_PENALTY_PAYABLE: '2150',

  // Equity (3xxx)
  PARTNER_CAPITAL: '3110',
  PARTNER_DRAWING: '3120',
  RETAINED_EARNINGS: '3210',

  // Revenue (4xxx)
  CONTRACT_REVENUE: '4110',
  EMPLOYER_PENALTY_INCOME: '4210',

  // Expenses (5xxx)
  EXP_CREW_LABOR: '5110',
  EXP_DAILY_LABOR: '5120',
  EXP_PARTNER_EXEC_WAGE: '5130',
  EXP_TOOL_TRANSPORT: '5210',
  EXP_CREW_TRANSPORT: '5220',
  EXP_CREW_LODGING: '5230',
  EXP_REPAIR_HYD_CUTTER: '5310',
  EXP_REPAIR_GAS_VIBRATOR: '5320',
  EXP_REPAIR_ELEC_VIBRATOR: '5330',
  EXP_TOOL_RENTAL: '5410',
  EXP_MISC: '5510',
  EXP_UNFORESEEN: '5520',
  EXP_CONTRACTOR_PENALTY: '5610',
} as const;

export const DEFAULT_CHART_OF_ACCOUNTS: ChartAccount[] = [
  { code: '1000', name: 'دارایی‌ها', type: 'ASSET', normalBalance: 'DEBIT', isGroup: true },
  { code: '1110', name: 'موجودی بانک و نقد', type: 'ASSET', normalBalance: 'DEBIT', parentCode: '1000' },
  { code: '1210', name: 'مطالبات از کارفرمایان (صورت‌وضعیت)', type: 'ASSET', normalBalance: 'DEBIT', parentCode: '1000' },
  { code: '1220', name: 'سپرده حسن انجام کار نزد کارفرما', type: 'ASSET', normalBalance: 'DEBIT', parentCode: '1000' },
  { code: '1230', name: 'مطالبات جرایم از کارفرما', type: 'ASSET', normalBalance: 'DEBIT', parentCode: '1000' },
  { code: '1310', name: 'پیش‌پرداخت / علی‌الحساب اکیپ‌ها', type: 'ASSET', normalBalance: 'DEBIT', parentCode: '1000' },
  { code: '1320', name: 'بدهی شرکا به مجموعه', type: 'ASSET', normalBalance: 'DEBIT', parentCode: '1000' },
  { code: '1510', name: 'سرمایه ابزار و ادوات اجرایی', type: 'ASSET', normalBalance: 'DEBIT', parentCode: '1000', description: 'خرید ابزار جدید در این حساب سرمایه‌ای ثبت می‌شود، نه هزینه جاری.' },

  { code: '2000', name: 'بدهی‌ها', type: 'LIABILITY', normalBalance: 'CREDIT', isGroup: true },
  { code: '2110', name: 'بدهی به اکیپ‌های اجرایی', type: 'LIABILITY', normalBalance: 'CREDIT', parentCode: '2000' },
  { code: '2120', name: 'بدهی به کارگران روزمزد', type: 'LIABILITY', normalBalance: 'CREDIT', parentCode: '2000' },
  { code: '2130', name: 'بدهی به شرکا (جاری بستانکار)', type: 'LIABILITY', normalBalance: 'CREDIT', parentCode: '2000' },
  { code: '2140', name: 'سایر حساب‌های پرداختنی', type: 'LIABILITY', normalBalance: 'CREDIT', parentCode: '2000' },
  { code: '2150', name: 'بدهی جرایم قراردادی پیمانکار', type: 'LIABILITY', normalBalance: 'CREDIT', parentCode: '2000' },

  { code: '3000', name: 'حقوق صاحبان سرمایه / شرکا', type: 'EQUITY', normalBalance: 'CREDIT', isGroup: true },
  { code: '3110', name: 'آورده سرمایه شرکا', type: 'EQUITY', normalBalance: 'CREDIT', parentCode: '3000' },
  { code: '3120', name: 'برداشت شخصی شرکا (کاهنده سرمایه)', type: 'EQUITY', normalBalance: 'DEBIT', parentCode: '3000' },
  { code: '3210', name: 'سود (زیان) انباشته', type: 'EQUITY', normalBalance: 'CREDIT', parentCode: '3000' },

  { code: '4000', name: 'درآمدها', type: 'REVENUE', normalBalance: 'CREDIT', isGroup: true },
  { code: '4110', name: 'درآمد پیمانکاری اجرای سازه', type: 'REVENUE', normalBalance: 'CREDIT', parentCode: '4000' },
  { code: '4210', name: 'درآمد جرایم قراردادی کارفرما', type: 'REVENUE', normalBalance: 'CREDIT', parentCode: '4000' },

  { code: '5000', name: 'هزینه‌های اجرایی و عملیاتی', type: 'EXPENSE', normalBalance: 'DEBIT', isGroup: true },
  { code: '5110', name: 'دستمزد متری اکیپ‌های اجرایی', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5120', name: 'دستمزد کارگران روزمزد', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5130', name: 'دستمزد کار اجرایی شرکا', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5210', name: 'حمل ابزار و تجهیزات', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5220', name: 'ایاب‌وذهاب اکیپ‌ها', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5230', name: 'اسکان اکیپ‌ها', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5310', name: 'تعمیر قیچی هیدرولیک', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5320', name: 'تعمیر ویبره بنزینی', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5330', name: 'تعمیر ویبره برقی', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5410', name: 'اجاره ابزار و تجهیزات', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5510', name: 'هزینه‌های متفرقه', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5520', name: 'هزینه‌های پیش‌بینی‌نشده', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
  { code: '5610', name: 'هزینه جرایم قراردادی پیمانکار', type: 'EXPENSE', normalBalance: 'DEBIT', parentCode: '5000' },
];

export const DEFAULT_EXPENSE_CATEGORIES: ExpenseCategory[] = [
  { id: 'cat-crew-wage', code: 'C01', name: 'دستمزد اکیپ‌ها', accountCode: ACCOUNT_CODES.EXP_CREW_LABOR, systemDefault: true },
  { id: 'cat-crew-advance', code: 'C02', name: 'علی‌الحساب اکیپ‌ها', accountCode: ACCOUNT_CODES.CREW_ADVANCE, systemDefault: true },
  { id: 'cat-daily-wage', code: 'C03', name: 'دستمزد روزمزد', accountCode: ACCOUNT_CODES.EXP_DAILY_LABOR, systemDefault: true },
  { id: 'cat-tool-transport', code: 'C04', name: 'حمل ابزار', accountCode: ACCOUNT_CODES.EXP_TOOL_TRANSPORT, systemDefault: true },
  { id: 'cat-crew-transport', code: 'C05', name: 'ایاب‌وذهاب اکیپ‌ها', accountCode: ACCOUNT_CODES.EXP_CREW_TRANSPORT, systemDefault: true },
  { id: 'cat-crew-lodging', code: 'C06', name: 'اسکان اکیپ‌ها', accountCode: ACCOUNT_CODES.EXP_CREW_LODGING, systemDefault: true },
  { id: 'cat-repair-cutter', code: 'C07', name: 'تعمیر قیچی هیدرولیک', accountCode: ACCOUNT_CODES.EXP_REPAIR_HYD_CUTTER, systemDefault: true },
  { id: 'cat-repair-gas-vib', code: 'C08', name: 'تعمیر ویبره بنزینی', accountCode: ACCOUNT_CODES.EXP_REPAIR_GAS_VIBRATOR, systemDefault: true },
  { id: 'cat-repair-elec-vib', code: 'C09', name: 'تعمیر ویبره برقی', accountCode: ACCOUNT_CODES.EXP_REPAIR_ELEC_VIBRATOR, systemDefault: true },
  { id: 'cat-tool-rental', code: 'C10', name: 'اجاره ابزار و تجهیزات', accountCode: ACCOUNT_CODES.EXP_TOOL_RENTAL, systemDefault: true },
  { id: 'cat-misc', code: 'C11', name: 'هزینه‌های متفرقه', accountCode: ACCOUNT_CODES.EXP_MISC, systemDefault: true },
  { id: 'cat-unforeseen', code: 'C12', name: 'هزینه‌های پیش‌بینی‌نشده', accountCode: ACCOUNT_CODES.EXP_UNFORESEEN, isUnforeseen: true, systemDefault: true },
  { id: 'cat-capital-tool', code: 'C13', name: 'خرید ابزار جدید (سرمایه)', accountCode: ACCOUNT_CODES.CAPITAL_TOOLS_EQUIPMENT, isCapital: true, systemDefault: true },
];
