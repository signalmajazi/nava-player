# بیلد و انتشار

- اپ اندروید نیتیو: Kotlin + Jetpack Compose + Media3/ExoPlayer، بسته `ir.nava.player`، minSdk 26، targetSdk 35.
- بیلد فقط روی GitHub Actions (`main`)؛ کانتینر محلی بیلد سنگین نمی‌گیرد.
- نسخه فعلی در `app/build.gradle.kts` (آخرین: 2.30.0 / versionCode 53).
- نام نمایشی از ۲٫۱۸٫۰: «آوا پلیر / AVA Player»؛ آیکون‌ها از `tools/make-icons.py <source.png>` ساخته می‌شوند (لایه‌های تطبیقی، گرد، تک‌رنگ و آیکون ۵۱۲ فروشگاه).
- امضا با کلید ثابت در `signing/nava-release.p12` و `keystore.properties` تا نسخه‌ها روی هم نصب شوند.
- Release با تگ `latest` و فقط `ava.apk` (دارایی‌های با نام دیگر مثل `nava-player.apk` خودکار از Release حذف می‌شوند)؛ لینک مستقیم:
  https://github.com/signalmajazi/nava-player/releases/download/latest/ava.apk
- APK در فضای پروژه/سرور ذخیره نمی‌شود؛ فقط لینک دانلود داده می‌شود.
- ورک‌فلو آرتیفکت‌ها و اجراهای قدیمی را پاک می‌کند تا فقط آخرین بیلد بماند.
- خطای کامپایل از annotations چک‌ران خوانده می‌شود (لاگ Actions دسترسی ادمین می‌خواهد).
- Media3 1.5.1: `MediaLibrarySession` و `LibraryParams` کلاس تودرتوی `MediaLibraryService` هستند (`androidx.media3.session.MediaLibraryService.MediaLibrarySession` / `.LibraryParams`).
- مخزن گیت‌هاب `signalmajazi/nava-player` است (لینک `hadinet1400` به آن ریدایرکت می‌شود).
- هشدار امنیتی: `keystore.properties` و `signing/nava-release.p12` در مخزن عمومی و تاریخچهٔ گیت هستند (از commit 61e1ed2)؛ `allowBackup=true` و بکاپ همهٔ SharedPreferences (شامل کلید AI)؛ `usesCleartextTraffic=true` (برای DLNA/لینک‌ها)؛ release بدون R8/minify.

- Media3 1.5.1: `SonicAudioProcessor.setPitch` مقدار برنمی‌گرداند؛ `Composition.Builder` متد `addSequence` ندارد و باید لیست sequenceها به سازنده داده شود. افکت‌های `Contrast` و `RgbAdjustment` در 1.5.1 موجودند.

- نسخه ۲٫۲۴٫۰ (versionCode 47): پلن‌های پویا از پنل، هدیهٔ خوش‌آمد قابل تنظیم (۲۴ ساعت/روز یا هر مقدار) با پنجرهٔ تبریک (متن/عکس/لینک)، ارسال آهنگ/فیلم با کد شش‌رقمی به صندوق دوست، اتاق پخش همگام برای آهنگ و فیلم، صفحهٔ «آوای من» بازنویسی‌شده با بنر و شمارش معکوس اشتراک و کارت‌های پلن.

- نسخه ۲٫۲۶٫۰ (versionCode 49): کد شش‌رقمی خودکار بعد از آپلود، آپلود جریانی با پیشرفت زنده و لغو، پلیر متصل بالای «ارسال به دوست» و «پخش همگام»، فقط رسانهٔ کتابخانهٔ آوا (رد عکس در سرور)، اتاق هم‌گام با پیوستن مهمان بدون حساب از طریق کد، «آوای من» با منوی کناری و مزایای اشتراک، گروه تنظیمات «دوستان و اتاق».

- نسخه ۲٫۲۷٫۰ (versionCode 50): صف چندآهنگهٔ اتاق هم‌گام (`sync_queue` و `/api/sync/queue`)، آپلود چندبخشی قابل ادامه در «ارسال به دوست»، کارت آپلود در بالای صفحه و پخش در حین آپلود، تم هماهنگ پنل/«آوای من»، بخش «میزبان دانلود» پنل با تست اتصال و آپلود واقعی، و انتقال رسانه به میزبان دانلود فقط وقتی لینک عمومی تأیید شود (`public_url` در `media_items`).

- نسخه ۲٫۲۸٫۰ (versionCode 51): حذف حساب/ارسال/اتاق/هدیه از برنامه (پنل و سرور حفظ شد)، صفحهٔ حمایت از پنل، کد تپسل/ادیوری با پیش‌فرض خاموش (`ir.nava.player.ads`)، نام گروه‌های تنظیمات کامل‌تر. بدون وابستگی تازه در Gradle؛ وابستگی SDK تبلیغات فقط کامنت است.

- نسخه ۲٫۲۹٫۰ (versionCode 52): کاور دایره‌ای در سبک‌های دی‌جی/حلقه، دکمهٔ کشویی «کنترل‌ها» با چهار چراغ وضعیت، سبک‌های «نور رنگی» و «حلقهٔ نور»، ذخیرهٔ محلی تگ پیش از نوشتن روی فایل، سرعت‌های ۰٫۶/۰٫۸/۱٫۲، تایمر خواب ۹۰/۱۲۰ دقیقه و جست‌وجوی تنظیمات.

- نسخه ۲٫۳۰٫۰ (versionCode 53): پوشه‌های خروجی و نام‌های نمایشی «نوا» → «آوا» (`Music/Ava`، `Movies/Ava`، `Pictures/Ava`؛ User-Agent هم `AvaPlayer`)؛ در پلیر آهنگ ردیف چراغ‌ها و برچسب‌های سرعت/خواب/اکولایزر/صف فقط با بسته بودن «کنترل‌ها» نشان داده می‌شود؛ بهینه‌سازی پخش: موقعیت پخش دیگر کل PlayerScreen و NavaRoot را recompose نمی‌کند (rememberPlaybackPositionState + lambda، خواندن در draw)، سطح صدا در کاور/لایت‌های دی‌جی و هاله با rememberSmoothedEnergy بدون recompose، میله‌های NowPlayingBars با graphicsLayer scaleY، کلید برای آیتم‌های صف و تاریخچه/علاقه‌مندی.
