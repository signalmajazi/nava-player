# سرور و پنل مدیریت

- VDS `87.248.156.41`؛ nginx + PHP 8.1 FPM + MariaDB 10.6؛ پوشه `/var/www/ava-player` (بدون وردپرس).
- API عمومی: `https://ava.signalmajazi.ir` — `GET /api/config` (تنظیمات عمومی: فروشگاه فعال، شناسه و کلید عمومی مایکت/بازار، پلن‌ها، حداقل نسخه، پیام همگانی، پشتیبانی) و `/api/health`. کلیدها/توکن‌های محرمانه هرگز از این مسیر برنمی‌گردند.
- پنل: `https://panelava.signalmajazi.ir` — ورود با کاربر `hadinet`؛ گروه‌های تنظیمات: فروشگاه و پرداخت (مایکت/بازار)، پیامک ippanel، میزبان دانلود FTP، SSL و دامنه، پلن‌های اشتراک، برنامه/پشتیبانی و تغییر رمز.
- دیتابیس `ava_player` (کاربر `ava_app`)؛ جدول `settings` (کلید/مقدار) و `admins`؛ جدول‌های تازه ۲٫۲۴٫۰: `plans`، `user_gifts`، `media`، `share_codes`، `inbox`، `sync_rooms`، `sync_state`، `sync_members` (schema.sql). فایل `config.php` فقط روی سرور است.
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

## ۲۵ دسامبر ۲۰۲۶ — پلن‌ها، هدیه، رسانه و پخش همگام
- پنل: صفحه‌های تازهٔ «پلن‌ها» (ساخت/ویرایش/حذف/فعال‌خاموش، قیمت، روز، توضیح، برچسب، ویژگی‌ها، شناسهٔ محصول مایکت/بازار، حجم هر فایل، حجم ماهانه، تعداد دستگاه، سهمیهٔ هوش مصنوعی، شامل هدیه)، «هدیه» (فعال/غیرفعال، مقدار و واحد ساعت/روز، شرط تعلق: کاربر جدید/بدون اشتراک/همه، پنجرهٔ تبریک با عنوان/متن/لینک/برچسب لینک/عکس، فهرست هدیه‌گیرندگان و حذف) و «رسانه» (آپلودها، کدهای ارسال، اتاق‌های همگام، حذف). تنظیمات محدودیت‌ها: `upload_requires_sub`، `sync_enabled`، `share_code_minutes`، `default_max_upload_mb`، `default_monthly_upload_mb`، `default_max_devices`، `default_ai_quota`.
- `/api/config` تازه: `plans` (پلن‌های فعال)، `gift` (پیکربندی عمومی هدیه)، `media` (آپلود/ارسال/همگام و اعتبار کد).
- API تازه: `GET /api/media/mine` (رسانه‌های خودم + سهمیه)، `POST /api/media/send` (کد ۶ رقمی)، `POST /api/media/redeem` (دریافت به صندوق)، `GET /api/inbox`، `POST /api/inbox/delete`، `POST /api/media/upload` (چندبخشی، بررسی حجم هر فایل و سهمیهٔ ماهانه و اشتراک)، `POST /api/sync/create|join|state|update|leave|close` (اتاق همگام REST با long-poll؛ میزبان کنترل پخش دارد، عضوها موقعیت را دنبال می‌کنند)، `POST /api/gift/seen`.
- API تازه ۲٫۲۵٫۰: `GET /api/sync/mine` فهرست اتاق‌های همگام کاربر (ساخته‌شده یا عضوشده) را با کد و وضعیت برمی‌گرداند؛ در نسخهٔ ۲٫۲۵٫۰ روی سرور دیپلوی شد.
- هدیهٔ خوش‌آمد هنگام اولین ورود/ثبت‌نام خودکار اعطا می‌شود (`try_grant_gift`، جدول `user_gifts`) و پنجرهٔ تبریکش یک‌بار نشان داده می‌شود؛ `subscription_state` حالا `hours_left`/`seconds_left` و `limits` را هم برمی‌گرداند.
- nginx/PHP: سقف آپلود ۱۱۰ مگابایت؛ `location /media/` به `/var/www/ava-player/media/` alias است و فایل‌ها با توکن تصادفی ۳۲ رقمی (`/media/<token>.<ext>`) مستقیم سرو می‌شوند (قابل حدس نیست، `autoindex off`). فایل‌های `common.php`، `public/index.php`، `admin/index.php` و `schema.sql` در مخزن `server/ava-player/` به‌روزند.

## ۲۶ دسامبر ۲۰۲۶ — کد خودکار، مهمان اتاق، رد عکس
- `POST /api/media/upload` بعد از ذخیره خودش کد شش‌رقمی می‌سازد و در `share` برمی‌گرداند (`create_media_share`)؛ `POST /api/media/send` هم از همان تابع استفاده می‌کند.
- آپلود فقط آهنگ/فیلم: `media_upload_kind` پسوند و MIME را بررسی می‌کند و `image/*` (چه در فیلد `mime` چه `mime_content_type` فایل واقعی) با کد ۴۱۵ `invalid_type` رد می‌شود.
- اتاق هم‌گام مهمان: ستون‌های تازهٔ `sync_members.guest_key` و `user_id DEFAULT 0` و تغییر کلید اصلی به `(room_id, user_id, guest_key)` — نیاز به مهاجرت روی دیتابیس زنده دارد:
  `ALTER TABLE sync_members DROP PRIMARY KEY, MODIFY user_id INT UNSIGNED NOT NULL DEFAULT 0, ADD COLUMN guest_key VARCHAR(48) NOT NULL DEFAULT '', ADD PRIMARY KEY (room_id, user_id, guest_key);`
- `POST /api/sync/join`، `GET /api/sync/state`، `POST /api/sync/leave|close` با هدر Authorization اختیاری + `guest_key` (۱۶ تا ۴۸ کاراکتر A-Za-z0-9_-) کار می‌کنند؛ مهمان‌ها `is_host=false` دارند و فقط گوش می‌دهند. `sync_state_for` حالا `is_guest` و `is_me` را هم برمی‌گرداند.
- به‌روزرسانی `public/index.php` و `schema.sql` روی سرور پس از این نسخه لازم است.
- میزبان دانلود FTP (۲۷ دسامبر): تنظیمات `ftp_enabled`، `ftp_host`، `ftp_port`، `ftp_user`، `ftp_pass`، `ftp_base_path` پیش‌فرض `/www/ava`، `dl_public_url` (`https://dl.netgozar.top/ava`). `ftp_config()` هر `www.` را از هاست لینک و هر `/www` را از مسیر لینک عمومی حذف می‌کند؛ لینک دانلود هرگز `www` ندارد.
- `ftp_open()` اتصال/ورود/ورود به مسیر (و ساختش در صورت نبود)؛ `ftp_test()` تست اتصال یا آپلود واقعی ۷۵۶ کیلوبایتی + بررسی HTTP لینک عمومی + پاک‌سازی (حذف روی هاست دانلود پیش‌فرض بسته است؛ در پنل هاست باید باز شود). نتیجه در `ftp_last_result` ذخیره می‌شود.
- `ftp_public_ready()` فقط وقتی درست است که آخرین تست `ok` و `public_ok=true` داشته باشد؛ در این حالت `media_ftp_store()` فایل رسانه را به مسیر پایه FTP می‌فرستد و `media_items.public_url` لینک `dl.…/ava/<token>.<ext>` را نگه می‌دارد؛ در غیر این صورت لینک `/media/` سرور خودمان برمی‌گردد.
- وضعیت زندهٔ DL: `dl.netgozar.top` و `s300.movieq.top` به `79.127.127.59` (nl29/hostdl dl35) می‌روند و گواهی SSL هر دو را دارد، FTP در `/www/ava` آپلود می‌کند، ولی درخواست‌های HTTP آن‌جا با 404 پیش‌فرض nginx پاسخ می‌گیرند (حتی `index.html` در ریشه/`www`/`www/ava` و مسیرهای احتمالی public_html/httpdocs/domains). یعنی وب‌سرور هاست هنوز فایل‌های این حساب را سرو نمی‌کند؛ باید در پنل هاست دی‌ال/تیکت بررسی شود. تست‌های عمیق‌تر ۲۵ دسامبر: همهٔ پسوندها (mp3/mp4/jpg/zip/apk/bin/pdf/php/html…)، مسیرهای `/ava/...`، `/www/ava/...`، `/public_html`، `/httpdocs`، `/domains/...`، `/dl.netgozar.top/...`، پوشه‌های تودرتو و `php` آزمایشی هم 404 دادند؛ در مقابل هاست‌های دانلود دیگر روی همان سرور (مثل `dl.mp3index.ir`) فایل‌ها در `https://<دامنه>/<مسیر داخل www>/...` بی‌درنگ سرو می‌شوند. پس دی‌ان‌اس/گواهی درست است ولی vhost دامنه به پوشهٔ `www/ava` این حساب FTP وصل نیست؛ رفع فقط از پنل/تیکت هاست‌دی‌ال (وصل‌کردن دامنه به سرویس یا تنظیم روت وب به `www/ava`؛ باز کردن Delete هم لازم است تا فایل‌های آزمایشی پاک شوند).
- جدول `media_items` ستون `public_url VARCHAR(255) NOT NULL DEFAULT ''` گرفت (مهاجرت در ۲۷ دسامبر روی دیتابیس زنده اعمال شد).

## ۲۵ دسامبر ۲۰۲۶ — صفحهٔ حمایت و تبلیغات در پنل
- گروه تنظیمات تازهٔ `donate` («صفحهٔ حمایت (دونیت)»): `donate_enabled`، `donate_title`، `donate_text`، `donate_button`، `donate_link`. گروه تازهٔ `ads` («تبلیغات (تپسل و ادیوری)»): `ads_enabled` (پیش‌فرض ۰)، `ads_provider` (`none`/`tapsell`/`adivery`)، `tapsell_app_id`، `tapsell_banner_zone`، `tapsell_interstitial_zone`، `adivery_app_id`، `adivery_banner_zone`، `adivery_interstitial_zone`. هر دو در `NAV_SETTINGS` پنل هستند و با همان فرم عمومی `save` ذخیره می‌شوند.
- `/api/config` تازه: `donate` (`enabled`, `title`, `text`, `button`, `link`) و `ads` (`enabled`, `provider`, `tapsell{app_id,banner_zone,interstitial_zone}`, `adivery{app_id,banner_zone,interstitial_zone}`)؛ هر دو پیش‌فرض خاموش/خالی. `public/index.php` و `admin/index.php` روی سرور دیپلوی و با `php -l` و فراخوانی واقعی `/api/config` تأیید شدند (بکاپ‌های `*.bak228`).
- بخش‌های حساب کاربری (پلن‌ها، هدیه، رسانه، اتاق هم‌گام، کد ارسال، کاربران، اشتراک‌ها، نصب‌ها) در سرور و پنل دست‌نخورده مانده‌اند؛ فقط برنامه دیگر آن‌ها را نشان نمی‌دهد.
