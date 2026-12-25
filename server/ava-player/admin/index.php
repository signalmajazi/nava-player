<?php
// AVA Player admin panel — https://panelava.signalmajazi.ir
declare(strict_types=1);

require __DIR__ . '/../config.php';
require __DIR__ . '/../common.php';

session_name('ava_admin');
session_set_cookie_params([
    'httponly' => true,
    'samesite' => 'Strict',
    'secure' => !empty($_SERVER['HTTPS']),
    'path' => '/',
]);
session_start();
header('X-Frame-Options: DENY');
header('X-Content-Type-Options: nosniff');
header('Referrer-Policy: no-referrer');
header('Cache-Control: no-store, max-age=0');
header("Content-Security-Policy: default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'; base-uri 'self'");

function h(?string $s): string {
    return htmlspecialchars((string)$s, ENT_QUOTES, 'UTF-8');
}

function csrf(): string {
    if (empty($_SESSION['csrf'])) $_SESSION['csrf'] = bin2hex(random_bytes(24));
    return $_SESSION['csrf'];
}

function check_csrf(): void {
    if (empty($_SESSION['admin']) || !hash_equals($_SESSION['csrf'] ?? '', (string)($_POST['csrf'] ?? ''))) {
        http_response_code(400);
        exit('نشست منقضی شده است؛ صفحه را دوباره باز کنید.');
    }
}

function flash(string $msg, bool $err = false): void {
    if ($err) $_SESSION['flash_error'] = $msg;
    else $_SESSION['flash'] = $msg;
}

function admin_ip(): string {
    $xff = $_SERVER['HTTP_X_FORWARDED_FOR'] ?? '';
    if (is_string($xff) && $xff !== '') {
        $first = trim(explode(',', $xff)[0]);
        if (filter_var($first, FILTER_VALIDATE_IP)) return $first;
    }
    $ip = $_SERVER['REMOTE_ADDR'] ?? '0.0.0.0';
    return filter_var($ip, FILTER_VALIDATE_IP) ? $ip : '0.0.0.0';
}

function log_admin_login(string $user, bool $ok): void {
    try {
        db()->prepare(
            'INSERT INTO admin_login_log (username, ip, user_agent, success, created_at) VALUES (?, ?, ?, ?, NOW())'
        )->execute([
            mb_substr($user, 0, 64),
            admin_ip(),
            mb_substr((string)($_SERVER['HTTP_USER_AGENT'] ?? ''), 0, 250),
            $ok ? 1 : 0,
        ]);
    } catch (Throwable $e) {
        error_log('ava admin log: ' . $e->getMessage());
    }
}

function make_redeem_code(): string {
    $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    $pick = static function (int $n) use ($alphabet): string {
        $out = '';
        for ($i = 0; $i < $n; $i++) {
            $out .= $alphabet[random_int(0, strlen($alphabet) - 1)];
        }
        return $out;
    };
    return 'AVA-' . $pick(4) . '-' . $pick(4);
}

const GROUPS = [
    'store' => [
        'title' => 'فروشگاه و پرداخت',
        'fields' => [
            ['name' => 'active_store', 'label' => 'فروشگاه فعال نسخهٔ پرداخت', 'type' => 'select',
                'options' => ['none' => 'غیرفعال', 'myket' => 'مایکت', 'bazaar' => 'بازار'], 'default' => 'none',
                'hint' => 'وقتی «غیرفعال» باشد خرید درون‌برنامه‌ای در برنامه بسته است.'],
            ['name' => 'myket_enabled', 'label' => 'مایکت فعال', 'type' => 'bool'],
            ['name' => 'myket_product_id', 'label' => 'شناسه محصول مایکت', 'type' => 'text', 'default' => 'avapro'],
            ['name' => 'myket_public_key', 'label' => 'کلید عمومی RSA مایکت', 'type' => 'textarea'],
            ['name' => 'myket_refresh_token', 'label' => 'توکن اختصاصی مایکت (فقط سرور)', 'type' => 'textarea'],
            ['name' => 'bazaar_enabled', 'label' => 'بازار فعال', 'type' => 'bool'],
            ['name' => 'bazaar_public_key', 'label' => 'کلید عمومی RSA بازار', 'type' => 'textarea'],
            ['name' => 'bazaar_products_json', 'label' => 'محصولات بازار (JSON: یک‌هفته، یک‌ماه، سه‌ماه، شش‌ماه، یک‌سال)', 'type' => 'textarea'],
        ],
    ],
    'sms' => [
        'title' => 'پیامک (ippanel)',
        'fields' => [
            ['name' => 'sms_api_key', 'label' => 'کلید API پیامک', 'type' => 'textarea', 'ltr' => true,
                'hint' => 'از پنل آیپنل ← بخش برنامه‌نویسان ← کلیدهای دسترسی ساخته می‌شود.'],
            ['name' => 'sms_sender', 'label' => 'شماره خط فرستنده', 'type' => 'text', 'placeholder' => '3000505'],
            ['name' => 'sms_otp_pattern', 'label' => 'کد الگوی کد تأیید', 'type' => 'text', 'ltr' => true],
            ['name' => 'sms_otp_param', 'label' => 'نام متغیر داخل الگو', 'type' => 'text', 'default' => 'code', 'ltr' => true,
                'hint' => 'اگر در متن الگو متغیر %code% است، همین code بماند. با دکمهٔ «بررسی الگو» خودکار تشخیص داده می‌شود.'],
            ['name' => 'sms_notice_pattern', 'label' => 'کد الگوی اطلاع‌رسانی اشتراک', 'type' => 'text', 'ltr' => true],
            ['name' => 'sms_disabled', 'label' => 'ارسال پیامک موقتاً خاموش باشد', 'type' => 'bool'],
            ['name' => 'otp_test_code', 'label' => 'کد آزمایشی ورود', 'type' => 'text', 'ltr' => true,
                'hint' => 'اگر پر باشد، به‌جای پیامک همین کد پذیرفته می‌شود (برای تست). برای استفادهٔ واقعی خالی بگذارید.'],
        ],
    ],
    'ftp' => [
        'title' => 'میزبان دانلود (FTP)',
        'fields' => [
            ['name' => 'ftp_enabled', 'label' => 'آپلود FTP فعال', 'type' => 'bool'],
            ['name' => 'ftp_host', 'label' => 'هاست FTP', 'type' => 'text', 'default' => 'hostdl.co'],
            ['name' => 'ftp_port', 'label' => 'پورت FTP', 'type' => 'text', 'default' => '21'],
            ['name' => 'ftp_user', 'label' => 'نام کاربری FTP', 'type' => 'text', 'default' => 'hadinet'],
            ['name' => 'ftp_pass', 'label' => 'رمز FTP', 'type' => 'textarea', 'ltr' => true],
            ['name' => 'ftp_base_path', 'label' => 'مسیر پایه در هاست', 'type' => 'text', 'default' => '/www/ava'],
            ['name' => 'dl_public_url', 'label' => 'آدرس عمومی دانلود', 'type' => 'text', 'default' => 'https://dl.netgozar.top/ava'],
        ],
    ],
    'ssl' => [
        'title' => 'SSL و دامنه',
        'fields' => [
            ['name' => 'ssl_enabled', 'label' => 'SSL فعال', 'type' => 'bool'],
            ['name' => 'ssl_email', 'label' => 'ایمیل Let’s Encrypt', 'type' => 'text'],
            ['name' => 'ssl_domains', 'label' => 'دامنه‌ها (هر خط یکی)', 'type' => 'textarea'],
            ['name' => 'ssl_note', 'label' => 'یادداشت SSL', 'type' => 'text'],
        ],
    ],
    'gift' => [
        'title' => 'هدیهٔ خوش‌آمد',
        'fields' => [
            ['name' => 'gift_enabled', 'label' => 'هدیهٔ خوش‌آمد برای کاربران فعال باشد', 'type' => 'bool', 'default' => '1',
                'hint' => 'وقتی خاموش باشد هیچ هدیه‌ای داده نمی‌شود.'],
            ['name' => 'gift_amount', 'label' => 'مقدار هدیه', 'type' => 'text', 'default' => '24', 'ltr' => true,
                'placeholder' => '24'],
            ['name' => 'gift_unit', 'label' => 'واحد هدیه', 'type' => 'select',
                'options' => ['hours' => 'ساعت', 'days' => 'روز'], 'default' => 'hours'],
            ['name' => 'gift_eligibility', 'label' => 'چه کسانی هدیه بگیرند', 'type' => 'select',
                'options' => [
                    'new' => 'فقط کاربرانی که بعد از فعال‌سازی ثبت‌نام کنند',
                    'no_sub' => 'کاربران بدون اشتراک فعال (یک‌بار برای هر کاربر)',
                    'all' => 'همهٔ کاربران (یک‌بار برای هر کاربر)',
                ], 'default' => 'no_sub',
                'hint' => 'هر کاربر فقط یک‌بار هدیه می‌گیرد.'],
            ['name' => 'gift_popup_enabled', 'label' => 'پنجرهٔ تبریک بعد از دریافت هدیه نمایش داده شود', 'type' => 'bool', 'default' => '1'],
            ['name' => 'gift_popup_title', 'label' => 'عنوان پنجرهٔ تبریک', 'type' => 'text', 'default' => 'تبریک می‌گیم!'],
            ['name' => 'gift_popup_text', 'label' => 'متن پنجرهٔ تبریک', 'type' => 'textarea',
                'hint' => 'اگر خالی باشد متن خودکار بر اساس مقدار هدیه ساخته می‌شود.'],
            ['name' => 'gift_popup_image', 'label' => 'آدرس تصویر پنجرهٔ تبریک (اختیاری)', 'type' => 'text', 'ltr' => true,
                'placeholder' => 'https://...'],
            ['name' => 'gift_popup_link', 'label' => 'لینک دکمهٔ پنجرهٔ تبریک (اختیاری)', 'type' => 'text', 'ltr' => true,
                'placeholder' => 'https://...'],
            ['name' => 'gift_popup_link_label', 'label' => 'متن دکمهٔ لینک', 'type' => 'text', 'default' => 'بیشتر بدانید'],
        ],
    ],
    'limits' => [
        'title' => 'سهمیه‌ها و محدودیت‌ها',
        'fields' => [
            ['name' => 'default_max_upload_mb', 'label' => 'حداکثر حجم هر فایل ارسالی (مگابایت)', 'type' => 'text', 'default' => '100', 'ltr' => true,
                'hint' => 'سقف پیش‌فرض برای کاربران بدون پلن ویژه. هر پلن می‌تواند مقدار خودش را داشته باشد.'],
            ['name' => 'default_monthly_upload_mb', 'label' => 'سهمیهٔ ماهانهٔ ارسال رسانه (مگابایت)', 'type' => 'text', 'default' => '500', 'ltr' => true,
                'hint' => '۰ یعنی نامحدود.'],
            ['name' => 'default_max_devices', 'label' => 'حداکثر تعداد دستگاه هر حساب', 'type' => 'text', 'default' => '2', 'ltr' => true,
                'hint' => '۰ یعنی نامحدود.'],
            ['name' => 'default_ai_quota', 'label' => 'سهمیهٔ ماهانهٔ قابلیت‌های هوشمند', 'type' => 'text', 'default' => '0', 'ltr' => true],
            ['name' => 'upload_requires_sub', 'label' => 'ارسال فایل فقط برای مشترکان فعال باشد', 'type' => 'bool', 'default' => '1'],
            ['name' => 'sync_enabled', 'label' => 'پخش همگام (شنیدن و تماشای هم‌زمان) فعال باشد', 'type' => 'bool', 'default' => '1'],
            ['name' => 'share_code_minutes', 'label' => 'اعتبار کد ۶ رقمی ارسال (دقیقه)', 'type' => 'text', 'default' => '30', 'ltr' => true],
            ['name' => 'media_public_url', 'label' => 'آدرس عمومی پوشهٔ رسانه‌ها', 'type' => 'text', 'ltr' => true,
                'default' => 'https://ava.signalmajazi.ir/media',
                'hint' => 'رسانه‌های آپلودشده از این مسیر پخش می‌شوند و باید در nginx به پوشهٔ media اشاره کند.'],
        ],
    ],
    'app' => [
        'title' => 'برنامه و پشتیبانی',
        'fields' => [
            ['name' => 'app_min_version', 'label' => 'حداقل نسخهٔ مجاز (versionCode)', 'type' => 'text', 'default' => '0'],
            ['name' => 'app_update_url', 'label' => 'آدرس نسخهٔ جدید',
                'type' => 'text', 'default' => 'https://github.com/signalmajazi/nava-player/releases/download/latest/ava.apk'],
            ['name' => 'app_notice_enabled', 'label' => 'نمایش پیام همگانی', 'type' => 'bool'],
            ['name' => 'app_notice', 'label' => 'متن پیام همگانی', 'type' => 'textarea'],
            ['name' => 'support_email', 'label' => 'ایمیل پشتیبانی', 'type' => 'text'],
            ['name' => 'support_bale', 'label' => 'آیدی بله/پیام‌رسان', 'type' => 'text'],
        ],
    ],
    'donate' => [
        'title' => 'صفحهٔ حمایت (دونیت)',
        'fields' => [
            ['name' => 'donate_enabled', 'label' => 'نمایش صفحهٔ حمایت در برنامه', 'type' => 'bool',
                'hint' => 'تا وقتی خاموش باشد، ردیف «حمایت» در تنظیمات برنامه دیده نمی‌شود.'],
            ['name' => 'donate_title', 'label' => 'عنوان صفحهٔ حمایت (برچسب)', 'type' => 'text', 'default' => 'حمایت از آوا پلیر'],
            ['name' => 'donate_text', 'label' => 'متن صفحهٔ حمایت', 'type' => 'textarea',
                'default' => 'اگر آوا پلیر برایت مفید بوده، می‌توانی از ادامهٔ توسعه‌اش حمایت کنی.'],
            ['name' => 'donate_button', 'label' => 'متن دکمهٔ دونیت', 'type' => 'text', 'default' => 'حمایت می‌کنم'],
            ['name' => 'donate_link', 'label' => 'لینک دکمهٔ دونیت', 'type' => 'text', 'ltr' => true,
                'placeholder' => 'https://...',
                'hint' => 'با زدن دکمه در برنامه همین لینک باز می‌شود.'],
        ],
    ],
    'ads' => [
        'title' => 'تبلیغات (تپسل و ادیوری)',
        'fields' => [
            ['name' => 'ads_enabled', 'label' => 'نمایش تبلیغات در برنامه', 'type' => 'bool',
                'hint' => 'پیش‌فرض خاموش است؛ تا این گزینه روشن نشود هیچ تبلیغی درخواست یا نمایش داده نمی‌شود.'],
            ['name' => 'ads_provider', 'label' => 'شبکهٔ تبلیغاتی فعال', 'type' => 'select',
                'options' => ['none' => 'غیرفعال', 'tapsell' => 'تپسل', 'adivery' => 'ادیوری'], 'default' => 'none'],
            ['name' => 'tapsell_app_id', 'label' => 'شناسهٔ اپ تپسل (App ID)', 'type' => 'text', 'ltr' => true],
            ['name' => 'tapsell_banner_zone', 'label' => 'شناسهٔ جایگاه بنر تپسل (Zone ID)', 'type' => 'text', 'ltr' => true],
            ['name' => 'tapsell_interstitial_zone', 'label' => 'شناسهٔ جایگاه میان‌برنامه‌ای تپسل (Zone ID)', 'type' => 'text', 'ltr' => true],
            ['name' => 'adivery_app_id', 'label' => 'شناسهٔ اپ ادیوری (App ID)', 'type' => 'text', 'ltr' => true],
            ['name' => 'adivery_banner_zone', 'label' => 'شناسهٔ جایگاه بنر ادیوری (Zone ID)', 'type' => 'text', 'ltr' => true],
            ['name' => 'adivery_interstitial_zone', 'label' => 'شناسهٔ جایگاه میان‌برنامه‌ای ادیوری (Zone ID)', 'type' => 'text', 'ltr' => true],
        ],
    ],
];

function plan_title_map(): array {
    $map = ['custom' => 'دلخواه', 'gift' => 'هدیهٔ خوش‌آمد'];
    foreach (all_plans(false) as $p) $map[$p['id']] = $p['title'];
    return $map;
}

function plan_days_map(): array {
    $map = [];
    foreach (all_plans(false) as $p) $map[$p['id']] = (int)$p['days'];
    return $map;
}

function plan_title_of(string $id): string {
    $map = plan_title_map();
    return $map[$id] ?? $id;
}

const NAV_MAIN = [
    'dashboard' => 'داشبورد',
    'installs' => 'نصب‌ها و دستگاه‌ها',
    'users' => 'کاربران',
    'subs' => 'اشتراک‌ها',
    'purchases' => 'خریدها',
    'redeem' => 'کدهای فعال‌سازی',
    'gifts' => 'هدیهٔ کاربران',
    'media' => 'رسانه و همگام‌سازی',
    'sms' => 'پیامک و ورود',
];
const NAV_SETTINGS = [
    'plans' => 'پلن‌های اشتراک',
    'gift' => 'هدیهٔ خوش‌آمد',
    'limits' => 'سهمیه‌ها و محدودیت‌ها',
    'store' => 'فروشگاه و پرداخت',
    'app' => 'برنامه و پشتیبانی',
    'donate' => 'صفحهٔ حمایت (دونیت)',
    'ads' => 'تبلیغات (تپسل و ادیوری)',
    'ftp' => 'میزبان دانلود',
    'ssl' => 'SSL و دامنه',
    'security' => 'امنیت و رمز عبور',
];

$action = $_POST['action'] ?? null;
$error = null;

if ($action === 'login') {
    $user = trim((string)($_POST['username'] ?? ''));
    $pass = (string)($_POST['password'] ?? '');
    if (!hash_equals($_SESSION['csrf'] ?? '', (string)($_POST['csrf'] ?? ''))) {
        $error = 'نشست منقضی شده است؛ صفحه را دوباره باز کنید.';
    } else {
        $ip = admin_ip();
        $stmt = db()->prepare(
            'SELECT COUNT(*) FROM admin_login_log
             WHERE success = 0 AND created_at > DATE_SUB(NOW(), INTERVAL 15 MINUTE) AND (ip = ? OR username = ?)'
        );
        $stmt->execute([$ip, $user]);
        if ((int)$stmt->fetchColumn() >= 6) {
            $error = 'تلاش‌های ناموفق زیاد بود؛ ۱۵ دقیقه دیگر دوباره تلاش کنید.';
            log_admin_login($user, false);
        } else {
            $stmt = db()->prepare('SELECT id, password_hash FROM admins WHERE username = ?');
            $stmt->execute([$user]);
            $row = $stmt->fetch();
            if ($row && password_verify($pass, $row['password_hash'])) {
                session_regenerate_id(true);
                $_SESSION['admin'] = $user;
                $_SESSION['seen'] = time();
                unset($_SESSION['csrf']);
                log_admin_login($user, true);
                header('Location: ?g=dashboard');
                exit;
            }
            log_admin_login($user, false);
            $error = 'نام کاربری یا رمز عبور درست نیست.';
        }
    }
} elseif ($action === 'logout') {
    check_csrf();
    $_SESSION = [];
    session_destroy();
    header('Location: ?');
    exit;
}

// Session idle timeout (8 hours).
if (!empty($_SESSION['admin']) && time() - (int)($_SESSION['seen'] ?? 0) > 8 * 3600) {
    $_SESSION = [];
    session_destroy();
    session_start();
    $_SESSION['flash_error'] = 'نشست شما منقضی شد؛ دوباره وارد شوید.';
}
if (!empty($_SESSION['admin'])) $_SESSION['seen'] = time();

if ($action === 'save') {
    check_csrf();
    $group = (string)($_POST['group'] ?? '');
    if (isset(GROUPS[$group])) {
        $stmt = db()->prepare('INSERT INTO settings (name, value) VALUES (?, ?) ON DUPLICATE KEY UPDATE value = VALUES(value)');
        foreach (GROUPS[$group]['fields'] as $f) {
            $name = $f['name'];
            if ($f['type'] === 'bool') {
                $value = isset($_POST[$name]) && $_POST[$name] === '1' ? '1' : '0';
            } else {
                if (!array_key_exists($name, $_POST)) continue;
                $value = trim((string)$_POST[$name]);
            }
            $stmt->execute([$name, $value]);
        }
        flash('تنظیمات ذخیره شد.');
    }
    header('Location: ?g=' . urlencode($group));
    exit;
}

if ($action === 'change_password') {
    check_csrf();
    $current = (string)($_POST['current_password'] ?? '');
    $new = (string)($_POST['new_password'] ?? '');
    $stmt = db()->prepare('SELECT password_hash FROM admins WHERE username = ?');
    $stmt->execute([$_SESSION['admin']]);
    $hash = (string)$stmt->fetchColumn();
    if (!password_verify($current, $hash)) {
        flash('رمز فعلی درست نیست.', true);
    } elseif (strlen($new) < 10) {
        flash('رمز جدید باید حداقل ۱۰ کاراکتر باشد.', true);
    } else {
        db()->prepare('UPDATE admins SET password_hash = ? WHERE username = ?')
            ->execute([password_hash($new, PASSWORD_DEFAULT), $_SESSION['admin']]);
        flash('رمز عبور تغییر کرد.');
    }
    header('Location: ?g=security');
    exit;
}

if (in_array($action, ['create_redeem', 'toggle_redeem', 'delete_redeem', 'grant_sub', 'revoke_sub',
    'user_delete', 'user_rename', 'device_delete', 'sms_test', 'sms_check', 'ftp_test', 'ftp_upload',
    'plan_save', 'plan_delete', 'plan_toggle', 'gift_delete', 'media_delete', 'share_delete', 'sync_close'], true)) {
    check_csrf();
    $pdo = db();

    if ($action === 'create_redeem') {
        $plan = (string)($_POST['plan'] ?? 'custom');
        $daysMap = plan_days_map();
        if (!isset($daysMap[$plan]) && !in_array($plan, ['custom', 'gift'], true)) $plan = 'custom';
        $days = (int)$_POST['days'] ?? 0;
        if ($days <= 0 && isset($daysMap[$plan])) $days = $daysMap[$plan];
        $maxUses = max(1, (int)($_POST['max_uses'] ?? 1));
        $code = strtoupper(trim((string)($_POST['code'] ?? '')));
        if ($code === '') $code = make_redeem_code();
        $expires = trim((string)($_POST['expires_at'] ?? ''));
        if ($expires !== '' && !preg_match('/^\d{4}-\d{2}-\d{2}$/', $expires)) $expires = '';
        if ($days <= 0) {
            flash('مدت اشتراک باید حداقل یک روز باشد.', true);
        } else {
            try {
                $pdo->prepare(
                    'INSERT INTO redeem_codes (code, plan, days, max_uses, used_count, active, expires_at, created_at)
                     VALUES (?, ?, ?, ?, 0, 1, ?, NOW())'
                )->execute([$code, $plan, $days, $maxUses, $expires === '' ? null : $expires . ' 23:59:59']);
                flash('کد فعال‌سازی ساخته شد: ' . $code);
            } catch (Throwable $e) {
                flash('این کد از قبل وجود دارد یا ذخیره نشد.', true);
            }
        }
    } elseif ($action === 'toggle_redeem') {
        $pdo->prepare('UPDATE redeem_codes SET active = 1 - active WHERE id = ?')->execute([(int)($_POST['id'] ?? 0)]);
        flash('وضعیت کد عوض شد.');
    } elseif ($action === 'delete_redeem') {
        $pdo->prepare('DELETE FROM redeem_codes WHERE id = ?')->execute([(int)($_POST['id'] ?? 0)]);
        flash('کد حذف شد.');
    } elseif ($action === 'grant_sub') {
        $phone = normalize_phone((string)($_POST['phone'] ?? '')) ?? '';
        $plan = (string)($_POST['plan'] ?? 'custom');
        $daysMap = plan_days_map();
        if (!isset($daysMap[$plan]) && !in_array($plan, ['custom', 'gift'], true)) $plan = 'custom';
        $days = (int)$_POST['days'] ?? 0;
        if ($days <= 0 && isset($daysMap[$plan])) $days = $daysMap[$plan];
        $stmt = $pdo->prepare('SELECT id FROM users WHERE phone = ? LIMIT 1');
        $stmt->execute([$phone]);
        $userId = (int)$stmt->fetchColumn();
        if ($phone === '' || $userId <= 0) {
            flash('کاربری با این شماره پیدا نشد.', true);
        } elseif ($days <= 0) {
            flash('مدت اشتراک باید حداقل یک روز باشد.', true);
        } else {
            $stmt = $pdo->prepare('SELECT MAX(expires_at) FROM subscriptions WHERE user_id = ? AND expires_at > NOW()');
            $stmt->execute([$userId]);
            $last = $stmt->fetchColumn();
            $start = $last ? max(time(), strtotime((string)$last)) : time();
            $pdo->prepare(
                'INSERT INTO subscriptions (user_id, plan, days, starts_at, expires_at, source, ref, created_at)
                 VALUES (?, ?, ?, ?, ?, "admin", ?, NOW())'
            )->execute([
                $userId, $plan, $days,
                date('Y-m-d H:i:s', $start),
                date('Y-m-d H:i:s', $start + $days * 86400),
                'admin:' . ($_SESSION['admin'] ?? ''),
            ]);
            flash('اشتراک برای ' . $phone . ' فعال شد.');
        }
    } elseif ($action === 'revoke_sub') {
        $pdo->prepare('DELETE FROM subscriptions WHERE id = ?')->execute([(int)($_POST['id'] ?? 0)]);
        flash('اشتراک حذف شد.');
    } elseif ($action === 'user_delete') {
        $id = (int)($_POST['id'] ?? 0);
        if ($id > 0) {
            foreach (['sessions', 'subscriptions', 'purchases'] as $table) {
                $pdo->prepare("DELETE FROM $table WHERE user_id = ?")->execute([$id]);
            }
            $pdo->prepare('UPDATE devices SET user_id = NULL WHERE user_id = ?')->execute([$id]);
            $pdo->prepare('DELETE FROM users WHERE id = ?')->execute([$id]);
            flash('کاربر حذف شد.');
        }
    } elseif ($action === 'user_rename') {
        $id = (int)($_POST['id'] ?? 0);
        $name = trim((string)($_POST['name'] ?? ''));
        $name = preg_replace('/\s+/u', ' ', $name) ?? '';
        if (mb_strlen($name) > 60) $name = mb_substr($name, 0, 60);
        if ($id > 0) {
            $pdo->prepare('UPDATE users SET name = ? WHERE id = ?')->execute([$name, $id]);
            flash('نام کاربر ذخیره شد.');
        }
    } elseif ($action === 'device_delete') {
        $pdo->prepare('DELETE FROM devices WHERE id = ?')->execute([(int)($_POST['id'] ?? 0)]);
        flash('دستگاه حذف شد.');
    } elseif ($action === 'plan_save') {
        $rawId = strtolower(trim((string)($_POST['id'] ?? '')));
        $rawId = preg_replace('/[^a-z0-9_-]/', '', to_english_digits($rawId)) ?? '';
        if ($rawId === '') $rawId = 'p' . substr(bin2hex(random_bytes(3)), 0, 6);
        if (in_array($rawId, ['custom', 'gift'], true)) $rawId .= '-' . substr(bin2hex(random_bytes(2)), 0, 4);
        $title = trim((string)($_POST['title'] ?? ''));
        $title = preg_replace('/\s+/u', ' ', $title) ?? '';
        if ($title === '' || mb_strlen($title) > 70) $title = mb_substr($title !== '' ? $title : 'پلن', 0, 70);
        $num = static fn(string $key, int $max = 100000000): int => max(0, min($max, (int)preg_replace('/[^0-9]/', '', to_english_digits((string)($_POST[$key] ?? '0')))));
        $fields = [
            'title' => $title,
            'days' => max(1, min(3650, $num('days', 3650))),
            'price' => $num('price'),
            'description' => mb_substr(trim((string)($_POST['description'] ?? '')), 0, 240),
            'badge' => mb_substr(trim((string)($_POST['badge'] ?? '')), 0, 40),
            'features' => mb_substr(trim((string)($_POST['features'] ?? '')), 0, 2000),
            'product_myket' => mb_substr(trim((string)($_POST['product_myket'] ?? '')), 0, 110),
            'product_bazaar' => mb_substr(trim((string)($_POST['product_bazaar'] ?? '')), 0, 110),
            'sort_order' => (int)($_POST['sort_order'] ?? 0),
            'active' => isset($_POST['active']) ? 1 : 0,
            'gift_eligible' => isset($_POST['gift_eligible']) ? 1 : 0,
            'max_upload_mb' => min(20000, $num('max_upload_mb', 20000)),
            'monthly_upload_mb' => min(500000, $num('monthly_upload_mb', 500000)),
            'max_devices' => min(100, $num('max_devices', 100)),
            'ai_quota' => min(1000000, $num('ai_quota', 1000000)),
        ];
        ensure_plans();
        $exists = false;
        try {
            $chk = $pdo->prepare('SELECT id FROM plans WHERE id = ? LIMIT 1');
            $chk->execute([$rawId]);
            $exists = (bool)$chk->fetch();
        } catch (Throwable $e) {
            $exists = false;
        }
        if ($exists) {
            $set = [];
            $args = [];
            foreach ($fields as $k => $v) {
                $set[] = "$k = ?";
                $args[] = $v;
            }
            $args[] = $rawId;
            $pdo->prepare('UPDATE plans SET ' . implode(', ', $set) . ', updated_at = NOW() WHERE id = ?')->execute($args);
            flash('پلن «' . $title . '» ذخیره شد.');
        } else {
            $cols = array_keys($fields);
            $sql = 'INSERT INTO plans (id, ' . implode(', ', $cols) . ', created_at) VALUES (?'
                . str_repeat(', ?', count($cols)) . ', NOW())';
            $pdo->prepare($sql)->execute(array_merge([$rawId], array_values($fields)));
            flash('پلن «' . $title . '» ساخته شد.');
        }
        $back = 'plans';
    } elseif ($action === 'plan_delete') {
        $pdo->prepare('DELETE FROM plans WHERE id = ?')->execute([(string)($_POST['id'] ?? '')]);
        flash('پلن حذف شد.');
        $back = 'plans';
    } elseif ($action === 'plan_toggle') {
        $pdo->prepare('UPDATE plans SET active = 1 - active, updated_at = NOW() WHERE id = ?')->execute([(string)($_POST['id'] ?? '')]);
        flash('وضعیت پلن عوض شد.');
        $back = 'plans';
    } elseif ($action === 'gift_delete') {
        $pdo->prepare('DELETE FROM user_gifts WHERE id = ?')->execute([(int)($_POST['id'] ?? 0)]);
        flash('رکورد هدیه حذف شد؛ در صورت واجد شرایط بودن، کاربر دوباره هدیه می‌گیرد.');
        $back = 'gifts';
    } elseif ($action === 'media_delete') {
        $stmt = $pdo->prepare('SELECT * FROM media_items WHERE id = ? LIMIT 1');
        $stmt->execute([(int)($_POST['id'] ?? 0)]);
        $row = $stmt->fetch();
        if ($row) {
            @unlink(dirname(__DIR__) . '/media/' . basename((string)$row['file_name']));
            $pdo->prepare('DELETE FROM media_shares WHERE media_id = ?')->execute([$row['id']]);
            $pdo->prepare('DELETE FROM inbox WHERE media_id = ?')->execute([$row['id']]);
            $pdo->prepare('UPDATE sync_rooms SET closed_at = NOW() WHERE media_id = ? AND closed_at IS NULL')->execute([$row['id']]);
            $pdo->prepare('DELETE FROM media_items WHERE id = ?')->execute([$row['id']]);
            flash('رسانه حذف شد.');
        }
        $back = 'media';
    } elseif ($action === 'share_delete') {
        $pdo->prepare('UPDATE media_shares SET expires_at = NOW() WHERE id = ?')->execute([(int)($_POST['id'] ?? 0)]);
        flash('کد ارسال باطل شد.');
        $back = 'media';
    } elseif ($action === 'sync_close') {
        $pdo->prepare('UPDATE sync_rooms SET closed_at = NOW() WHERE id = ?')->execute([(int)($_POST['id'] ?? 0)]);
        flash('اتاق همگام بسته شد.');
        $back = 'media';
    } elseif ($action === 'sms_test') {
        $phone = normalize_phone((string)($_POST['phone'] ?? '')) ?? '';
        $code = trim((string)($_POST['code'] ?? ''));
        if ($code === '') $code = (string)random_int(100000, 999999);
        if ($phone === '') {
            flash('شماره موبایل درست نیست.', true);
        } else {
            $pattern = trim(setting('sms_otp_pattern'));
            $param = trim(setting('sms_otp_param', 'code')) ?: 'code';
            [$ok, $http, $detail] = send_pattern_sms($phone, $pattern, [$param => $code], 'test');
            if ($ok) flash('پیامک آزمایشی به ' . $phone . ' ارسال شد (کد: ' . $code . ').');
            else flash('ارسال پیامک ناموفق بود (کد ' . $http . '): ' . $detail, true);
        }
    } elseif ($action === 'ftp_test' || $action === 'ftp_upload') {
        $cfg = ftp_config();
        $res = ftp_test($cfg, $action === 'ftp_upload', true);
        ftp_save_result($res);
        if ($res['ok']) {
            $warn = (string)($res['warning'] ?? '');
            flash(($action === 'ftp_upload'
                ? 'اتصال و آپلود آزمایشی FTP درست انجام شد.'
                : 'اتصال به میزبان دانلود برقرار است.') . ($warn !== '' ? ' ' . $warn : ''));
        } else {
            $bad = null;
            foreach ($res['steps'] as $st) {
                if (!$st['ok']) { $bad = $st; break; }
            }
            flash(($action === 'ftp_upload' ? 'آپلود آزمایشی ناموفق بود: ' : 'اتصال FTP ناموفق بود: ')
                . ($bad ? $bad['title'] . ' — ' . $bad['detail'] : 'خطای نامشخص'), true);
        }
        $back = 'ftp';
    } elseif ($action === 'sms_check') {
        $pattern = trim(setting('sms_otp_pattern'));
        $res = ippanel_get_pattern($pattern);
        if ($res['ok']) {
            $vars = $res['variables'];
            $msg = 'الگو «' . $res['status'] . '» است. متغیرها: ' . ($vars ? implode('، ', $vars) : 'بدون متغیر');
            if ($vars && !in_array(setting('sms_otp_param', 'code') ?: 'code', $vars, true)) {
                $pick = $vars[0];
                db()->prepare('INSERT INTO settings (name, value) VALUES (?, ?) ON DUPLICATE KEY UPDATE value = VALUES(value)')
                    ->execute(['sms_otp_param', $pick]);
                $msg .= ' — نام متغیر روی «' . $pick . '» تنظیم شد.';
            }
            flash($msg . ' | متن الگو: ' . $res['message']);
        } else {
            flash('بررسی الگو ناموفق بود: ' . $res['error'], true);
        }
    }
    $back = (string)($_POST['back'] ?? 'dashboard');
    $pagesValid = array_merge(array_keys(NAV_MAIN), array_keys(NAV_SETTINGS));
    if (!in_array($back, $pagesValid, true)) $back = 'dashboard';
    header('Location: ?g=' . urlencode($back));
    exit;
}

function panel_css(): string {
    return <<<'CSS'
* { box-sizing: border-box; }
:root { --bg:#f2f5fa; --card:#ffffff; --text:#101828; --muted:#667085; --line:#dce4ef; --brand:#2f6fed; --brand-soft:#eef3fe; --ok:#067647; --ok-bg:#ecfdf3; --err:#b42318; --err-bg:#fef3f2; --warn:#b54708; --warn-bg:#fffaeb; }
html, body { margin:0; padding:0; }
body { font-family: Vazirmatn, "IRANSansX", "IRANSans", Tahoma, "Segoe UI", sans-serif; background:var(--bg); color:var(--text); font-size:14px; line-height:1.7; }
a { color:var(--brand); text-decoration:none; }
h1, h2, h3 { margin:0 0 12px; font-weight:700; }
h1 { font-size:20px; } h2 { font-size:16px; } h3 { font-size:14px; }
.layout { display:flex; min-height:100vh; }
.sidebar { width:248px; flex:0 0 248px; background:#fff; border-left:1px solid var(--line); padding:18px 14px; position:sticky; top:0; height:100vh; overflow-y:auto; }
.sidebar .brand { display:flex; align-items:center; gap:10px; padding:6px 8px 16px; margin-bottom:10px; border-bottom:1px solid var(--line); }
.brand-mark { width:38px; height:38px; border-radius:12px; background:linear-gradient(135deg,#2f6fed,#0e9f9f); color:#fff; display:flex; align-items:center; justify-content:center; font-weight:800; font-size:18px; }
.sidebar .brand b { font-size:15px; display:block; }
.sidebar .brand small { color:var(--muted); font-size:11px; }
.nav-title { font-size:11px; color:#98a2b3; margin:14px 10px 6px; font-weight:700; letter-spacing:.3px; }
.nav-link { display:flex; align-items:center; gap:8px; padding:9px 12px; border-radius:10px; color:#344054; margin-bottom:3px; font-size:13.5px; transition:background .15s; }
.nav-link:hover { background:#f2f4f7; }
.nav-link.on { background:var(--brand-soft); color:var(--brand); font-weight:700; }
.nav-link .dot { width:7px; height:7px; border-radius:50%; background:#cbd5e1; }
.nav-link.on .dot { background:var(--brand); }
.main { flex:1; min-width:0; padding:22px 26px 60px; }
.topbar { display:flex; align-items:center; justify-content:space-between; gap:12px; margin-bottom:18px; }
.topbar .who { color:var(--muted); font-size:12.5px; }
.topbar form { margin:0; }
.page-head { display:flex; align-items:center; justify-content:space-between; gap:12px; flex-wrap:wrap; margin-bottom:16px; }
.page-head p { margin:0; color:var(--muted); font-size:13px; }
.card { background:var(--card); border:1px solid var(--line); border-radius:16px; padding:18px 20px; box-shadow:0 1px 2px rgba(16,24,40,.04); margin-bottom:16px; }
.card-head { display:flex; align-items:center; justify-content:space-between; gap:10px; margin-bottom:12px; }
.card-head h2 { margin:0; }
.stats { display:grid; grid-template-columns:repeat(4, minmax(0,1fr)); gap:14px; margin-bottom:16px; }
.stat { background:#fff; border:1px solid var(--line); border-radius:16px; padding:16px 18px; box-shadow:0 1px 2px rgba(16,24,40,.04); }
.stat .label { color:var(--muted); font-size:12.5px; margin-bottom:6px; }
.stat .value { font-size:26px; font-weight:800; letter-spacing:-.5px; }
.stat .sub { color:var(--muted); font-size:11.5px; margin-top:4px; }
.stat.blue { border-top:3px solid #2f6fed; }
.stat.green { border-top:3px solid #12b76a; }
.stat.orange { border-top:3px solid #f79009; }
.stat.purple { border-top:3px solid #0e9f9f; }
.grid2 { display:grid; grid-template-columns:1fr 1fr; gap:16px; }
.grid3 { display:grid; grid-template-columns:repeat(3, minmax(0,1fr)); gap:16px; }
label { display:block; margin:14px 0 6px; font-size:13px; color:#344054; font-weight:600; }
input[type=text], input[type=password], input[type=number], textarea, select { width:100%; padding:10px 12px; border-radius:10px; border:1px solid #d0d5dd; background:#fff; color:var(--text); font-family:inherit; font-size:13.5px; transition:border-color .15s, box-shadow .15s; }
input:focus, textarea:focus, select:focus { outline:none; border-color:#7fb0ff; box-shadow:0 0 0 3px rgba(37,99,235,.12); }
textarea { min-height:88px; resize:vertical; }
.hint { font-size:12px; color:var(--muted); margin-top:5px; }
.btn { display:inline-flex; align-items:center; justify-content:center; gap:6px; padding:9px 16px; border:1px solid transparent; border-radius:10px; font-family:inherit; font-size:13.5px; font-weight:600; cursor:pointer; transition:background .15s, border-color .15s; }
.btn.primary { background:var(--brand); color:#fff; }
.btn.primary:hover { background:#2259c9; }
.btn.ghost { background:#fff; border-color:#d0d5dd; color:#344054; }
.btn.ghost:hover { background:#f9fafb; }
.btn.danger { background:#fff; border-color:#fda29b; color:var(--err); }
.btn.danger:hover { background:var(--err-bg); }
.btn.small { padding:5px 10px; font-size:12px; border-radius:8px; }
.btn.block { width:100%; margin-top:18px; padding:11px; }
.row { display:flex; align-items:center; gap:10px; flex-wrap:wrap; }
.row.between { justify-content:space-between; }
.inline { display:inline; margin:0; }
.alert { padding:11px 14px; border-radius:12px; margin-bottom:14px; font-size:13px; border:1px solid; }
.alert.ok { background:var(--ok-bg); border-color:#abefc6; color:var(--ok); }
.alert.err { background:var(--err-bg); border-color:#fecdca; color:var(--err); }
.alert.warn { background:var(--warn-bg); border-color:#fedf89; color:var(--warn); }
.alert.info { background:var(--brand-soft); border-color:#c7d9ff; color:#2259c9; }
.table-wrap { overflow-x:auto; margin:0 -4px; }
table { width:100%; border-collapse:collapse; font-size:13px; }
th { text-align:right; padding:10px 10px; color:var(--muted); font-weight:600; font-size:12px; background:#f9fafb; border-bottom:1px solid var(--line); white-space:nowrap; }
td { text-align:right; padding:10px 10px; border-bottom:1px solid #f2f4f7; vertical-align:middle; }
tr:last-child td { border-bottom:0; }
tbody tr:hover { background:#ffffff; }
.pill { display:inline-block; padding:2px 9px; border-radius:99px; font-size:11.5px; font-weight:600; white-space:nowrap; }
.pill.ok { background:var(--ok-bg); color:var(--ok); }
.pill.off { background:var(--err-bg); color:var(--err); }
.pill.warn { background:var(--warn-bg); color:var(--warn); }
.pill.info { background:var(--brand-soft); color:#2259c9; }
.ltr { direction:ltr; text-align:left; }
.mono { font-family: ui-monospace, Menlo, Consolas, monospace; font-size:12px; direction:ltr; }
.muted { color:var(--muted); }
.small { font-size:12px; }
.empty { color:var(--muted); padding:22px 6px; text-align:center; font-size:13px; }
.bars { display:flex; align-items:flex-end; gap:8px; height:140px; padding:8px 4px 0; }
.bar-col { flex:1; display:flex; flex-direction:column; align-items:center; gap:6px; height:100%; justify-content:flex-end; }
.bar-pair { display:flex; align-items:flex-end; gap:2px; height:100px; width:100%; justify-content:center; }
.bar { width:38%; max-width:12px; border-radius:4px 4px 0 0; background:#0e9f9f; min-height:2px; }
.bar.b2 { background:#12b76a; }
.bar-label { font-size:10px; color:#98a2b3; direction:ltr; }
.legend { display:flex; gap:14px; font-size:12px; color:var(--muted); }
.legend i { display:inline-block; width:10px; height:10px; border-radius:3px; margin-left:5px; vertical-align:middle; }
.checklist { list-style:none; padding:0; margin:0; }
.checklist li { display:flex; align-items:center; gap:8px; padding:7px 0; border-bottom:1px dashed #eef3fe; font-size:13px; }
.checklist li:last-child { border-bottom:0; }
.chk { width:18px; height:18px; border-radius:50%; display:inline-flex; align-items:center; justify-content:center; font-size:11px; flex:0 0 18px; }
.chk.on { background:var(--ok-bg); color:var(--ok); }
.chk.off { background:var(--err-bg); color:var(--err); }
details summary { cursor:pointer; color:var(--brand); font-size:12px; list-style:none; }
details summary::-webkit-details-marker { display:none; }
details[open] summary { margin-bottom:8px; }
.login-body { min-height:100vh; display:flex; align-items:center; justify-content:center; background:linear-gradient(160deg,#f4f7fc 0%,#f4f7fc 45%,#eef7f2 100%); padding:20px; }
.login-card { width:100%; max-width:380px; background:#fff; border:1px solid var(--line); border-radius:20px; padding:30px 28px; box-shadow:0 12px 40px rgba(16,24,40,.08); text-align:center; }
.login-card .brand-mark { margin:0 auto 14px; width:52px; height:52px; font-size:24px; border-radius:16px; }
.login-card h1 { font-size:19px; margin-bottom:4px; }
.login-card p { margin:0 0 10px; }
.login-card form { text-align:right; }
.login-card label { margin-top:12px; }
@media (max-width: 980px) {
  .stats { grid-template-columns:repeat(2, minmax(0,1fr)); }
  .grid2, .grid3 { grid-template-columns:1fr; }
}
@media (max-width: 760px) {
  .layout { flex-direction:column; }
  .sidebar { width:100%; flex:none; height:auto; position:static; border-left:0; border-bottom:1px solid var(--line); padding:12px; }
  .sidebar nav { display:flex; flex-wrap:wrap; gap:4px; }
  .sidebar .brand { border-bottom:0; padding-bottom:6px; margin-bottom:4px; }
  .nav-title { width:100%; margin:6px 4px 2px; }
  .nav-link { padding:7px 10px; margin:0; font-size:12.5px; }
  .main { padding:16px 14px 40px; }
  .stats { grid-template-columns:1fr 1fr; gap:10px; }
  .stat .value { font-size:21px; }
}
CSS;
}

$loggedIn = !empty($_SESSION['admin']);
$current = (string)($_GET['g'] ?? 'dashboard');
$pages = array_merge(array_keys(NAV_MAIN), array_keys(NAV_SETTINGS));
if (!in_array($current, $pages, true)) $current = 'dashboard';
$s = $loggedIn ? settings(true) : [];
$q = trim((string)($_GET['q'] ?? ''));
?>

<?php if (!$loggedIn): ?>
<!doctype html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>ورود به پنل آوا پلیر</title>
<style><?= panel_css() ?></style>
</head>
<body class="login-body">
  <main class="login-card">
    <div class="brand-mark">آ</div>
    <h1>پنل مدیریت آوا پلیر</h1>
    <p class="muted">برای ادامه وارد شوید</p>
    <?php if ($error): ?><div class="alert err"><?= h($error) ?></div><?php endif; ?>
    <?php if (!empty($_SESSION['flash_error'])): ?><div class="alert err"><?= h($_SESSION['flash_error']) ?></div><?php unset($_SESSION['flash_error']); ?><?php endif; ?>
    <form method="post" autocomplete="on">
      <input type="hidden" name="action" value="login">
      <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
      <label>نام کاربری</label>
      <input type="text" name="username" required autocomplete="username" dir="ltr" placeholder="hadinet">
      <label>رمز عبور</label>
      <input type="password" name="password" required autocomplete="current-password" dir="ltr">
      <button class="btn primary block" type="submit">ورود به پنل</button>
    </form>
  </main>
</body>
</html>
<?php exit; endif; ?>
<!doctype html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>پنل مدیریت آوا پلیر</title>
<style><?= panel_css() ?></style>
</head>
<body>
<div class="layout">
  <aside class="sidebar">
    <div class="brand">
      <div class="brand-mark">آ</div>
      <div><b>آوا پلیر</b><small>پنل مدیریت</small></div>
    </div>
    <nav>
      <div class="nav-title">مدیریت</div>
      <?php foreach (NAV_MAIN as $key => $label): ?>
        <a class="nav-link <?= $current === $key ? 'on' : '' ?>" href="?g=<?= h($key) ?>"><span class="dot"></span><?= h($label) ?></a>
      <?php endforeach; ?>
      <div class="nav-title">تنظیمات</div>
      <?php foreach (NAV_SETTINGS as $key => $label): ?>
        <a class="nav-link <?= $current === $key ? 'on' : '' ?>" href="?g=<?= h($key) ?>"><span class="dot"></span><?= h($label) ?></a>
      <?php endforeach; ?>
    </nav>
  </aside>

  <main class="main">
    <div class="topbar">
      <h1><?= h(NAV_MAIN[$current] ?? NAV_SETTINGS[$current] ?? 'پنل') ?></h1>
      <div class="row">
        <span class="who">مدیر: <b><?= h((string)$_SESSION['admin']) ?></b></span>
        <form method="post" class="inline">
          <input type="hidden" name="action" value="logout">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
          <button class="btn ghost small" type="submit">خروج</button>
        </form>
      </div>
    </div>

    <?php if (!empty($_SESSION['flash'])): ?>
      <div class="alert ok"><?= h($_SESSION['flash']) ?></div>
      <?php unset($_SESSION['flash']); ?>
    <?php endif; ?>
    <?php if (!empty($_SESSION['flash_error'])): ?>
      <div class="alert err"><?= h($_SESSION['flash_error']) ?></div>
      <?php unset($_SESSION['flash_error']); ?>
    <?php endif; ?>

    <?php if ($current === 'dashboard'):
      $pdo = db();
      $totalUsers = (int)$pdo->query('SELECT COUNT(*) FROM users')->fetchColumn();
      $activeSubs = (int)$pdo->query('SELECT COUNT(DISTINCT user_id) FROM subscriptions WHERE expires_at > NOW()')->fetchColumn();
      $totalDevices = (int)$pdo->query('SELECT COUNT(*) FROM devices')->fetchColumn();
      $devices7 = (int)$pdo->query('SELECT COUNT(*) FROM devices WHERE last_seen_at > DATE_SUB(NOW(), INTERVAL 7 DAY)')->fetchColumn();
      $today = [];
      foreach ($pdo->query('SELECT metric, count FROM stats_daily WHERE day = CURDATE()') as $r) {
          $today[$r['metric']] = (int)$r['count'];
      }
      $opens7 = (int)$pdo->query("SELECT COALESCE(SUM(count),0) FROM stats_daily WHERE metric='app_open' AND day >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)")->fetchColumn();
      $opensAll = (int)$pdo->query("SELECT COALESCE(SUM(count),0) FROM stats_daily WHERE metric='app_open'")->fetchColumn();
      $loginsAll = (int)$pdo->query("SELECT COALESCE(SUM(count),0) FROM stats_daily WHERE metric='login'")->fetchColumn();
      $series = [];
      for ($i = 13; $i >= 0; $i--) {
          $d = date('Y-m-d', strtotime("-$i day"));
          $series[$d] = ['open' => 0, 'install' => 0];
      }
      foreach ($pdo->query("SELECT day, metric, count FROM stats_daily WHERE day >= DATE_SUB(CURDATE(), INTERVAL 13 DAY)") as $r) {
          if (!isset($series[$r['day']])) continue;
          if ($r['metric'] === 'app_open') $series[$r['day']]['open'] = (int)$r['count'];
          if ($r['metric'] === 'install') $series[$r['day']]['install'] = (int)$r['count'];
      }
      $maxSeries = 1;
      foreach ($series as $v) $maxSeries = max($maxSeries, $v['open'], $v['install']);
      $recentDevices = $pdo->query(
        'SELECT d.*, u.phone FROM devices d LEFT JOIN users u ON u.id = d.user_id ORDER BY d.last_seen_at DESC LIMIT 6'
      )->fetchAll();
      $recentUsers = $pdo->query('SELECT * FROM users ORDER BY id DESC LIMIT 6')->fetchAll();
      $topVersions = $pdo->query(
        "SELECT COALESCE(NULLIF(app_version_name, ''), 'نامشخص') AS v, COUNT(*) AS c
         FROM devices GROUP BY v ORDER BY c DESC LIMIT 6"
      )->fetchAll();
    ?>
      <div class="stats">
        <div class="stat blue">
          <div class="label">بازدید امروز برنامه</div>
          <div class="value"><?= number_format($today['app_open'] ?? 0) ?></div>
          <div class="sub">۷ روز اخیر: <?= number_format($opens7) ?> · کل: <?= number_format($opensAll) ?></div>
        </div>
        <div class="stat green">
          <div class="label">کل نصب‌ها (دستگاه‌ها)</div>
          <div class="value"><?= number_format($totalDevices) ?></div>
          <div class="sub">فعال ۷ روز اخیر: <?= number_format($devices7) ?> · نصب امروز: <?= number_format($today['install'] ?? 0) ?></div>
        </div>
        <div class="stat purple">
          <div class="label">کاربران ثبت‌نام‌شده</div>
          <div class="value"><?= number_format($totalUsers) ?></div>
          <div class="sub">اشتراک فعال: <?= number_format($activeSubs) ?> · ورود کل: <?= number_format($loginsAll) ?></div>
        </div>
        <div class="stat orange">
          <div class="label">درخواست تنظیمات امروز</div>
          <div class="value"><?= number_format($today['config_request'] ?? 0) ?></div>
          <div class="sub">درخواست کد امروز: <?= number_format($today['otp_request'] ?? 0) ?></div>
        </div>
      </div>

      <div class="card">
        <div class="card-head">
          <h2>بازدید و نصب ۱۴ روز اخیر</h2>
          <div class="legend">
            <span><i style="background:#60a5fa"></i>اجرای برنامه</span>
            <span><i style="background:#12b76a"></i>نصب جدید</span>
          </div>
        </div>
        <div class="bars">
          <?php foreach ($series as $day => $v): ?>
            <div class="bar-col" title="<?= h($day) ?> — اجرا: <?= (int)$v['open'] ?> — نصب: <?= (int)$v['install'] ?>">
              <div class="bar-pair">
                <div class="bar" style="height:<?= max(2, (int)round($v['open'] / $maxSeries * 100)) ?>%"></div>
                <div class="bar b2" style="height:<?= max(2, (int)round($v['install'] / $maxSeries * 100)) ?>%"></div>
              </div>
              <div class="bar-label"><?= h(date('m/d', strtotime($day))) ?></div>
            </div>
          <?php endforeach; ?>
        </div>
      </div>

      <div class="grid2">
        <div class="card">
          <div class="card-head"><h2>آخرین دستگاه‌ها</h2><a class="small" href="?g=installs">همه</a></div>
          <?php if (!$recentDevices): ?><div class="empty">هنوز دستگاهی ثبت نشده است.</div><?php else: ?>
            <div class="table-wrap"><table>
              <tr><th>دستگاه</th><th>نسخه</th><th>آخرین استفاده</th></tr>
              <?php foreach ($recentDevices as $d): ?>
                <tr>
                  <td><?= h(trim($d['brand'] . ' ' . $d['model']) ?: 'دستگاه ناشناس') ?></td>
                  <td class="ltr"><?= h($d['app_version_name'] ?: '—') ?></td>
                  <td class="small muted"><?= h(substr((string)$d['last_seen_at'], 0, 16)) ?></td>
                </tr>
              <?php endforeach; ?>
            </table></div>
          <?php endif; ?>
        </div>
        <div class="card">
          <div class="card-head"><h2>آخرین کاربران</h2><a class="small" href="?g=users">همه</a></div>
          <?php if (!$recentUsers): ?><div class="empty">هنوز کاربری ثبت نشده است.</div><?php else: ?>
            <div class="table-wrap"><table>
              <tr><th>موبایل</th><th>نام</th><th>عضویت</th></tr>
              <?php foreach ($recentUsers as $u): ?>
                <tr>
                  <td class="ltr"><?= h($u['phone']) ?></td>
                  <td><?= h($u['name'] !== '' ? $u['name'] : '—') ?></td>
                  <td class="small muted"><?= h(substr((string)$u['created_at'], 0, 10)) ?></td>
                </tr>
              <?php endforeach; ?>
            </table></div>
          <?php endif; ?>
        </div>
      </div>

      <div class="card">
        <div class="card-head"><h2>توزیع نسخه‌های نصب‌شده</h2></div>
        <?php if (!$topVersions): ?><div class="empty">هنوز داده‌ای برای نمایش نیست.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>نسخه برنامه</th><th>تعداد دستگاه</th></tr>
            <?php foreach ($topVersions as $v): ?>
              <tr><td class="ltr"><?= h($v['v']) ?></td><td><?= number_format((int)$v['c']) ?></td></tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>

    <?php elseif ($current === 'installs'):
      $pdo = db();
      $where = '';
      $args = [];
      if ($q !== '') {
          $like = '%' . $q . '%';
          $where = 'WHERE d.brand LIKE ? OR d.model LIKE ? OR d.device_id LIKE ? OR d.manufacturer LIKE ? OR u.phone LIKE ?';
          $args = [$like, $like, $like, $like, $like];
      }
      $stmt = $pdo->prepare(
        "SELECT d.*, u.phone FROM devices d LEFT JOIN users u ON u.id = d.user_id $where ORDER BY d.last_seen_at DESC LIMIT 300"
      );
      $stmt->execute($args);
      $devices = $stmt->fetchAll();
      $totalDevices = (int)$pdo->query('SELECT COUNT(*) FROM devices')->fetchColumn();
      $devicesToday = (int)$pdo->query('SELECT COUNT(*) FROM devices WHERE first_seen_at >= CURDATE()')->fetchColumn();
      $devices7 = (int)$pdo->query('SELECT COUNT(*) FROM devices WHERE last_seen_at > DATE_SUB(NOW(), INTERVAL 7 DAY)')->fetchColumn();
    ?>
      <div class="stats">
        <div class="stat blue"><div class="label">کل نصب‌ها</div><div class="value"><?= number_format($totalDevices) ?></div></div>
        <div class="stat green"><div class="label">نصب امروز</div><div class="value"><?= number_format($devicesToday) ?></div></div>
        <div class="stat purple"><div class="label">فعال در ۷ روز اخیر</div><div class="value"><?= number_format($devices7) ?></div></div>
      </div>

      <div class="card">
        <div class="card-head">
          <h2>همهٔ دستگاه‌های نصب‌کننده</h2>
          <form method="get" class="row" style="margin:0">
            <input type="hidden" name="g" value="installs">
            <input type="text" name="q" value="<?= h($q) ?>" placeholder="جست‌وجو: مدل، برند، شماره کاربر" style="width:230px">
            <button class="btn ghost small" type="submit">جست‌وجو</button>
          </form>
        </div>
        <?php if (!$devices): ?><div class="empty">دستگاهی پیدا نشد.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr>
              <th>#</th><th>دستگاه</th><th>اندروید</th><th>نسخه برنامه</th><th>کاربر</th>
              <th>اجراها</th><th>اولین نصب</th><th>آخرین استفاده</th><th>IP</th><th></th>
            </tr>
            <?php foreach ($devices as $d): ?>
              <tr>
                <td><?= (int)$d['id'] ?></td>
                <td>
                  <b><?= h(trim($d['manufacturer'] . ' ' . $d['model']) ?: 'ناشناس') ?></b>
                  <div class="small muted mono" title="<?= h($d['device_id']) ?>"><?= h(substr($d['device_id'], 0, 10)) ?>…</div>
                </td>
                <td class="small"><?= h($d['android_release'] ?: '—') ?> <span class="muted">(SDK <?= (int)$d['sdk'] ?>)</span></td>
                <td class="small ltr"><?= h($d['app_version_name'] ?: '—') ?> <span class="muted">(<?= (int)$d['app_version_code'] ?>)</span></td>
                <td class="ltr"><?= h($d['phone'] ?? '—') ?></td>
                <td><?= number_format((int)$d['launches']) ?></td>
                <td class="small muted"><?= h(substr((string)$d['first_seen_at'], 0, 16)) ?></td>
                <td class="small muted"><?= h(substr((string)$d['last_seen_at'], 0, 16)) ?></td>
                <td class="small mono"><?= h($d['ip']) ?></td>
                <td>
                  <form method="post" class="inline" onsubmit="return confirm('این دستگاه حذف شود؟')">
                    <input type="hidden" name="action" value="device_delete">
                    <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                    <input type="hidden" name="id" value="<?= (int)$d['id'] ?>">
                    <input type="hidden" name="back" value="installs">
                    <button class="btn danger small" type="submit">حذف</button>
                  </form>
                </td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>

    <?php elseif ($current === 'users'):
      $pdo = db();
      $where = '';
      $args = [];
      if ($q !== '') {
          $like = '%' . $q . '%';
          $where = 'WHERE u.phone LIKE ? OR u.name LIKE ?';
          $args = [$like, $like];
      }
      $stmt = $pdo->prepare(
        "SELECT u.id, u.phone, u.name, u.created_at, u.last_login_at,
                (SELECT MAX(s.expires_at) FROM subscriptions s WHERE s.user_id = u.id AND s.expires_at > NOW()) AS active_until,
                (SELECT COUNT(*) FROM devices d WHERE d.user_id = u.id) AS device_count
         FROM users u $where ORDER BY u.id DESC LIMIT 300"
      );
      $stmt->execute($args);
      $users = $stmt->fetchAll();
      $totalUsers = (int)$pdo->query('SELECT COUNT(*) FROM users')->fetchColumn();
      $activeSubs = (int)$pdo->query('SELECT COUNT(DISTINCT user_id) FROM subscriptions WHERE expires_at > NOW()')->fetchColumn();
    ?>
      <div class="stats">
        <div class="stat blue"><div class="label">کل کاربران</div><div class="value"><?= number_format($totalUsers) ?></div></div>
        <div class="stat green"><div class="label">اشتراک فعال</div><div class="value"><?= number_format($activeSubs) ?></div></div>
      </div>

      <div class="card">
        <div class="card-head"><h2>اهدای اشتراک به کاربر</h2></div>
        <form method="post">
          <input type="hidden" name="action" value="grant_sub">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
          <input type="hidden" name="back" value="users">
          <div class="grid3">
            <div>
              <label>شماره موبایل کاربر (مثل 09123456789)</label>
              <input type="text" name="phone" required dir="ltr">
            </div>
            <div>
              <label>پلن</label>
              <select name="plan">
                <?php foreach (plan_title_map() as $pk => $pv): ?>
                  <option value="<?= h($pk) ?>"><?= h($pv) ?></option>
                <?php endforeach; ?>
              </select>
            </div>
            <div>
              <label>مدت (روز) — ۰ یعنی مدت پلن</label>
              <input type="text" name="days" value="0" dir="ltr">
            </div>
          </div>
          <div class="row" style="margin-top:14px"><button class="btn primary" type="submit">فعال کردن اشتراک</button></div>
        </form>
      </div>

      <div class="card">
        <div class="card-head">
          <h2>کاربران (<?= count($users) ?>)</h2>
          <form method="get" class="row" style="margin:0">
            <input type="hidden" name="g" value="users">
            <input type="text" name="q" value="<?= h($q) ?>" placeholder="شماره یا نام" style="width:200px">
            <button class="btn ghost small" type="submit">جست‌وجو</button>
          </form>
        </div>
        <?php if (!$users): ?><div class="empty">کاربری پیدا نشد.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>#</th><th>موبایل</th><th>نام</th><th>عضویت</th><th>آخرین ورود</th><th>اشتراک</th><th>دستگاه</th><th></th></tr>
            <?php foreach ($users as $u): ?>
              <tr>
                <td><?= (int)$u['id'] ?></td>
                <td class="ltr"><b><?= h($u['phone']) ?></b></td>
                <td><?= h($u['name'] !== '' ? $u['name'] : '—') ?></td>
                <td class="small muted"><?= h(substr((string)$u['created_at'], 0, 10)) ?></td>
                <td class="small muted"><?= h($u['last_login_at'] ? substr((string)$u['last_login_at'], 0, 16) : '—') ?></td>
                <td>
                  <?php if ($u['active_until']): ?>
                    <span class="pill ok">تا <?= h(substr((string)$u['active_until'], 0, 10)) ?></span>
                  <?php else: ?>
                    <span class="pill off">ندارد</span>
                  <?php endif; ?>
                </td>
                <td><?= (int)$u['device_count'] ?></td>
                <td>
                  <details>
                    <summary>مدیریت</summary>
                    <form method="post" class="row" style="margin-bottom:8px">
                      <input type="hidden" name="action" value="user_rename">
                      <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                      <input type="hidden" name="id" value="<?= (int)$u['id'] ?>">
                      <input type="hidden" name="back" value="users">
                      <input type="text" name="name" value="<?= h($u['name']) ?>" placeholder="نام جدید" style="width:130px">
                      <button class="btn ghost small" type="submit">ذخیره نام</button>
                    </form>
                    <form method="post" class="inline" onsubmit="return confirm('کاربر و همهٔ اشتراک‌هایش حذف شود؟')">
                      <input type="hidden" name="action" value="user_delete">
                      <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                      <input type="hidden" name="id" value="<?= (int)$u['id'] ?>">
                      <input type="hidden" name="back" value="users">
                      <button class="btn danger small" type="submit">حذف کاربر</button>
                    </form>
                  </details>
                </td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>

    <?php elseif ($current === 'subs'):
      $pdo = db();
      $where = '';
      $args = [];
      if ($q !== '') {
          $like = '%' . $q . '%';
          $where = 'WHERE u.phone LIKE ?';
          $args = [$like];
      }
      $stmt = $pdo->prepare(
        "SELECT s.id, s.plan, s.days, s.starts_at, s.expires_at, s.source, s.created_at, u.phone
         FROM subscriptions s JOIN users u ON u.id = s.user_id $where ORDER BY s.id DESC LIMIT 300"
      );
      $stmt->execute($args);
      $subs = $stmt->fetchAll();
      $activeCount = (int)$pdo->query('SELECT COUNT(*) FROM subscriptions WHERE expires_at > NOW()')->fetchColumn();
    ?>
      <div class="stats">
        <div class="stat green"><div class="label">اشتراک‌های فعال</div><div class="value"><?= number_format($activeCount) ?></div></div>
      </div>
      <div class="card">
        <div class="card-head">
          <h2>اشتراک‌ها (<?= count($subs) ?>)</h2>
          <form method="get" class="row" style="margin:0">
            <input type="hidden" name="g" value="subs">
            <input type="text" name="q" value="<?= h($q) ?>" placeholder="شماره کاربر" style="width:190px">
            <button class="btn ghost small" type="submit">جست‌وجو</button>
          </form>
        </div>
        <?php if (!$subs): ?><div class="empty">هنوز اشتراکی ثبت نشده است.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>#</th><th>موبایل</th><th>پلن</th><th>روز</th><th>شروع</th><th>پایان</th><th>وضعیت</th><th>منبع</th><th></th></tr>
            <?php foreach ($subs as $row):
              $isActive = strtotime((string)$row['expires_at']) > time();
            ?>
              <tr>
                <td><?= (int)$row['id'] ?></td>
                <td class="ltr"><?= h($row['phone']) ?></td>
                <td><?= h(plan_title_of((string)$row['plan'])) ?></td>
                <td><?= (int)$row['days'] ?></td>
                <td class="small muted"><?= h(substr((string)$row['starts_at'], 0, 10)) ?></td>
                <td class="small muted"><?= h(substr((string)$row['expires_at'], 0, 16)) ?></td>
                <td><?= $isActive ? '<span class="pill ok">فعال</span>' : '<span class="pill off">منقضی</span>' ?></td>
                <td class="small"><?= h($row['source']) ?></td>
                <td>
                  <form method="post" class="inline" onsubmit="return confirm('این اشتراک حذف شود؟')">
                    <input type="hidden" name="action" value="revoke_sub">
                    <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                    <input type="hidden" name="id" value="<?= (int)$row['id'] ?>">
                    <input type="hidden" name="back" value="subs">
                    <button class="btn danger small" type="submit">لغو</button>
                  </form>
                </td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>

    <?php elseif ($current === 'purchases'):
      $purchases = db()->query(
        'SELECT p.*, u.phone FROM purchases p LEFT JOIN users u ON u.id = p.user_id ORDER BY p.id DESC LIMIT 300'
      )->fetchAll();
    ?>
      <div class="card">
        <div class="card-head"><h2>خریدهای ثبت‌شده (<?= count($purchases) ?>)</h2></div>
        <?php if (!$purchases): ?><div class="empty">هنوز خریدی ثبت نشده است.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>#</th><th>موبایل</th><th>فروشگاه</th><th>محصول</th><th>پلن</th><th>مبلغ</th><th>وضعیت</th><th>تاریخ</th></tr>
            <?php foreach ($purchases as $p): ?>
              <tr>
                <td><?= (int)$p['id'] ?></td>
                <td class="ltr"><?= h($p['phone'] ?? '—') ?></td>
                <td><?= h($p['store']) ?></td>
                <td class="ltr small"><?= h($p['product_id']) ?></td>
                <td><?= h(plan_title_of((string)$p['plan'])) ?></td>
                <td><?= number_format((int)$p['amount']) ?></td>
                <td><span class="pill ok"><?= h($p['status']) ?></span></td>
                <td class="small muted"><?= h(substr((string)$p['created_at'], 0, 16)) ?></td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>

    <?php elseif ($current === 'redeem'):
      $codes = db()->query('SELECT * FROM redeem_codes ORDER BY id DESC LIMIT 200')->fetchAll();
    ?>
      <div class="card">
        <div class="card-head"><h2>ساخت کد فعال‌سازی</h2></div>
        <form method="post">
          <input type="hidden" name="action" value="create_redeem">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
          <input type="hidden" name="back" value="redeem">
          <div class="grid3">
            <div>
              <label>کد (خالی = ساخت خودکار)</label>
              <input type="text" name="code" placeholder="AVA-XXXX-XXXX" dir="ltr">
            </div>
            <div>
              <label>پلن</label>
              <select name="plan">
                <?php foreach (plan_title_map() as $pk => $pv): ?>
                  <option value="<?= h($pk) ?>"><?= h($pv) ?></option>
                <?php endforeach; ?>
              </select>
            </div>
            <div>
              <label>مدت (روز) — ۰ یعنی مدت پلن</label>
              <input type="text" name="days" value="0" dir="ltr">
            </div>
            <div>
              <label>تعداد دفعات قابل استفاده</label>
              <input type="text" name="max_uses" value="1" dir="ltr">
            </div>
            <div>
              <label>تاریخ انقضای کد (اختیاری، مثل 2026-12-31)</label>
              <input type="text" name="expires_at" placeholder="2026-12-31" dir="ltr">
            </div>
          </div>
          <div class="row" style="margin-top:14px"><button class="btn primary" type="submit">ساخت کد</button></div>
        </form>
      </div>

      <div class="card">
        <div class="card-head"><h2>کدها (<?= count($codes) ?>)</h2></div>
        <?php if (!$codes): ?><div class="empty">هنوز کدی ساخته نشده است.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>کد</th><th>پلن</th><th>روز</th><th>استفاده</th><th>وضعیت</th><th>انقضا</th><th></th></tr>
            <?php foreach ($codes as $c):
              $isActive = (int)$c['active'] === 1;
              $full = (int)$c['used_count'] >= (int)$c['max_uses'];
              $expired = $c['expires_at'] !== null && strtotime((string)$c['expires_at']) < time();
            ?>
              <tr>
                <td class="ltr mono"><b><?= h($c['code']) ?></b></td>
                <td><?= h(plan_title_of((string)$c['plan'])) ?></td>
                <td><?= (int)$c['days'] ?></td>
                <td><?= (int)$c['used_count'] ?>/<?= (int)$c['max_uses'] ?></td>
                <td>
                  <?php if (!$isActive): ?><span class="pill off">غیرفعال</span>
                  <?php elseif ($expired): ?><span class="pill off">منقضی</span>
                  <?php elseif ($full): ?><span class="pill off">پر شده</span>
                  <?php else: ?><span class="pill ok">فعال</span><?php endif; ?>
                </td>
                <td class="small ltr"><?= h($c['expires_at'] ? substr((string)$c['expires_at'], 0, 10) : '—') ?></td>
                <td style="white-space:nowrap">
                  <form method="post" class="inline">
                    <input type="hidden" name="action" value="toggle_redeem">
                    <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                    <input type="hidden" name="id" value="<?= (int)$c['id'] ?>">
                    <input type="hidden" name="back" value="redeem">
                    <button class="btn ghost small" type="submit"><?= $isActive ? 'غیرفعال' : 'فعال' ?></button>
                  </form>
                  <form method="post" class="inline" onsubmit="return confirm('این کد حذف شود؟')">
                    <input type="hidden" name="action" value="delete_redeem">
                    <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                    <input type="hidden" name="id" value="<?= (int)$c['id'] ?>">
                    <input type="hidden" name="back" value="redeem">
                    <button class="btn danger small" type="submit">حذف</button>
                  </form>
                </td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>

    <?php elseif ($current === 'sms'):
      $keySet = trim(setting('sms_api_key')) !== '';
      $senderVal = trim(setting('sms_sender'));
      $patternVal = trim(setting('sms_otp_pattern'));
      $paramVal = trim(setting('sms_otp_param', 'code')) ?: 'code';
      $ready = sms_credentials_ready();
      $enabled = sms_enabled();
      $smsLogs = db()->query('SELECT * FROM sms_log ORDER BY id DESC LIMIT 50')->fetchAll();
    ?>
      <div class="card">
        <div class="card-head">
          <h2>وضعیت ورود پیامکی در برنامه</h2>
          <?php if ($enabled): ?><span class="pill ok">فعال</span>
          <?php elseif ($ready && setting('sms_disabled') === '1'): ?><span class="pill warn">موقتاً خاموش</span>
          <?php else: ?><span class="pill off">غیرفعال</span><?php endif; ?>
        </div>
        <?php if ($enabled): ?>
          <div class="alert ok">ورود پیامکی برای کاربران برنامه فعال است و کد تأیید از طریق آیپنل ارسال می‌شود.</div>
        <?php elseif ($ready): ?>
          <div class="alert warn">همهٔ اطلاعات پیامک ثبت شده اما گزینهٔ «ارسال پیامک موقتاً خاموش باشد» فعال است؛ برای فعال شدن آن را بردارید.</div>
        <?php else: ?>
          <div class="alert err">ورود پیامکی هنوز کامل نیست؛ موارد زیر را کامل کنید.</div>
        <?php endif; ?>
        <ul class="checklist">
          <li><span class="chk <?= $keySet ? 'on' : 'off' ?>"><?= $keySet ? '✓' : '×' ?></span> کلید API آیپنل ثبت شده</li>
          <li><span class="chk <?= $senderVal !== '' ? 'on' : 'off' ?>"><?= $senderVal !== '' ? '✓' : '×' ?></span> شماره خط فرستنده: <span class="ltr"><?= h($senderVal !== '' ? $senderVal . ' (' . sms_sender_e164() . ')' : 'ثبت نشده') ?></span></li>
          <li><span class="chk <?= $patternVal !== '' ? 'on' : 'off' ?>"><?= $patternVal !== '' ? '✓' : '×' ?></span> کد الگوی کد تأیید: <span class="ltr"><?= h($patternVal !== '' ? $patternVal : 'ثبت نشده') ?></span></li>
          <li><span class="chk <?= trim(setting('otp_test_code')) === '' ? 'on' : 'off' ?>"><?= trim(setting('otp_test_code')) === '' ? '✓' : '!' ?></span> کد آزمایشی ورود خالی است (برای استفادهٔ واقعی باید خالی باشد)</li>
        </ul>
      </div>

      <div class="grid2">
        <div class="card">
          <div class="card-head"><h2>بررسی الگو در آیپنل</h2></div>
          <p class="hint" style="margin-top:0">الگوی ثبت‌شده و نام متغیرهای آن از آیپنل خوانده می‌شود و در صورت نیاز نام متغیر خودکار اصلاح می‌شود.</p>
          <form method="post">
            <input type="hidden" name="action" value="sms_check">
            <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
            <input type="hidden" name="back" value="sms">
            <button class="btn primary" type="submit">بررسی الگو</button>
          </form>
          <p class="hint">نام متغیر فعلی: <span class="ltr"><?= h($paramVal) ?></span></p>
        </div>
        <div class="card">
          <div class="card-head"><h2>ارسال پیامک آزمایشی</h2></div>
          <form method="post">
            <input type="hidden" name="action" value="sms_test">
            <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
            <input type="hidden" name="back" value="sms">
            <div class="grid2">
              <div>
                <label>شماره موبایل</label>
                <input type="text" name="phone" placeholder="09123456789" dir="ltr" required>
              </div>
              <div>
                <label>کد (خالی = تصادفی)</label>
                <input type="text" name="code" placeholder="123456" dir="ltr">
              </div>
            </div>
            <div class="row" style="margin-top:12px"><button class="btn primary" type="submit">ارسال آزمایشی</button></div>
          </form>
        </div>
      </div>

      <div class="card">
        <div class="card-head"><h2>تنظیمات پیامک</h2></div>
        <form method="post">
          <input type="hidden" name="action" value="save">
          <input type="hidden" name="group" value="sms">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
          <?php foreach (GROUPS['sms']['fields'] as $f):
            $name = $f['name'];
            $value = $s[$name] ?? ($f['default'] ?? '');
            if ($f['type'] === 'bool'): ?>
              <div class="row" style="margin-top:14px">
                <input type="hidden" name="<?= h($name) ?>" value="0">
                <input type="checkbox" id="<?= h($name) ?>" name="<?= h($name) ?>" value="1" <?= ($value === '1') ? 'checked' : '' ?>>
                <label for="<?= h($name) ?>" style="margin:0"><?= h($f['label']) ?></label>
              </div>
            <?php else: ?>
              <label><?= h($f['label']) ?></label>
              <?php if ($f['type'] === 'textarea'): ?>
                <textarea name="<?= h($name) ?>" <?= !empty($f['ltr']) ? 'dir="ltr"' : '' ?>><?= h((string)$value) ?></textarea>
              <?php else: ?>
                <input type="text" name="<?= h($name) ?>" value="<?= h((string)$value) ?>" <?= !empty($f['ltr']) ? 'dir="ltr"' : '' ?> placeholder="<?= h((string)($f['placeholder'] ?? '')) ?>">
              <?php endif; ?>
            <?php endif; ?>
            <?php if (!empty($f['hint'])): ?><div class="hint"><?= h($f['hint']) ?></div><?php endif; ?>
          <?php endforeach; ?>
          <div class="row" style="margin-top:16px"><button class="btn primary" type="submit">ذخیره تنظیمات پیامک</button></div>
        </form>
      </div>

      <div class="card">
        <div class="card-head"><h2>لاگ ارسال پیامک (<?= count($smsLogs) ?>)</h2></div>
        <?php if (!$smsLogs): ?><div class="empty">هنوز پیامکی ارسال نشده است.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>زمان</th><th>شماره</th><th>نوع</th><th>وضعیت</th><th>کد HTTP</th><th>پیام</th></tr>
            <?php foreach ($smsLogs as $log): ?>
              <tr>
                <td class="small muted"><?= h(substr((string)$log['created_at'], 0, 16)) ?></td>
                <td class="ltr"><?= h($log['phone']) ?></td>
                <td><?= h($log['purpose']) ?></td>
                <td><span class="pill <?= $log['status'] === 'ok' ? 'ok' : 'off' ?>"><?= $log['status'] === 'ok' ? 'موفق' : 'ناموفق' ?></span></td>
                <td class="ltr"><?= (int)$log['http_code'] ?></td>
                <td class="small"><?= h($log['detail']) ?></td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>

    <?php elseif ($current === 'plans'):
      ensure_plans();
      $planRows = all_plans(false);
      $renderPlanForm = static function (?array $p): void {
        $isNew = $p === null;
        $p = $p ?? [
          'id' => '', 'title' => '', 'days' => 30, 'price' => 0, 'description' => '', 'badge' => '',
          'features' => [], 'product_myket' => '', 'product_bazaar' => '', 'sort_order' => count(all_plans(false)) + 1,
          'active' => true, 'gift_eligible' => true, 'max_upload_mb' => 0, 'monthly_upload_mb' => 0,
          'max_devices' => 0, 'ai_quota' => 0,
        ];
        $featuresText = implode("\n", $p['features'] ?? []);
      ?>
        <form method="post" class="plan-form">
          <input type="hidden" name="action" value="plan_save">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
          <input type="hidden" name="id" value="<?= h($p['id']) ?>">
          <div class="grid3">
            <div>
              <label>عنوان پلن</label>
              <input type="text" name="title" required value="<?= h($p['title']) ?>" placeholder="مثل: یک ماهه">
              <?php if ($isNew): ?><div class="hint">شناسهٔ داخلی خودکار ساخته می‌شود.</div><?php else: ?><div class="hint">شناسه: <span class="ltr mono"><?= h($p['id']) ?></span></div><?php endif; ?>
            </div>
            <div>
              <label>مدت (روز)</label>
              <input type="text" name="days" value="<?= (int)$p['days'] ?>" dir="ltr">
            </div>
            <div>
              <label>قیمت (تومان)</label>
              <input type="text" name="price" value="<?= (int)$p['price'] ?>" dir="ltr" placeholder="0">
            </div>
          </div>
          <div class="grid3">
            <div>
              <label>برچسب روی کارت (اختیاری)</label>
              <input type="text" name="badge" value="<?= h($p['badge']) ?>" placeholder="مثل: پیشنهاد ویژه">
            </div>
            <div>
              <label>ترتیب نمایش</label>
              <input type="text" name="sort_order" value="<?= (int)$p['sort_order'] ?>" dir="ltr">
            </div>
            <div>
              <label>شناسهٔ محصول در مایکت</label>
              <input type="text" name="product_myket" value="<?= h($p['product_myket']) ?>" dir="ltr" placeholder="خالی = شناسهٔ پیش‌فرض">
            </div>
          </div>
          <label>توضیح کوتاه پلن</label>
          <input type="text" name="description" value="<?= h($p['description']) ?>" placeholder="یک جمله برای معرفی پلن به کاربر">
          <label>ویژگی‌ها (هر خط یک مورد؛ با منوی برنامه نشان داده می‌شود)</label>
          <textarea name="features" placeholder="بدون تبلیغات&#10;کیفیت پخش بالا"><?= h($featuresText) ?></textarea>
          <div class="grid3">
            <div>
              <label>حداکثر حجم هر فایل (مگابایت)</label>
              <input type="text" name="max_upload_mb" value="<?= (int)$p['max_upload_mb'] ?>" dir="ltr">
              <div class="hint">۰ = پیش‌فرض سهمیه‌ها</div>
            </div>
            <div>
              <label>سهمیهٔ ماهانهٔ ارسال رسانه (مگابایت)</label>
              <input type="text" name="monthly_upload_mb" value="<?= (int)$p['monthly_upload_mb'] ?>" dir="ltr">
              <div class="hint">۰ = پیش‌فرض سهمیه‌ها</div>
            </div>
            <div>
              <label>حداکثر دستگاه</label>
              <input type="text" name="max_devices" value="<?= (int)$p['max_devices'] ?>" dir="ltr">
              <div class="hint">۰ = پیش‌فرض سهمیه‌ها</div>
            </div>
          </div>
          <div class="grid3">
            <div>
              <label>شناسهٔ محصول در بازار</label>
              <input type="text" name="product_bazaar" value="<?= h($p['product_bazaar']) ?>" dir="ltr">
            </div>
            <div>
              <label>سهمیهٔ ماهانهٔ قابلیت‌های هوشمند</label>
              <input type="text" name="ai_quota" value="<?= (int)$p['ai_quota'] ?>" dir="ltr">
            </div>
            <div>
              <label>وضعیت</label>
              <div class="row" style="margin-top:6px">
                <input type="hidden" name="active" value="0">
                <input type="checkbox" id="active-<?= h($p['id']) ?>" name="active" value="1" <?= $p['active'] ? 'checked' : '' ?>>
                <label for="active-<?= h($p['id']) ?>" style="margin:0">نمایش در برنامه</label>
                <input type="hidden" name="gift_eligible" value="0">
                <input type="checkbox" id="gift-<?= h($p['id']) ?>" name="gift_eligible" value="1" <?= $p['gift_eligible'] ? 'checked' : '' ?>>
                <label for="gift-<?= h($p['id']) ?>" style="margin:0">واجد هدیه</label>
              </div>
            </div>
          </div>
          <div class="row" style="margin-top:16px">
            <button class="btn primary" type="submit"><?= $isNew ? 'ساخت پلن' : 'ذخیرهٔ تغییرات' ?></button>
          </div>
        </form>
      <?php }; ?>
      <div class="alert info">همهٔ پلن‌ها از همین صفحه مدیریت می‌شوند؛ می‌توانید پلن جدید با مدت، قیمت، توضیح، برچسب و سهمیهٔ دلخواه بسازید. پلن‌های غیرفعال در برنامه نمایش داده نمی‌شوند.</div>
      <div class="card">
        <div class="card-head"><h2>افزودن پلن جدید</h2></div>
        <?php $renderPlanForm(null); ?>
      </div>
      <?php if (!$planRows): ?>
        <div class="card"><div class="empty">هنوز پلنی ساخته نشده است.</div></div>
      <?php endif; ?>
      <?php foreach ($planRows as $plan): ?>
        <div class="card">
          <div class="card-head">
            <h2><?= h($plan['title']) ?> <span class="pill <?= $plan['active'] ? 'ok' : 'off' ?>"><?= $plan['active'] ? 'فعال' : 'غیرفعال' ?></span></h2>
            <div class="row">
              <form method="post" class="inline">
                <input type="hidden" name="action" value="plan_toggle">
                <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                <input type="hidden" name="id" value="<?= h($plan['id']) ?>">
                <button class="btn ghost small" type="submit"><?= $plan['active'] ? 'غیرفعال کن' : 'فعال کن' ?></button>
              </form>
              <form method="post" class="inline" onsubmit="return confirm('این پلن حذف شود؟')">
                <input type="hidden" name="action" value="plan_delete">
                <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                <input type="hidden" name="id" value="<?= h($plan['id']) ?>">
                <button class="btn danger small" type="submit">حذف</button>
              </form>
            </div>
          </div>
          <details>
            <summary>ویرایش پلن — <?= h($plan['price_text']) ?> · <?= (int)$plan['days'] ?> روز</summary>
            <?php $renderPlanForm($plan); ?>
          </details>
        </div>
      <?php endforeach; ?>

    <?php elseif ($current === 'gifts'):
      $pdo = db();
      $gcfg = gift_config();
      $gTotal = (int)$pdo->query('SELECT COUNT(*) FROM user_gifts')->fetchColumn();
      $gPending = (int)$pdo->query('SELECT COUNT(*) FROM user_gifts WHERE popup_seen = 0')->fetchColumn();
      $gifts = $pdo->query(
        'SELECT g.id, g.user_id, g.amount, g.unit, g.popup_seen, g.created_at, g.seen_at, u.phone, u.name
         FROM user_gifts g LEFT JOIN users u ON u.id = g.user_id ORDER BY g.id DESC LIMIT 200'
      )->fetchAll();
      $eligLabels = ['new' => 'کاربران تازه‌ثبت‌نام', 'no_sub' => 'کاربران بدون اشتراک فعال', 'all' => 'همهٔ کاربران'];
    ?>
      <div class="stats">
        <div class="stat green"><div class="label">هدیه‌های داده‌شده</div><div class="value"><?= number_format($gTotal) ?></div></div>
        <div class="stat orange"><div class="label">پنجرهٔ تبریک دیده‌نشده</div><div class="value"><?= number_format($gPending) ?></div></div>
        <div class="stat blue"><div class="label">مقدار فعلی هدیه</div><div class="value"><?= h(gift_amount_text($gcfg['amount'], $gcfg['unit'])) ?></div><div class="sub"><?= h($eligLabels[$gcfg['eligibility']] ?? '') ?></div></div>
        <div class="stat purple"><div class="label">وضعیت هدیه</div><div class="value" style="font-size:18px"><?= $gcfg['enabled'] ? 'فعال' : 'غیرفعال' ?></div><div class="sub">پنجرهٔ تبریک: <?= $gcfg['popup_enabled'] ? 'روشن' : 'خاموش' ?></div></div>
      </div>
      <div class="card">
        <div class="card-head"><h2>وضعیت هدیهٔ خوش‌آمد</h2><a class="btn ghost small" href="?g=gift">تنظیم هدیه</a></div>
        <p class="hint" style="margin:0">فعال/غیرفعال کردن، مدت (ساعت یا روز)، شرایط دریافت و متن و تصویر پنجرهٔ تبریک از صفحهٔ «هدیهٔ خوش‌آمد» قابل تنظیم است. هر کاربر فقط یک‌بار هدیه می‌گیرد.</p>
      </div>
      <div class="card">
        <div class="card-head"><h2>کاربران دریافت‌کنندهٔ هدیه (<?= count($gifts) ?>)</h2></div>
        <?php if (!$gifts): ?><div class="empty">هنوز کسی هدیه نگرفته است.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>#</th><th>موبایل</th><th>نام</th><th>هدیه</th><th>پنجرهٔ تبریک</th><th>تاریخ</th><th></th></tr>
            <?php foreach ($gifts as $g): ?>
              <tr>
                <td><?= (int)$g['id'] ?></td>
                <td class="ltr"><?= h($g['phone'] ?? '—') ?></td>
                <td><?= h(($g['name'] ?? '') !== '' ? $g['name'] : '—') ?></td>
                <td><?= h(gift_amount_text((int)$g['amount'], (string)$g['unit'])) ?></td>
                <td><span class="pill <?= (int)$g['popup_seen'] === 1 ? 'ok' : 'warn' ?>"><?= (int)$g['popup_seen'] === 1 ? 'دیده شده' : 'هنوز ندیده' ?></span></td>
                <td class="small muted"><?= h(substr((string)$g['created_at'], 0, 16)) ?></td>
                <td>
                  <form method="post" class="inline" onsubmit="return confirm('رکورد هدیهٔ این کاربر حذف شود؟')">
                    <input type="hidden" name="action" value="gift_delete">
                    <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                    <input type="hidden" name="id" value="<?= (int)$g['id'] ?>">
                    <button class="btn danger small" type="submit">حذف</button>
                  </form>
                </td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>

    <?php elseif ($current === 'media'):
      $pdo = db();
      $mTotal = (int)$pdo->query('SELECT COUNT(*) FROM media_items')->fetchColumn();
      $mBytes = (int)$pdo->query('SELECT COALESCE(SUM(size_bytes),0) FROM media_items')->fetchColumn();
      $mShares = (int)$pdo->query('SELECT COUNT(*) FROM media_shares WHERE used_at IS NULL AND expires_at > NOW()')->fetchColumn();
      $mRooms = (int)$pdo->query('SELECT COUNT(*) FROM sync_rooms WHERE closed_at IS NULL')->fetchColumn();
      $mediaItems = $pdo->query(
        'SELECT m.*, u.phone FROM media_items m LEFT JOIN users u ON u.id = m.owner_id ORDER BY m.id DESC LIMIT 100'
      )->fetchAll();
      $shares = $pdo->query(
        'SELECT s.*, m.title AS media_title, u.phone AS sender_phone
         FROM media_shares s LEFT JOIN media_items m ON m.id = s.media_id LEFT JOIN users u ON u.id = s.sender_id
         WHERE s.used_at IS NULL AND s.expires_at > NOW() ORDER BY s.id DESC LIMIT 50'
      )->fetchAll();
      $rooms = $pdo->query(
        'SELECT r.*, u.phone AS host_phone,
                (SELECT COUNT(*) FROM sync_members sm WHERE sm.room_id = r.id) AS member_count,
                (SELECT COUNT(*) FROM sync_members sm WHERE sm.room_id = r.id AND sm.last_seen_at > DATE_SUB(NOW(), INTERVAL 25 SECOND)) AS online_count
         FROM sync_rooms r LEFT JOIN users u ON u.id = r.host_id
         WHERE r.closed_at IS NULL ORDER BY r.id DESC LIMIT 50'
      )->fetchAll();
    ?>
      <div class="stats">
        <div class="stat blue"><div class="label">رسانه‌های آپلودشده</div><div class="value"><?= number_format($mTotal) ?></div><div class="sub">حجم کل: <?= h(format_bytes($mBytes)) ?></div></div>
        <div class="stat green"><div class="label">کدهای ارسال فعال</div><div class="value"><?= number_format($mShares) ?></div></div>
        <div class="stat purple"><div class="label">اتاق‌های همگام باز</div><div class="value"><?= number_format($mRooms) ?></div></div>
        <div class="stat orange"><div class="label">تنظیمات</div><div class="value" style="font-size:16px"><?= flag('sync_enabled') ? 'همگام فعال' : 'همگام خاموش' ?></div><div class="sub"><a href="?g=limits">سهمیه‌ها و محدودیت‌ها</a></div></div>
      </div>
      <div class="card">
        <div class="card-head"><h2>اتاق‌های پخش همگام باز (<?= count($rooms) ?>)</h2></div>
        <?php if (!$rooms): ?><div class="empty">اتاق بازی باز نیست.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>کد اتاق</th><th>میزبان</th><th>اعضا</th><th>آنلاین</th><th>آخرین فعالیت</th><th></th></tr>
            <?php foreach ($rooms as $r): ?>
              <tr>
                <td class="ltr mono"><b><?= h($r['code']) ?></b></td>
                <td class="ltr"><?= h($r['host_phone'] ?? '—') ?></td>
                <td><?= (int)$r['member_count'] ?></td>
                <td><?= (int)$r['online_count'] ?></td>
                <td class="small muted"><?= h(substr((string)$r['updated_at'], 0, 16)) ?></td>
                <td>
                  <form method="post" class="inline" onsubmit="return confirm('این اتاق بسته شود؟')">
                    <input type="hidden" name="action" value="sync_close">
                    <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                    <input type="hidden" name="id" value="<?= (int)$r['id'] ?>">
                    <button class="btn danger small" type="submit">بستن اتاق</button>
                  </form>
                </td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>
      <div class="card">
        <div class="card-head"><h2>کدهای ارسال فعال (<?= count($shares) ?>)</h2></div>
        <?php if (!$shares): ?><div class="empty">کد ارسال فعالی وجود ندارد.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>کد</th><th>رسانه</th><th>فرستنده</th><th>انقضا</th><th></th></tr>
            <?php foreach ($shares as $sh): ?>
              <tr>
                <td class="ltr mono"><b><?= h($sh['code']) ?></b></td>
                <td><?= h($sh['media_title'] ?? '—') ?></td>
                <td class="ltr"><?= h($sh['sender_phone'] ?? '—') ?></td>
                <td class="small muted"><?= h(substr((string)$sh['expires_at'], 0, 16)) ?></td>
                <td>
                  <form method="post" class="inline">
                    <input type="hidden" name="action" value="share_delete">
                    <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                    <input type="hidden" name="id" value="<?= (int)$sh['id'] ?>">
                    <button class="btn ghost small" type="submit">باطل کردن</button>
                  </form>
                </td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>
      <div class="card">
        <div class="card-head"><h2>رسانه‌های آپلودشده (<?= count($mediaItems) ?>)</h2></div>
        <?php if (!$mediaItems): ?><div class="empty">هنوز رسانه‌ای آپلود نشده است.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>#</th><th>عنوان</th><th>نوع</th><th>حجم</th><th>صاحب</th><th>تاریخ</th><th></th></tr>
            <?php foreach ($mediaItems as $m): ?>
              <tr>
                <td><?= (int)$m['id'] ?></td>
                <td><?= h($m['title']) ?><div class="small muted"><?= h($m['artist']) ?></div></td>
                <td><span class="pill info"><?= $m['kind'] === 'video' ? 'فیلم' : 'آهنگ' ?></span></td>
                <td class="small"><?= h(format_bytes((int)$m['size_bytes'])) ?></td>
                <td class="ltr"><?= h($m['phone'] ?? '—') ?></td>
                <td class="small muted"><?= h(substr((string)$m['created_at'], 0, 16)) ?></td>
                <td>
                  <form method="post" class="inline" onsubmit="return confirm('این رسانه از سرور حذف شود؟')">
                    <input type="hidden" name="action" value="media_delete">
                    <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                    <input type="hidden" name="id" value="<?= (int)$m['id'] ?>">
                    <button class="btn danger small" type="submit">حذف</button>
                  </form>
                </td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>

    <?php elseif ($current === 'security'):
      $loginLogs = db()->query('SELECT * FROM admin_login_log ORDER BY id DESC LIMIT 60')->fetchAll();
      $failed24 = (int)db()->query('SELECT COUNT(*) FROM admin_login_log WHERE success = 0 AND created_at > DATE_SUB(NOW(), INTERVAL 24 HOUR)')->fetchColumn();
    ?>
      <div class="grid2">
        <div class="card">
          <div class="card-head"><h2>تغییر رمز عبور مدیر</h2></div>
          <form method="post">
            <input type="hidden" name="action" value="change_password">
            <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
            <label>رمز فعلی</label>
            <input type="password" name="current_password" required autocomplete="current-password" dir="ltr">
            <label>رمز جدید (حداقل ۱۰ کاراکتر)</label>
            <input type="password" name="new_password" required minlength="10" autocomplete="new-password" dir="ltr">
            <div class="row" style="margin-top:14px"><button class="btn primary" type="submit">تغییر رمز</button></div>
          </form>
        </div>
        <div class="card">
          <div class="card-head"><h2>وضعیت امنیتی</h2></div>
          <ul class="checklist">
            <li><span class="chk on">✓</span> API بدون هدر اختصاصی برنامه کاملاً پنهان است (پاسخ 404)</li>
            <li><span class="chk on">✓</span> کلیدها و توکن‌های محرمانه هرگز در پاسخ API عمومی برگردانده نمی‌شوند</li>
            <li><span class="chk on">✓</span> محدودیت نرخ درخواست برای API و ورود فعال است</li>
            <li><span class="chk on">✓</span> محافظت CSRF، کوکی امن و نشست ۸ ساعته در پنل فعال است</li>
            <li><span class="chk on">✓</span> قفل موقت ورود بعد از ۶ تلاش ناموفق در ۱۵ دقیقه</li>
            <li><span class="chk <?= $failed24 === 0 ? 'on' : 'off' ?>"><?= $failed24 === 0 ? '✓' : '!' ?></span> تلاش ناموفق ورود در ۲۴ ساعت: <?= number_format($failed24) ?></li>
          </ul>
          <p class="hint">IP فعلی شما: <span class="ltr"><?= h(admin_ip()) ?></span></p>
        </div>
      </div>

      <div class="card">
        <div class="card-head"><h2>لاگ ورود مدیران</h2></div>
        <?php if (!$loginLogs): ?><div class="empty">هنوز ورودی ثبت نشده است.</div><?php else: ?>
          <div class="table-wrap"><table>
            <tr><th>زمان</th><th>کاربر</th><th>IP</th><th>وضعیت</th><th>مرورگر</th></tr>
            <?php foreach ($loginLogs as $log): ?>
              <tr>
                <td class="small muted"><?= h(substr((string)$log['created_at'], 0, 16)) ?></td>
                <td><?= h($log['username']) ?></td>
                <td class="small mono"><?= h($log['ip']) ?></td>
                <td><span class="pill <?= (int)$log['success'] === 1 ? 'ok' : 'off' ?>"><?= (int)$log['success'] === 1 ? 'موفق' : 'ناموفق' ?></span></td>
                <td class="small muted" title="<?= h($log['user_agent']) ?>"><?= h(mb_substr($log['user_agent'], 0, 40)) ?></td>
              </tr>
            <?php endforeach; ?>
          </table></div>
        <?php endif; ?>
      </div>

    <?php else:
      $group = GROUPS[$current] ?? null;
      if ($group): ?>
      <div class="card">
        <div class="card-head"><h2><?= h($group['title']) ?></h2></div>
        <form method="post">
          <input type="hidden" name="action" value="save">
          <input type="hidden" name="group" value="<?= h($current) ?>">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
          <?php foreach ($group['fields'] as $f):
            $name = $f['name'];
            $value = $s[$name] ?? ($f['default'] ?? '');
            if ($f['type'] === 'bool'): ?>
              <div class="row" style="margin-top:14px">
                <input type="hidden" name="<?= h($name) ?>" value="0">
                <input type="checkbox" id="<?= h($name) ?>" name="<?= h($name) ?>" value="1" <?= ($value === '1') ? 'checked' : '' ?>>
                <label for="<?= h($name) ?>" style="margin:0"><?= h($f['label']) ?></label>
              </div>
            <?php elseif ($f['type'] === 'select'): ?>
              <label><?= h($f['label']) ?></label>
              <select name="<?= h($name) ?>">
                <?php foreach ($f['options'] as $ok => $ov): ?>
                  <option value="<?= h((string)$ok) ?>" <?= ($value === $ok) ? 'selected' : '' ?>><?= h($ov) ?></option>
                <?php endforeach; ?>
              </select>
            <?php elseif ($f['type'] === 'textarea'): ?>
              <label><?= h($f['label']) ?></label>
              <textarea name="<?= h($name) ?>" dir="<?= !empty($f['ltr']) ? 'ltr' : 'auto' ?>"><?= h((string)$value) ?></textarea>
            <?php else: ?>
              <label><?= h($f['label']) ?></label>
              <input type="text" name="<?= h($name) ?>" value="<?= h((string)$value) ?>" dir="auto" placeholder="<?= h((string)($f['placeholder'] ?? '')) ?>">
            <?php endif; ?>
            <?php if (!empty($f['hint'])): ?><div class="hint"><?= h($f['hint']) ?></div><?php endif; ?>
          <?php endforeach; ?>
          <div class="row" style="margin-top:16px"><button class="btn primary" type="submit">ذخیره</button></div>
        </form>
      </div>
      <?php if ($current === 'ftp'):
        $ftpCfg = ftp_config();
        $ftpLast = ftp_last_result();
        $ftpProblem = ftp_problem($ftpCfg);
        $ftpSavedAt = (string)($ftpLast['at'] ?? '');
        $ftpOk = !empty($ftpLast['ok']);
        $ftpPublicOk = $ftpLast['public_ok'] ?? null;
      ?>
      <div class="card" style="margin-top:16px">
        <div class="card-head">
          <h2>وضعیت اتصال میزبان دانلود</h2>
          <?php if ($ftpLast): ?>
            <?php if ($ftpOk && $ftpPublicOk === false): ?>
              <span class="pill warn">آپلود سالم · لینک عمومی ناموفق</span>
            <?php else: ?>
              <span class="pill <?= $ftpOk ? 'ok' : 'off' ?>"><?= $ftpOk ? 'آخرین تست موفق' : 'آخرین تست ناموفق' ?></span>
            <?php endif; ?>
          <?php else: ?>
            <span class="pill warn">هنوز تست نشده</span>
          <?php endif; ?>
        </div>
        <ul class="checklist">
          <li>
            <span class="chk <?= $ftpProblem === null ? 'on' : 'off' ?>"><?= $ftpProblem === null ? '✓' : '!' ?></span>
            <?= $ftpProblem === null
                ? 'تنظیمات کامل است: ' . h($ftpCfg['host']) . ':' . h((string)$ftpCfg['port']) . ' — مسیر ' . h($ftpCfg['path'])
                : 'تنظیمات ناقص است: ' . h((string)$ftpProblem) ?>
          </li>
          <li>
            <span class="chk <?= $ftpCfg['enabled'] ? 'on' : 'off' ?>"><?= $ftpCfg['enabled'] ? '✓' : '!' ?></span>
            آپلود FTP <?= $ftpCfg['enabled'] ? 'فعال' : 'غیرفعال' ?> است
          </li>
          <li>
            <span class="chk <?= $ftpCfg['public'] !== '' ? 'on' : 'off' ?>"><?= $ftpCfg['public'] !== '' ? '✓' : '!' ?></span>
            آدرس عمومی دانلود: <?= $ftpCfg['public'] !== '' ? h($ftpCfg['public']) : 'هنوز تنظیم نشده' ?> (بدون www)
          </li>
          <li>
            <span class="chk <?= ftp_public_ready() ? 'on' : 'off' ?>"><?= ftp_public_ready() ? '✓' : '!' ?></span>
            <?= ftp_public_ready()
                ? 'رسانه‌های تازه روی میزبان دانلود آپلود می‌شوند و لینکشان از همین آدرس عمومی است.'
                : 'رسانه‌های تازه فعلاً روی سرور خودمان می‌مانند؛ برای انتقال به میزبان دانلود باید «تست آپلود واقعی» موفق باشد و لینک عمومی جواب بدهد.' ?>
          </li>
          <?php if ($ftpLast && $ftpSavedAt !== ''): ?>
            <li><span class="chk <?= $ftpOk ? 'on' : 'off' ?>"><?= $ftpOk ? '✓' : '!' ?></span> آخرین تست: <?= h($ftpSavedAt) ?></li>
          <?php endif; ?>
          <?php if ($ftpOk && $ftpPublicOk === false): ?>
            <li><span class="chk off">!</span> <?= h((string)($ftpLast['warning'] ?? 'لینک عمومی دانلود در دسترس نیست.')) ?></li>
          <?php endif; ?>
        </ul>

        <?php if ($ftpLast && !empty($ftpLast['steps'])): ?>
          <div class="table-wrap" style="margin-top:12px">
            <table>
              <tr><th>مرحله</th><th>نتیجه</th><th>جزئیات</th></tr>
              <?php foreach ((array)$ftpLast['steps'] as $st): ?>
                <tr>
                  <td><?= h((string)($st['title'] ?? '')) ?></td>
                  <td><span class="pill <?= !empty($st['ok']) ? 'ok' : 'off' ?>"><?= !empty($st['ok']) ? 'موفق' : 'ناموفق' ?></span></td>
                  <td class="small"><?= h((string)($st['detail'] ?? '')) ?></td>
                </tr>
              <?php endforeach; ?>
            </table>
          </div>
        <?php endif; ?>

        <div class="row" style="margin-top:14px; gap:10px; flex-wrap:wrap">
          <form method="post" style="display:inline">
            <input type="hidden" name="action" value="ftp_test">
            <input type="hidden" name="back" value="ftp">
            <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
            <button class="btn ghost" type="submit">تست اتصال</button>
          </form>
          <form method="post" style="display:inline">
            <input type="hidden" name="action" value="ftp_upload">
            <input type="hidden" name="back" value="ftp">
            <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
            <button class="btn primary" type="submit">تست آپلود واقعی</button>
          </form>
        </div>
        <div class="hint">«تست اتصال» فقط ورود به هاست و باز کردن مسیر را بررسی می‌کند. «تست آپلود واقعی» یک فایل آزمایشی حدود ۵۰۰ کیلوبایتی می‌فرستد، حجم آن را روی هاست چک می‌کند، لینک عمومی دانلود را باز می‌کند و بعد فایل آزمایشی را پاک می‌کند. اول «ذخیره» را بزن تا تغییرات همین صفحه ذخیره شود.</div>
      </div>
      <?php endif; ?>
      <?php endif; ?>
    <?php endif; ?>

  </main>
</div>
</body>
</html>
