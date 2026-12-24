# سرور و پنل مدیریت

- VDS `87.248.156.41`؛ nginx + PHP 8.1 FPM + MariaDB 10.6؛ پوشه `/var/www/ava-player` (بدون وردپرس).
- API عمومی: `https://ava.signalmajazi.ir` — `GET /api/config` (تنظیمات عمومی: فروشگاه فعال، شناسه و کلید عمومی مایکت/بازار، پلن‌ها، حداقل نسخه، پیام همگانی، پشتیبانی) و `/api/health`. کلیدها/توکن‌های محرمانه هرگز از این مسیر برنمی‌گردند.
- پنل: `https://panelava.signalmajazi.ir` — ورود با کاربر `hadinet`؛ گروه‌های تنظیمات: فروشگاه و پرداخت (مایکت/بازار)، پیامک ippanel، میزبان دانلود FTP، SSL و دامنه، پلن‌های اشتراک، برنامه/پشتیبانی و تغییر رمز.
- دیتابیس `ava_player` (کاربر `ava_app`)؛ جدول `settings` (کلید/مقدار) و `admins`. فایل `config.php` فقط روی سرور است.
- مقداردهی اولیه: کلید عمومی مایکت، محصول `avapro` و توکن اختصاصی مایکت ذخیره شده‌اند؛ فروشگاه فعال فعلاً `none` و مایکت/بازار غیرفعال‌اند.
- DNS: دامنه‌ها روی آروان‌کلاد (A به `185.143.233.235`/`185.143.234.235`) و پروکسی HTTP/HTTPS به مبدأ `87.248.156.41` می‌رسد؛ `ava` ریشه HTML وضعیت و `/api/config` و `panelava` پنل ۲۰۰ می‌دهند.
- HTTPS روی لبهٔ آروان فعال است و گواهی `*.signalmajazi.ir` (Let's Encrypt) از ۲۴ دسامبر ۲۰۲۶ صادر شده؛ هر دو دامنه روی HTTPS کد ۲۰۰ می‌دهند و ورود پنل تست و تأیید شد.
- رمز مدیر `hadinet` در ۲۴ دسامبر ۲۰۲۶ به رمز داده‌شده توسط کاربر تغییر کرد (هش password_hash، در چت/حافظه ذخیره نمی‌شود).
- تمیزکاری: وردپرس/بکاپ‌ها/فایل‌های قدیمی سرور (از جمله `wordpress.tar.gz`، `debs.tgz` و بکاپ قدیمی پنل) حذف شدند. پیامک را خود کاربر فعال می‌کند.
- API حساب: `/api/auth/request-code`, `/api/auth/verify-code`, `/api/auth/logout`, `/api/me`, `/api/me/update`, `/api/me/delete`, `/api/plans`, `/api/subscription/history`, `/api/subscription/redeem`, `/api/subscription/verify`؛ جدول‌های `users`, `sessions`, `otp_codes`, `subscriptions`, `purchases`, `redeem_codes` (فایل `server/ava-player/schema.sql`).
- آپلود FTP و تأیید رسید خرید: مسیر `/api/subscription/verify` آماده است ولی SDK پرداخت داخل برنامه و استور هنوز فعال نیستند؛ برنامه با https به `ava.signalmajazi.ir` وصل می‌شود و HTTPS آروان اکنون برقرار است.

## ۲۴ دسامبر ۲۰۲۶ — پنل تازه و امن‌سازی
- API پشت هدر `X-Ava-Client` (هم در nginx و هم PHP) پنهان شد؛ بدون هدر پاسخ ۴۰۴ ساده است. کلید فقط در `config.php` سرور (`AVA_CLIENT_KEY`) و به‌صورت مبهم در برنامهٔ ۲٫۲۳٫۰ است.
- `public/index.php` و `admin/index.php` از `common.php` مشترک استفاده می‌کنند (توابع DB، تنظیمات، آمار و پیامک).
- پیامک: ارسال با API جدید آیپنل Edge (`POST https://edge.ippanel.com/v1/api/send`، هدر `Authorization`، بدنهٔ pattern با `from_number` و `params`)؛ `sms_enabled()` بر اساس کامل‌بودن اطلاعات و نبود `sms_disabled=1` محاسبه می‌شود، نه چک‌باکس قدیمی. `sms_otp_param` پیش‌فرض `code`؛ دکمهٔ «بررسی الگو» و «ارسال آزمایشی» و جدول `sms_log`.
- جدول‌های جدید: `devices` (هر نصب با UUID تصادفی، برند/مدل/اندروید/نسخه/آخرین استفاده)، `stats_daily` (app_open/install/config_request/otp_request/login/purchase)، `sms_log`، `admin_login_log`، `api_rate`.
- endpoint جدید `POST /api/app/track` برای ثبت نصب/اجرا؛ در برنامه `DeviceTracker` در `NavaApp.onCreate` صدا زده می‌شود و `X-Ava-Device` هم در `/api/me` دستگاه را به کاربر وصل می‌کند.
- پنل با تم سفید و صفحه‌های داشبورد (کارت آمار + نمودار ۱۴ روزه)، نصب‌ها/دستگاه‌ها، کاربران، اشتراک‌ها، خریدها، کدهای فعال‌سازی، پیامک و ورود، تنظیمات و امنیت (تغییر رمز، لاگ ورود، قفل ۶ تلاش ناموفق در ۱۵ دقیقه، نشست ۸ ساعته، CSRF اجباری روی همهٔ اکشن‌ها).
- `/api/config` کلیدهای عمومی فروشگاه‌ها را برنمی‌گرداند؛ فقط `active_store` و فلگ‌های `enabled`.
- nginx: `server_tokens off`، محدودیت نرخ `ava_api`/`ava_panel`، بلاک مسیرهای اسکنر روی پنل، اجبار HTTPS.
