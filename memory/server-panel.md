# سرور و پنل مدیریت

- VDS `87.248.156.41`؛ nginx + PHP 8.1 FPM + MariaDB 10.6؛ پوشه `/var/www/ava-player` (بدون وردپرس).
- API عمومی: `https://ava.signalmajazi.ir` — `GET /api/config` (تنظیمات عمومی: فروشگاه فعال، شناسه و کلید عمومی مایکت/بازار، پلن‌ها، حداقل نسخه، پیام همگانی، پشتیبانی) و `/api/health`. کلیدها/توکن‌های محرمانه هرگز از این مسیر برنمی‌گردند.
- پنل: `https://panelava.signalmajazi.ir` — ورود با کاربر `hadinet`؛ گروه‌های تنظیمات: فروشگاه و پرداخت (مایکت/بازار)، پیامک ippanel، میزبان دانلود FTP، SSL و دامنه، پلن‌های اشتراک، برنامه/پشتیبانی و تغییر رمز.
- دیتابیس `ava_player` (کاربر `ava_app`)؛ جدول `settings` (کلید/مقدار) و `admins`. فایل `config.php` فقط روی سرور است.
- مقداردهی اولیه: کلید عمومی مایکت، محصول `avapro` و توکن اختصاصی مایکت ذخیره شده‌اند؛ فروشگاه فعال فعلاً `none` و مایکت/بازار غیرفعال‌اند.
- DNS: دامنه‌ها روی آروان‌کلاد (A به `185.143.233.235`/`185.143.234.235`) و پروکسی HTTP به مبدأ `87.248.156.41` می‌رسد؛ `ava` ریشه HTML وضعیت و `/api/config` و `panelava` پنل ۲۰۰ می‌دهند.
- HTTPS روی لبهٔ آروان با handshake failure رد می‌شود چون گواهی SSL دامنه‌ها در پنل آروان فعال نشده؛ باید در آروان‌کلاد برای هر دو ساب‌دامین SSL (Let's Encrypt) فعال شود. روی مبدأ nginx حالا پورت ۴۴۳ با گواهی self-signed هم گوش می‌دهد تا اگر پروتکل مبدأ HTTPS باشد وصل شود.
- تمیزکاری: وردپرس/بکاپ‌ها/فایل‌های قدیمی سرور (از جمله `wordpress.tar.gz`، `debs.tgz` و بکاپ قدیمی پنل) حذف شدند. پیامک را خود کاربر فعال می‌کند.
- API حساب: `/api/auth/request-code`, `/api/auth/verify-code`, `/api/auth/logout`, `/api/me`, `/api/me/update`, `/api/me/delete`, `/api/plans`, `/api/subscription/history`, `/api/subscription/redeem`, `/api/subscription/verify`؛ جدول‌های `users`, `sessions`, `otp_codes`, `subscriptions`, `purchases`, `redeem_codes` (فایل `server/ava-player/schema.sql`).
- آپلود FTP و تأیید رسید خرید: مسیر `/api/subscription/verify` آماده است ولی SDK پرداخت داخل برنامه و استور هنوز فعال نیستند؛ برنامه با https به `ava.signalmajazi.ir` وصل می‌شود؛ تا فعال‌شدن SSL در آروان، HTTPS خطای دست‌دادن TLS می‌دهد.
