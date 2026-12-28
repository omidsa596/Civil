import dotenv from 'dotenv';
import express from 'express';
import path from 'path';
import { fileURLToPath } from 'url';
import { GoogleGenAI } from '@google/genai';

dotenv.config();

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const app = express();
app.use(express.json({ limit: '25mb' }));

function getGeminiClient(): GoogleGenAI {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey) {
    throw new Error('GEMINI_API_KEY در تنظیمات سرور (Settings > Secrets) تعریف نشده است.');
  }
  return new GoogleGenAI({
    apiKey,
    httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
  });
}

function stripDataUrl(dataUrl: string): { mimeType: string; base64: string } {
  const match = dataUrl.match(/^data:([^;]+);base64,(.+)$/);
  if (match) {
    return { mimeType: match[1], base64: match[2] };
  }
  return { mimeType: 'image/jpeg', base64: dataUrl };
}

const RECEIPT_SCHEMA = {
  type: 'object',
  properties: {
    sourceBankName: { type: 'string', description: 'نام بانک مبدأ یا نامشخص' },
    destBankName: { type: 'string', description: 'نام بانک مقصد یا نامشخص' },
    sourceCardNumber: { type: 'string', description: 'شماره کارت مبدأ یا نامشخص' },
    destCardNumber: { type: 'string', description: 'شماره کارت مقصد یا نامشخص' },
    sourceHolderName: { type: 'string', description: 'نام دارنده حساب/کارت مبدأ یا نامشخص' },
    destHolderName: { type: 'string', description: 'نام دارنده حساب/کارت مقصد یا نامشخص' },
    accountNumber: { type: 'string', description: 'شماره حساب یا نامشخص' },
    iban: { type: 'string', description: 'شماره شبا یا نامشخص' },
    transactionNumber: { type: 'string', description: 'شماره تراکنش (متمایز از پیگیری و ارجاع) یا نامشخص' },
    trackingNumber: { type: 'string', description: 'شماره پیگیری یا نامشخص' },
    referenceNumber: { type: 'string', description: 'شماره ارجاع یا نامشخص' },
    depositNumber: { type: 'string', description: 'شماره سپرده یا نامشخص' },
    amountRial: {
      type: ['integer', 'null'],
      description: 'مبلغ کل به عدد صحیح ریال. اگر رسید به تومان بود در ۱۰ ضرب کن. اگر ناخوانا است null بگذار.',
    },
    currencyDetected: { type: 'string', description: 'ریال یا تومان یا نامشخص' },
    dateJalali: { type: 'string', description: 'تاریخ شمسی به فرمت YYYY/MM/DD یا نامشخص' },
    timeText: { type: 'string', description: 'ساعت تراکنش HH:MM یا نامشخص' },
    sourceDescription: { type: 'string', description: 'شرح مبدأ یا نامشخص' },
    destDescription: { type: 'string', description: 'شرح مقصد یا نامشخص' },
    bankStatus: { type: 'string', description: 'وضعیت تراکنش (موفق/ناموفق/نامشخص)' },
    bankNote: { type: 'string', description: 'توضیحات بانک روی رسید یا نامشخص' },
    suggestedKind: {
      type: 'string',
      enum: [
        'EMPLOYER_RECEIPT',
        'CREW_PAYMENT',
        'CREW_ADVANCE',
        'DAILY_WORKER_PAYMENT',
        'PROJECT_EXPENSE',
        'TOOL_PURCHASE',
        'PARTNER_CONTRIBUTION',
        'PARTNER_EXPENSE_PAYMENT',
        'PARTNER_DRAWING',
        'PARTNER_EXECUTIVE_WAGE',
        'BANK_TRANSFER',
        'DEBT_PAYMENT',
        'RECEIVABLE_COLLECTION',
        'RETENTION_COLLECTION',
        'PENALTY_CONTRACTOR',
        'PENALTY_EMPLOYER',
        'ADJUSTMENT',
      ],
    },
    suggestedProjectName: { type: 'string', description: 'نام پروژه پیشنهادی از فهرست یا نامشخص' },
    suggestedStageName: { type: 'string', description: 'نام مرحله پیشنهادی یا نامشخص' },
    suggestedCategoryName: { type: 'string', description: 'نام دسته‌بندی هزینه پیشنهادی یا نامشخص' },
    suggestedPartnerOrCrewName: { type: 'string', description: 'نام شریک/اکیپ/کارگر مرتبط یا نامشخص' },
    warnings: {
      type: 'array',
      items: { type: 'string' },
      description: 'هشدارها درباره بخش‌های ناخوانا، کمبود اطلاعات یا موارد نیازمند بررسی کاربر',
    },
    items: {
      type: 'array',
      items: {
        type: 'object',
        properties: {
          title: { type: 'string' },
          amountRial: { type: ['integer', 'null'] },
          suggestedCategoryName: { type: 'string' },
          note: { type: 'string' },
        },
        required: ['title', 'amountRial', 'suggestedCategoryName', 'note'],
      },
      description: 'اگر رسید/توضیح چندقلمی است هر قلم را جدا کن؛ در غیر این صورت خالی یا تک‌ردیف بگذار.',
    },
    overallNote: { type: 'string', description: 'خلاصه فارسی کوتاه برای بازبینی کاربر' },
  },
  required: [
    'sourceBankName',
    'destBankName',
    'sourceCardNumber',
    'destCardNumber',
    'sourceHolderName',
    'destHolderName',
    'accountNumber',
    'iban',
    'transactionNumber',
    'trackingNumber',
    'referenceNumber',
    'depositNumber',
    'amountRial',
    'currencyDetected',
    'dateJalali',
    'timeText',
    'sourceDescription',
    'destDescription',
    'bankStatus',
    'bankNote',
    'suggestedKind',
    'suggestedProjectName',
    'suggestedStageName',
    'suggestedCategoryName',
    'suggestedPartnerOrCrewName',
    'warnings',
    'items',
    'overallNote',
  ],
};

app.post('/api/scan-receipt', async (req, res) => {
  try {
    const { imageDataUrl, userNote, voiceTranscript, context } = req.body ?? {};
    if (!imageDataUrl && !userNote && !voiceTranscript) {
      res.status(400).json({ error: 'لطفاً تصویر رسید یا توضیح متنی/صوتی را ارسال کنید.' });
      return;
    }

    const ai = getGeminiClient();
    const systemInstruction = `شما یک حسابدار خبره پیمانکاری ساختمان در ایران هستید که رسیدهای بانکی (از جمله بانک قرض‌الحسنه رسالت، شتاب، ساتنا، پایا، کارت‌به‌کارت) و توضیحات کاربر را تحلیل می‌کنید.
قواعد قطعی و غیرقابل چشم‌پوشی:
1. هیچ عددی یا اطلاعاتی را حدس نزن و جعل نکن. هر فیلدی که روی رسید خوانا نیست یا وجود ندارد را دقیقاً "نامشخص" بگذار و برای مبلغ ناخوانا null برگردان.
2. شماره پیگیری، شماره ارجاع و شماره تراکنش را کاملاً جدا از هم بخوان و یکی فرض نکن.
3. مبلغ را به عدد صحیح ریال (بدون اعشار) برگردان. اگر واحد روی رسید یا توضیح کاربر «تومان» است، دقیقاً در ۱۰ ضرب کن تا به ریال تبدیل شود.
4. خرید ابزار جدید را با suggestedKind = TOOL_PURCHASE پیشنهاد بده (نه هزینه جاری).
5. تعمیر ابزار را با PROJECT_EXPENSE پیشنهاد بده.
6. علی‌الحساب اکیپ را CREW_ADVANCE پیشنهاد بده.
7. اگر توضیح یا رسید شامل چند قلم هزینه متفاوت است (مثل دریل، مته، لوازم مصرفی)، آن‌ها را در آرایه items تفکیک کن.
8. اگر اطلاعات پروژه، مرحله، دسته‌بندی یا شخص در متن/صدا آمده، از فهرست زمینه‌ی ارائه‌شده تطبیق بده و پیشنهاد بده.
9. تمام متن‌ها و هشدارها به فارسی شفاف و دقیق باشند.`;

    const inputParts: Array<
      | { type: 'image'; mime_type: string; data: string }
      | { type: 'text'; text: string }
    > = [];

    if (imageDataUrl && typeof imageDataUrl === 'string') {
      const { mimeType, base64 } = stripDataUrl(imageDataUrl);
      inputParts.push({ type: 'image', mime_type: mimeType, data: base64 });
    }

    const contextSummary = JSON.stringify(
      {
        projects: context?.projects ?? [],
        crews: context?.crews ?? [],
        partners: context?.partners ?? [],
        categories: context?.categories ?? [],
      },
      null,
      0
    );

    const promptLines = [
      'لطفاً این سند/رسید مالی و توضیحات کاربر را دقیق تحلیل کن و خروجی JSON مطابق اسکیما برگردان.',
      userNote ? `توضیح متنی کاربر: ${String(userNote)}` : '',
      voiceTranscript ? `متن تبدیل‌شده از توضیح صوتی کاربر: ${String(voiceTranscript)}` : '',
      `زمینه سیستم (فهرست پروژه‌ها، اکیپ‌ها، شرکا و دسته‌بندی‌ها): ${contextSummary}`,
    ].filter(Boolean);

    inputParts.push({ type: 'text', text: promptLines.join('\n') });

    const interaction = await ai.interactions.create({
      model: 'gemini-helium',
      system_instruction: systemInstruction,
      input: inputParts,
      store: false,
      response_format: {
        type: 'text',
        mime_type: 'application/json',
        schema: RECEIPT_SCHEMA,
      },
    });

    const jsonText = interaction.output_text?.trim();
    if (!jsonText) {
      res.status(502).json({ error: 'پاسخ معتبری از سرویس هوش مصنوعی دریافت نشد.' });
      return;
    }

    const parsed = JSON.parse(jsonText);
    res.json({ draft: parsed });
  } catch (error) {
    const message = error instanceof Error ? error.message : 'خطای نامشخص در تحلیل رسید.';
    res.status(500).json({ error: message });
  }
});

app.post('/api/transcribe-audio', async (req, res) => {
  try {
    const { audioDataUrl } = req.body ?? {};
    if (!audioDataUrl || typeof audioDataUrl !== 'string') {
      res.status(400).json({ error: 'فایل صوتی ارسال نشده است.' });
      return;
    }
    const ai = getGeminiClient();
    const { mimeType, base64 } = stripDataUrl(audioDataUrl);

    const interaction = await ai.interactions.create({
      model: 'gemini-helium',
      system_instruction:
        'فقط متن گفته‌شده به زبان فارسی را دقیق و بدون اضافه کردن توضیح اضافی رونویسی کن.',
      input: [
        { type: 'audio', mime_type: mimeType, data: base64 },
        { type: 'text', text: 'متن فارسی این توضیح صوتی مالی را دقیق بنویس.' },
      ],
      store: false,
    });

    res.json({ transcript: interaction.output_text?.trim() ?? '' });
  } catch (error) {
    const message = error instanceof Error ? error.message : 'خطا در تبدیل صدا به متن.';
    res.status(500).json({ error: message });
  }
});

app.get('/api/health', (_req, res) => {
  res.json({ status: 'ok', aiConfigured: Boolean(process.env.GEMINI_API_KEY) });
});

app.get('/api/download-github-zip', (_req, res) => {
  const zipPath = path.resolve(__dirname, 'public', 'downloads', 'CivilLedger-AI-GitHub.zip');
  res.download(zipPath, 'CivilLedger-AI-GitHub.zip', (err) => {
    if (err && !res.headersSent) {
      res.status(404).json({ error: 'فایل ZIP یافت نشد.' });
    }
  });
});

async function startServer() {
  const isProd = process.env.NODE_ENV === 'production';
  const port = Number(process.env.PORT) || 3000;

  if (!isProd) {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distPath = path.resolve(__dirname, 'dist');
    app.use(express.static(distPath));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distPath, 'index.html'));
    });
  }

  app.listen(port, '0.0.0.0', () => {
    console.log(`CivilLedger AI server running at http://localhost:${port}`);
  });
}

startServer().catch((err) => {
  console.error('Server startup failed:', err);
  process.exit(1);
});
