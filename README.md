# CivilLedger AI — سیستم حسابداری دوطرفه و مدیریت مالی پیمانکاری سازه

**توسعه‌دهنده:** `Omidsa596`  
**پلتفرم هدف:** Android Native (حداقل **Android 10 / API 29**)  
**زبان و رابط کاربری:** فارسی کامل، راست‌چین (RTL)، تقویم شمسی  
**واحد پول ذخیره:** عدد صحیح ریال (`Long` — بدون Float و Double) / نمایش قابل تغییر بین ریال و تومان

---

## معرفی

**CivilLedger AI** یک سیستم جامع حسابداری دوطرفه، مدیریت پروژه‌ها، قراردادها، صورت‌وضعیت‌ها، سپرده حسن انجام کار، اکیپ‌های اجرایی، کارگران روزمزد، شرکا، سرمایه ابزار و رسیدخوان هوشمند مبتنی بر **Gemini AI** ویژه پیمانکاران اجرای سازه‌های ساختمانی است.

این مخزن شامل دو بخش هماهنگ است:
1. **سورس کامل پروژه بومی اندروید (`/android`)** — Kotlin، Jetpack Compose، Material 3، Room Database، `minSdk = 29`، امضای امن Release و تست‌های واحد مالی.
2. **اتوماسیون ساخت و انتشار APK (`/.github/workflows/build-release-apk.yml`)** — اجرای خودکار تست‌ها، تولید APK Debug، تولید APK Release امضاشده (در صورت تنظیم Secrets) و ایجاد GitHub Release روی تگ‌های نسخه (`v1.0.0`).
3. **پیش‌نمایش تعاملی کامل وب (`/src` و `/server.ts`)** — برای تست سریع منطق حسابداری دوطرفه، رسیدخوان هوشمند Gemini AI، گزارش‌های ۱۸گانه و خروجی واقعی Excel (XLSX) و PDF چاپی A4 راست‌چین.

---

## پیش‌نیازهای توسعه اندروید

- Android Studio (نسخه Ladybug یا جدیدتر)
- JDK 17 (Temurin یا OpenJDK)
- Android SDK Platform 35 و Build Tools 35.0.0
- **حداقل نسخه پشتیبانی اندروید:** `Android 10 (API 29)` — در `android/app/build.gradle.kts` مقدار `minSdk = 29` تنظیم شده است.

---

## باز کردن و Build محلی پروژه اندروید

1. در Android Studio گزینه **Open** را بزنید و پوشه **`android`** را انتخاب کنید.
2. پس از Gradle Sync:
   - برای ساخت نسخه **Debug**:
     ```bash
     cd android
     ./gradlew testDebugUnitTest assembleDebug
     ```
     مسیر خروجی APK Debug:
     `android/app/build/outputs/apk/debug/app-debug.apk`
   - برای ساخت نسخه **Release امضاشده** به‌صورت محلی، متغیرهای محیطی زیر را در ترمینال ست کنید (هرگز رمزها را داخل فایل‌های Gradle ننویسید):
     ```bash
     export ANDROID_KEYSTORE_PATH=/secure/path/civilledger-release.jks
     export ANDROID_KEYSTORE_PASSWORD="YOUR_STORE_PASSWORD"
     export ANDROID_KEY_ALIAS="YOUR_KEY_ALIAS"
     export ANDROID_KEY_PASSWORD="YOUR_KEY_PASSWORD"
     ./gradlew assembleRelease
     ```

---

## تنظیمات امن Gemini AI

کلید API جمنای **هرگز نباید داخل APK یا سورس کلاینت قرار بگیرد.**  
برای استفاده ایمن از رسیدخوان هوشمند در نسخه اندروید:
- درخواست‌های تصویر و متن به یک Backend امن (مانند `server.ts` همین مخزن یا Firebase AI Logic / App Check) ارسال می‌شوند.
- کلید `GEMINI_API_KEY` فقط در متغیرهای محیطی سرور (Secret Manager / Secrets) ذخیره می‌شود.
- هنگام قطع اینترنت، هسته حسابداری آفلاین (Room Database) بدون هیچ وقفه‌ای کار می‌کند.

---

## راهنمای مرحله‌به‌مرحله ساخت Keystore و امضای APK در GitHub Actions

> **هشدار بسیار مهم:**  
> فایل Keystore و رمزهای آن هویت دائمی اپلیکیشن شما هستند. **اگر Keystore گم شود یا فراموش شود، انتشار به‌روزرسانی‌های بعدی روی نصب قبلی کاربران اندروید ممکن نخواهد بود.** همیشه حداقل دو نسخه پشتیبان آفلاین و رمزگذاری‌شده از فایل `.jks` و رمزهای آن در محلی امن و **خارج از مخزن Git** نگهداری کنید.

### گام ۱: ساخت Keystore اختصاصی با `keytool`
در ترمینال سیستم خود (JDK نصب شده باشد) اجرا کنید:
```bash
keytool -genkeypair -v \
  -keystore civilledger-release.jks \
  -alias civilledger_key \
  -keyalg RSA -keysize 2048 -validity 10000
```
اطلاعات نام، سازمان و رمزهای قوی را وارد کنید. فایل `civilledger-release.jks` ساخته می‌شود.

### گام ۲: تبدیل فایل Keystore به Base64
- **Linux / macOS:**
  ```bash
  base64 -w 0 civilledger-release.jks > keystore.b64.txt
  ```
  (در macOS اگر `-w` خطا داد: `base64 -i civilledger-release.jks | tr -d '\n' > keystore.b64.txt`)
- **Windows (PowerShell):**
  ```powershell
  [Convert]::ToBase64String([IO.File]::ReadAllBytes("civilledger-release.jks")) | Set-Content -NoNewline keystore.b64.txt
  ```
محتوای داخل `keystore.b64.txt` را کپی کرده و پس از ثبت Secret، فایل متنی موقت را پاک کنید.

### گام ۳: ثبت ۴ Secret در تنظیمات مخزن GitHub
در GitHub وارد مخزن شوید:  
**Settings → Secrets and variables → Actions → New repository secret**

دقیقاً این ۴ Secret را با نام‌های زیر اضافه کنید:

| نام Secret | مقدار |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | رشته Base64 یک‌خطی فایل `.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | رمز Keystore (`storepass`) |
| `ANDROID_KEY_ALIAS` | نام Alias (مثلاً `civilledger_key`) |
| `ANDROID_KEY_PASSWORD` | رمز کلید (`keypass`) |

### گام ۴: اجرای Workflow و دریافت APK
- با هر `push` یا `pull_request` روی شاخه `main` (یا اجرای دستی از تب **Actions → Run workflow**)، فایل `.github/workflows/build-release-apk.yml` اجرا می‌شود.
- پس از پایان موفق، در صفحه اجرای Workflow بخش **Artifacts** می‌توانید فایل APK را دریافت کنید:
  - `CivilLedgerAI-debug-v...` (همیشه حتی پیش از تنظیم Secrets تولید می‌شود)
  - `CivilLedgerAI-release-signed-v...` (فقط زمانی تولید می‌شود که هر ۴ Secret تنظیم شده باشند؛ خروجی امضانشده هرگز به‌عنوان نسخه نهایی معرفی نمی‌شود)

### گام ۵: ایجاد GitHub Release با تگ نسخه (مثلاً `v1.0.0`)
پس از تنظیم ۴ Secret امضا:
```bash
git tag v1.0.0
git push origin v1.0.0
```
Workflow به‌صورت خودکار نسخه را از تگ استخراج کرده، تست‌ها را اجرا می‌کند، APK Release امضاشده را می‌سازد و در بخش **Releases** مخزن پیوست می‌کند.

---

## ساختار کلی مخزن

```text
.
├── .github/workflows/
│   └── build-release-apk.yml   # اتوماسیون CI/CD ساخت، تست، امضا و Release
├── android/                    # پروژه بومی اندروید (Kotlin / Compose / Room / API 29+)
│   ├── app/
│   │   ├── build.gradle.kts    # minSdk = 29 و پیکربندی امن امضای Release
│   │   └── src/
│   │       ├── main/
│   │       │   ├── AndroidManifest.xml
│   │       │   └── java/com/omidsa596/civilledger/
│   │       │       ├── MainActivity.kt
│   │       │       ├── data/local/Entities.kt
│   │       │       ├── data/local/CivilLedgerDatabase.kt
│   │       │       ├── domain/AccountingEngine.kt
│   │       │       ├── domain/MoneyUtils.kt
│   │       │       ├── domain/JalaliCalendar.kt
│   │       │       └── ui/theme/Theme.kt
│   │       └── test/java/com/omidsa596/civilledger/AccountingEngineTest.kt
│   ├── build.gradle.kts
│   ├── settings.gradle.kts
│   ├── gradle.properties
│   ├── gradlew
│   ├── gradlew.bat
│   └── gradle/wrapper/gradle-wrapper.properties
├── src/                        # رابط وب تعاملی کامل فارسی (React + TypeScript + Tailwind)
├── server.ts                   # Backend امن Gemini AI برای رسیدخوان هوشمند
└── README.md
```

---

## وضعیت قابلیت‌های پیاده‌سازی‌شده و باقی‌مانده

| قابلیت | وضعیت در پیش‌نمایش تعاملی وب | وضعیت در سورس بومی اندروید (`/android`) |
| --- | --- | --- |
| حسابداری دوطرفه تراز، غیرقابل حذف و سند برگشت | ✅ پیاده‌سازی و تست‌شده | ✅ هسته و تست‌های واحد پیاده‌سازی‌شده |
| کدینگ حساب‌ها، تراز آزمایشی، ترازنامه و Audit Log | ✅ پیاده‌سازی‌شده | ✅ اسکیما و مدل Room کامل |
| پروژه‌ها، مراحل، قراردادها، صورت‌وضعیت و سپرده ۱۰٪ | ✅ پیاده‌سازی‌شده | ✅ Entity و منطق دامنه کامل |
| اکیپ‌های متری، علی‌الحساب بدون دوباره‌شماری و روزمزد | ✅ پیاده‌سازی‌شده | ✅ Entity و منطق دامنه کامل |
| شرکا، حساب جاری، سرمایه ابزار و انتقال بین‌بانکی خنثی | ✅ پیاده‌سازی‌شده | ✅ Entity و منطق دامنه کامل |
| رسیدخوان هوشمند Gemini AI با توضیح صوتی و هشدار تکرار | ✅ فعال از طریق `/api/scan-receipt` | ⏳ نیازمند اتصال به Backend امن شما |
| خروجی واقعی Excel (XLSX) و PDF چاپی A4 راست‌چین | ✅ فعال | ⏳ در مرحله بعدی UI اندروید |
| GitHub Actions و امضای امن APK با ۴ Secret | — | ✅ پیاده‌سازی‌شده و آماده اجرا روی GitHub |
| تست روی Emulator/دستگاه واقعی Android 10 (API 29) | — | ⏳ نیازمند اجرا در Android Studio یا دستگاه واقعی |

---

## نکات سازگاری Android 10 (API 29)
- مجوزهای ذخیره‌سازی فقط برای `maxSdkVersion="28"` محدود شده‌اند و در Android 10 به بالا از Scoped Storage / Photo Picker استفاده می‌شود.
- مجوز اعلان (`POST_NOTIFICATIONS`) فقط برای Android 13+ (API 33+) درخواست می‌شود.
- در تمام محاسبات مالی از نوع داده `Long` (عدد صحیح ریال) استفاده می‌شود و از `Float`/`Double` پرهیز شده است.

**توسعه‌دهنده:** `Omidsa596`
