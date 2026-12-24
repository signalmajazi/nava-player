<?php
// AVA Player admin panel — https://panelava.signalmajazi.ir
declare(strict_types=1);

require __DIR__ . '/../config.php';

session_set_cookie_params(['httponly' => true, 'samesite' => 'Lax', 'secure' => !empty($_SERVER['HTTPS'])]);
session_start();
header('X-Frame-Options: DENY');
header('X-Content-Type-Options: nosniff');

function db(): PDO {
    static $pdo = null;
    if ($pdo === null) {
        $pdo = new PDO('mysql:host=localhost;dbname=' . DB_NAME . ';charset=utf8mb4', DB_USER, DB_PASS, [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        ]);
    }
    return $pdo;
}

function settings(): array {
    $out = [];
    foreach (db()->query('SELECT name, value FROM settings') as $row) {
        $out[$row['name']] = $row['value'];
    }
    return $out;
}

function csrf(): string {
    if (empty($_SESSION['csrf'])) $_SESSION['csrf'] = bin2hex(random_bytes(24));
    return $_SESSION['csrf'];
}

function h(?string $s): string {
    return htmlspecialchars((string)$s, ENT_QUOTES, 'UTF-8');
}

const GROUPS = [
    'store' => [
        'title' => 'فروشگاه و پرداخت',
        'fields' => [
            ['active_store', 'فروشگاه فعال نسخهٔ پرداخت', 'select', ['none' => 'غیرفعال', 'myket' => 'مایکت', 'bazaar' => 'بازار']],
            ['myket_enabled', 'مایکت فعال', 'bool'],
            ['myket_product_id', 'شناسه محصول مایکت', 'text', 'avapro'],
            ['myket_public_key', 'کلید عمومی RSA مایکت', 'textarea'],
            ['myket_refresh_token', 'توکن اختصاصی مایکت (فقط سرور)', 'textarea'],
            ['bazaar_enabled', 'بازار فعال', 'bool'],
            ['bazaar_public_key', 'کلید عمومی RSA بازار', 'textarea'],
            ['bazaar_products_json', 'محصولات بازار (JSON: یک‌هفته، یک‌ماه، سه‌ماه، شش‌ماه، یک‌سال)', 'textarea'],
        ],
    ],
    'sms' => [
        'title' => 'پیامک (ippanel)',
        'fields' => [
            ['sms_enabled', 'پیامک فعال', 'bool'],
            ['sms_api_key', 'کلید API پیامک', 'textarea'],
            ['sms_sender', 'شماره خط فرستنده', 'text'],
            ['sms_otp_pattern', 'کد الگوی کد تأیید', 'text'],
            ['sms_notice_pattern', 'کد الگوی اطلاع‌رسانی اشتراک', 'text'],
            ['otp_test_code', 'کد آزمایشی ورود (وقتی پیامک خاموش است؛ خالی = غیرفعال)', 'text'],
        ],
    ],
    'ftp' => [
        'title' => 'میزبان دانلود (FTP)',
        'fields' => [
            ['ftp_enabled', 'آپلود FTP فعال', 'bool'],
            ['ftp_host', 'هاست FTP', 'text', 'hostdl.co'],
            ['ftp_port', 'پورت FTP', 'text', '21'],
            ['ftp_user', 'نام کاربری FTP', 'text', 'hadinet'],
            ['ftp_pass', 'رمز FTP', 'textarea'],
            ['ftp_base_path', 'مسیر پایه در هاست', 'text', '/www/ava'],
            ['dl_public_url', 'آدرس عمومی دانلود', 'text', 'https://dl.netgozar.top/ava'],
        ],
    ],
    'ssl' => [
        'title' => 'SSL و دامنه',
        'fields' => [
            ['ssl_enabled', 'SSL فعال', 'bool'],
            ['ssl_email', 'ایمیل Let’s Encrypt', 'text'],
            ['ssl_domains', 'دامنه‌ها (هر خط یکی)', 'textarea'],
            ['ssl_note', 'یادداشت SSL', 'text'],
        ],
    ],
    'plans' => [
        'title' => 'پلن‌های اشتراک',
        'fields' => [
            ['plan_week', 'یک هفته (تومان)', 'text'],
            ['plan_month', 'یک ماه (تومان)', 'text'],
            ['plan_3month', 'سه ماه (تومان)', 'text'],
            ['plan_6month', 'شش ماه (تومان)', 'text'],
            ['plan_year', 'یک سال (تومان)', 'text'],
        ],
    ],
    'app' => [
        'title' => 'برنامه',
        'fields' => [
            ['app_min_version', 'حداقل نسخهٔ مجاز (versionCode)', 'text', '0'],
            ['app_update_url', 'آدرس نسخهٔ جدید', 'text', 'https://github.com/hadinet1400/nava-player/releases/download/latest/nava-player.apk'],
            ['app_notice_enabled', 'نمایش پیام همگانی', 'bool'],
            ['app_notice', 'متن پیام همگانی', 'textarea'],
            ['support_email', 'ایمیل پشتیبانی', 'text'],
            ['support_bale', 'آیدی بله/پیام‌رسان', 'text'],
        ],
    ],
];

const PLAN_DAYS = ['week' => 7, 'month' => 30, '3month' => 90, '6month' => 180, 'year' => 365];
const PLAN_TITLES = [
    'week' => 'یک هفته',
    'month' => 'یک ماه',
    '3month' => 'سه ماه',
    '6month' => 'شش ماه',
    'year' => 'یک سال',
    'custom' => 'دلخواه',
];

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

$action = $_POST['action'] ?? null;
$error = null;

if ($action === 'login') {
    $user = trim($_POST['username'] ?? '');
    $pass = (string)($_POST['password'] ?? '');
    $stmt = db()->prepare('SELECT id, password_hash FROM admins WHERE username = ?');
    $stmt->execute([$user]);
    $row = $stmt->fetch();
    if ($row && password_verify($pass, $row['password_hash'])) {
        session_regenerate_id(true);
        $_SESSION['admin'] = $user;
        header('Location: ' . strtok($_SERVER['REQUEST_URI'], '?'));
        exit;
    }
    $error = 'نام کاربری یا رمز عبور درست نیست.';
} elseif ($action === 'logout') {
    $_SESSION = [];
    session_destroy();
    header('Location: ' . strtok($_SERVER['REQUEST_URI'], '?'));
    exit;
} elseif ($action === 'save') {
    if (!hash_equals($_SESSION['csrf'] ?? '', $_POST['csrf'] ?? '')) {
        http_response_code(400);
        exit('نشست منقضی شده است؛ دوباره تلاش کنید.');
    }
    $group = $_POST['group'] ?? '';
    if (isset(GROUPS[$group])) {
        $stmt = db()->prepare('INSERT INTO settings (name, value) VALUES (?, ?) ON DUPLICATE KEY UPDATE value = VALUES(value)');
        foreach (GROUPS[$group]['fields'] as $f) {
            $name = $f[0];
            if (!array_key_exists($name, $_POST)) continue;
            $value = $f[2] === 'bool' ? (($_POST[$name] ?? '0') === '1' ? '1' : '0') : trim((string)$_POST[$name]);
            $stmt->execute([$name, $value]);
        }
        $_SESSION['flash'] = 'تنظیمات ذخیره شد.';
        header('Location: ?g=' . urlencode($group));
        exit;
    }
} elseif ($action === 'change_password') {
    if (!hash_equals($_SESSION['csrf'] ?? '', $_POST['csrf'] ?? '')) {
        http_response_code(400);
        exit('نشست منقضی شده است؛ دوباره تلاش کنید.');
    }
    $new = (string)($_POST['new_password'] ?? '');
    if (strlen($new) < 8) {
        $_SESSION['flash_error'] = 'رمز جدید باید حداقل ۸ کاراکتر باشد.';
    } else {
        db()->prepare('UPDATE admins SET password_hash = ? WHERE username = ?')
            ->execute([password_hash($new, PASSWORD_DEFAULT), $_SESSION['admin']]);
        $_SESSION['flash'] = 'رمز عبور تغییر کرد.';
    }
    header('Location: ?g=password');
    exit;
} elseif (in_array($action, ['create_redeem', 'toggle_redeem', 'delete_redeem', 'grant_sub'], true)) {
    if (empty($_SESSION['admin']) || !hash_equals($_SESSION['csrf'] ?? '', $_POST['csrf'] ?? '')) {
        http_response_code(400);
        exit('نشست منقضی شده است؛ دوباره تلاش کنید.');
    }
    $pdo = db();
    if ($action === 'create_redeem') {
        $plan = (string)($_POST['plan'] ?? 'custom');
        if (!isset(PLAN_DAYS[$plan])) $plan = 'custom';
        $days = (int)($_POST['days'] ?? 0);
        if ($days <= 0 && isset(PLAN_DAYS[$plan])) $days = PLAN_DAYS[$plan];
        $maxUses = max(1, (int)($_POST['max_uses'] ?? 1));
        $code = strtoupper(trim((string)($_POST['code'] ?? '')));
        if ($code === '') $code = make_redeem_code();
        $expires = trim((string)($_POST['expires_at'] ?? ''));
        if ($expires !== '' && !preg_match('/^\d{4}-\d{2}-\d{2}$/', $expires)) $expires = '';
        if ($days <= 0) {
            $_SESSION['flash_error'] = 'مدت اشتراک باید حداقل یک روز باشد.';
        } else {
            try {
                $pdo->prepare(
                    'INSERT INTO redeem_codes (code, plan, days, max_uses, used_count, active, expires_at, created_at)
                     VALUES (?, ?, ?, ?, 0, 1, ?, NOW())'
                )->execute([$code, $plan, $days, $maxUses, $expires === '' ? null : $expires . ' 23:59:59']);
                $_SESSION['flash'] = 'کد فعال‌سازی ساخته شد: ' . $code;
            } catch (Throwable $e) {
                $_SESSION['flash_error'] = 'این کد از قبل وجود دارد یا ذخیره نشد.';
            }
        }
    } elseif ($action === 'toggle_redeem') {
        $pdo->prepare('UPDATE redeem_codes SET active = 1 - active WHERE id = ?')
            ->execute([(int)($_POST['id'] ?? 0)]);
        $_SESSION['flash'] = 'وضعیت کد عوض شد.';
    } elseif ($action === 'delete_redeem') {
        $pdo->prepare('DELETE FROM redeem_codes WHERE id = ?')->execute([(int)($_POST['id'] ?? 0)]);
        $_SESSION['flash'] = 'کد حذف شد.';
    } elseif ($action === 'grant_sub') {
        $phone = preg_replace('/[^0-9]/', '', strtr(trim((string)($_POST['phone'] ?? '')), [
            '۰' => '0', '۱' => '1', '۲' => '2', '۳' => '3', '۴' => '4',
            '۵' => '5', '۶' => '6', '۷' => '7', '۸' => '8', '۹' => '9',
        ])) ?? '';
        if (str_starts_with($phone, '98') && strlen($phone) === 12) $phone = '0' . substr($phone, 2);
        if (str_starts_with($phone, '9') && strlen($phone) === 10) $phone = '0' . $phone;
        $plan = (string)($_POST['plan'] ?? 'custom');
        if (!isset(PLAN_DAYS[$plan])) $plan = 'custom';
        $days = (int)($_POST['days'] ?? 0);
        if ($days <= 0 && isset(PLAN_DAYS[$plan])) $days = PLAN_DAYS[$plan];
        $stmt = $pdo->prepare('SELECT id FROM users WHERE phone = ? LIMIT 1');
        $stmt->execute([$phone]);
        $userId = (int)$stmt->fetchColumn();
        if ($userId <= 0) {
            $_SESSION['flash_error'] = 'کاربری با این شماره پیدا نشد.';
        } elseif ($days <= 0) {
            $_SESSION['flash_error'] = 'مدت اشتراک باید حداقل یک روز باشد.';
        } else {
            $stmt = $pdo->prepare('SELECT MAX(expires_at) FROM subscriptions WHERE user_id = ? AND expires_at > NOW()');
            $stmt->execute([$userId]);
            $last = $stmt->fetchColumn();
            $start = $last ? max(time(), strtotime((string)$last)) : time();
            $pdo->prepare(
                'INSERT INTO subscriptions (user_id, plan, days, starts_at, expires_at, source, ref, created_at)
                 VALUES (?, ?, ?, ?, ?, "admin", ?, NOW())'
            )->execute([
                $userId,
                $plan,
                $days,
                date('Y-m-d H:i:s', $start),
                date('Y-m-d H:i:s', $start + $days * 86400),
                'admin:' . ($_SESSION['admin'] ?? ''),
            ]);
            $_SESSION['flash'] = 'اشتراک برای ' . $phone . ' فعال شد.';
        }
    }
    header('Location: ?g=' . urlencode((string)($_POST['back'] ?? 'redeem')));
    exit;
}

$loggedIn = !empty($_SESSION['admin']);
$current = $_GET['g'] ?? 'store';
$pages = array_merge(array_keys(GROUPS), ['users', 'redeem']);
if (!in_array($current, $pages, true)) $current = 'store';
$s = $loggedIn ? settings() : [];
?><!doctype html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>پنل آوا پلیر</title>
<style>
  :root { color-scheme: dark; }
  * { box-sizing: border-box; }
  body { margin: 0; font-family: Tahoma, sans-serif; background: #0b0d12; color: #e8eaf0; }
  header { display: flex; align-items: center; gap: 12px; padding: 14px 20px; background: #12151d; border-bottom: 1px solid #242938; }
  header h1 { font-size: 18px; margin: 0; flex: 1; }
  nav { display: flex; flex-wrap: wrap; gap: 8px; padding: 12px 20px; background: #10131a; border-bottom: 1px solid #242938; }
  nav a { padding: 8px 14px; border-radius: 10px; color: #cfd4e0; text-decoration: none; background: #1a1f2b; }
  nav a.on { background: #2f6bff; color: #fff; }
  main { max-width: 860px; margin: 0 auto; padding: 20px; }
  .card { background: #141824; border: 1px solid #242938; border-radius: 14px; padding: 18px; }
  label { display: block; margin: 14px 0 6px; font-size: 14px; color: #cfd4e0; }
  input[type=text], input[type=password], textarea, select { width: 100%; padding: 10px 12px; border-radius: 10px; border: 1px solid #2b3245; background: #0d1017; color: #e8eaf0; font-family: inherit; font-size: 14px; }
  textarea { min-height: 90px; resize: vertical; }
  .row { display: flex; align-items: center; gap: 8px; margin-top: 14px; }
  button { padding: 10px 18px; border: 0; border-radius: 10px; background: #2f6bff; color: #fff; font-family: inherit; font-size: 14px; cursor: pointer; }
  button.ghost { background: #1a1f2b; color: #cfd4e0; }
  .flash { background: #153a2a; border: 1px solid #1f6b47; padding: 10px 14px; border-radius: 10px; margin-bottom: 14px; }
  .flash.err { background: #3a1515; border-color: #6b1f1f; }
  .hint { font-size: 12px; color: #8890a5; margin-top: 4px; }
  .login { max-width: 360px; margin: 12vh auto; }
  table { width: 100%; border-collapse: collapse; font-size: 13px; margin-top: 10px; }
  th, td { text-align: right; padding: 8px 6px; border-bottom: 1px solid #242938; }
  th { color: #8890a5; font-weight: normal; }
  .pill { display: inline-block; padding: 2px 8px; border-radius: 99px; font-size: 11px; }
  .pill.ok { background: #153a2a; color: #7ee2a8; }
  .pill.off { background: #3a1515; color: #f29a9a; }
  .inline { display: inline; }
  button.small { padding: 6px 10px; font-size: 12px; }
  .grid2 { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
</style>
</head>
<body>
<?php if (!$loggedIn): ?>
  <main class="login">
    <div class="card">
      <h1 style="font-size:20px;margin-top:0">ورود به پنل آوا پلیر</h1>
      <?php if ($error): ?><div class="flash err"><?= h($error) ?></div><?php endif; ?>
      <form method="post">
        <input type="hidden" name="action" value="login">
        <label>نام کاربری</label>
        <input type="text" name="username" value="hadinet" required autocomplete="username">
        <label>رمز عبور</label>
        <input type="password" name="password" required autocomplete="current-password">
        <div class="row"><button type="submit">ورود</button></div>
      </form>
    </div>
  </main>
<?php else: ?>
  <header>
    <h1>پنل مدیریت آوا پلیر</h1>
    <form method="post"><input type="hidden" name="action" value="logout"><button class="ghost">خروج</button></form>
  </header>
  <nav>
    <?php foreach (GROUPS as $key => $g): ?>
      <a class="<?= $current === $key ? 'on' : '' ?>" href="?g=<?= h($key) ?>"><?= h($g['title']) ?></a>
    <?php endforeach; ?>
    <a class="<?= $current === 'users' ? 'on' : '' ?>" href="?g=users">کاربران و اشتراک‌ها</a>
    <a class="<?= $current === 'redeem' ? 'on' : '' ?>" href="?g=redeem">کدهای فعال‌سازی</a>
    <a class="<?= $current === 'password' ? 'on' : '' ?>" href="?g=password">تغییر رمز</a>
  </nav>
  <main>
    <?php if (!empty($_SESSION['flash'])): ?>
      <div class="flash"><?= h($_SESSION['flash']) ?></div>
      <?php unset($_SESSION['flash']); ?>
    <?php endif; ?>
    <?php if (!empty($_SESSION['flash_error'])): ?>
      <div class="flash err"><?= h($_SESSION['flash_error']) ?></div>
      <?php unset($_SESSION['flash_error']); ?>
    <?php endif; ?>

    <?php if ($current === 'password'): ?>
      <div class="card">
        <form method="post">
          <input type="hidden" name="action" value="change_password">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
          <label>رمز عبور جدید</label>
          <input type="password" name="new_password" required minlength="8" autocomplete="new-password">
          <div class="row"><button type="submit">تغییر رمز</button></div>
        </form>
      </div>
    <?php elseif ($current === 'users'):
      $users = db()->query(
        'SELECT u.id, u.phone, u.name, u.created_at, u.last_login_at,
                (SELECT MAX(s.expires_at) FROM subscriptions s
                  WHERE s.user_id = u.id AND s.expires_at > NOW()) AS active_until
           FROM users u ORDER BY u.id DESC LIMIT 200'
      )->fetchAll();
      $subs = db()->query(
        'SELECT s.plan, s.days, s.starts_at, s.expires_at, s.source, u.phone
           FROM subscriptions s JOIN users u ON u.id = s.user_id
          ORDER BY s.id DESC LIMIT 50'
      )->fetchAll();
    ?>
      <div class="card">
        <h2 style="margin-top:0;font-size:16px">اهدای اشتراک</h2>
        <form method="post">
          <input type="hidden" name="action" value="grant_sub">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
          <input type="hidden" name="back" value="users">
          <div class="grid2">
            <div>
              <label>شماره موبایل کاربر (مثل 09123456789)</label>
              <input type="text" name="phone" required dir="ltr">
            </div>
            <div>
              <label>پلن</label>
              <select name="plan">
                <?php foreach (PLAN_TITLES as $pk => $pv): ?>
                  <option value="<?= h($pk) ?>"><?= h($pv) ?></option>
                <?php endforeach; ?>
              </select>
            </div>
            <div>
              <label>مدت (روز) — ۰ یعنی مدت پلن</label>
              <input type="text" name="days" value="0" dir="ltr">
            </div>
          </div>
          <div class="row"><button type="submit">فعال کردن اشتراک</button></div>
        </form>
      </div>

      <div class="card" style="margin-top:16px">
        <h2 style="margin-top:0;font-size:16px">کاربران (<?= count($users) ?>)</h2>
        <?php if (!$users): ?>
          <p class="hint">هنوز کاربری ثبت نشده است.</p>
        <?php else: ?>
          <table>
            <tr><th>#</th><th>موبایل</th><th>نام</th><th>عضویت</th><th>اشتراک</th></tr>
            <?php foreach ($users as $u): ?>
              <tr>
                <td><?= (int)$u['id'] ?></td>
                <td dir="ltr"><?= h($u['phone']) ?></td>
                <td><?= h($u['name'] !== '' ? $u['name'] : '—') ?></td>
                <td><?= h(substr((string)$u['created_at'], 0, 10)) ?></td>
                <td>
                  <?php if ($u['active_until']): ?>
                    <span class="pill ok">تا <?= h(substr((string)$u['active_until'], 0, 16)) ?></span>
                  <?php else: ?>
                    <span class="pill off">ندارد</span>
                  <?php endif; ?>
                </td>
              </tr>
            <?php endforeach; ?>
          </table>
        <?php endif; ?>
      </div>

      <div class="card" style="margin-top:16px">
        <h2 style="margin-top:0;font-size:16px">آخرین اشتراک‌ها</h2>
        <?php if (!$subs): ?>
          <p class="hint">هنوز اشتراکی ثبت نشده است.</p>
        <?php else: ?>
          <table>
            <tr><th>موبایل</th><th>پلن</th><th>روز</th><th>شروع</th><th>پایان</th><th>منبع</th></tr>
            <?php foreach ($subs as $row): ?>
              <tr>
                <td dir="ltr"><?= h($row['phone']) ?></td>
                <td><?= h(PLAN_TITLES[$row['plan']] ?? $row['plan']) ?></td>
                <td><?= (int)$row['days'] ?></td>
                <td><?= h(substr((string)$row['starts_at'], 0, 10)) ?></td>
                <td><?= h(substr((string)$row['expires_at'], 0, 10)) ?></td>
                <td><?= h($row['source']) ?></td>
              </tr>
            <?php endforeach; ?>
          </table>
        <?php endif; ?>
      </div>

    <?php elseif ($current === 'redeem'):
      $codes = db()->query('SELECT * FROM redeem_codes ORDER BY id DESC LIMIT 200')->fetchAll();
    ?>
      <div class="card">
        <h2 style="margin-top:0;font-size:16px">ساخت کد فعال‌سازی</h2>
        <form method="post">
          <input type="hidden" name="action" value="create_redeem">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
          <input type="hidden" name="back" value="redeem">
          <div class="grid2">
            <div>
              <label>کد (خالی = ساخت خودکار)</label>
              <input type="text" name="code" placeholder="AVA-XXXX-XXXX" dir="ltr">
            </div>
            <div>
              <label>پلن</label>
              <select name="plan">
                <?php foreach (PLAN_TITLES as $pk => $pv): ?>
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
              <input type="text" name="expires_at" placeholder="" dir="ltr">
            </div>
          </div>
          <div class="row"><button type="submit">ساخت کد</button></div>
        </form>
      </div>

      <div class="card" style="margin-top:16px">
        <h2 style="margin-top:0;font-size:16px">کدها (<?= count($codes) ?>)</h2>
        <?php if (!$codes): ?>
          <p class="hint">هنوز کدی ساخته نشده است.</p>
        <?php else: ?>
          <table>
            <tr><th>کد</th><th>پلن</th><th>روز</th><th>استفاده</th><th>وضعیت</th><th>انقضا</th><th></th></tr>
            <?php foreach ($codes as $c):
              $isActive = (int)$c['active'] === 1;
              $full = (int)$c['used_count'] >= (int)$c['max_uses'];
              $expired = $c['expires_at'] !== null && strtotime((string)$c['expires_at']) < time();
            ?>
              <tr>
                <td dir="ltr" style="font-weight:bold"><?= h($c['code']) ?></td>
                <td><?= h(PLAN_TITLES[$c['plan']] ?? $c['plan']) ?></td>
                <td><?= (int)$c['days'] ?></td>
                <td><?= (int)$c['used_count'] ?>/<?= (int)$c['max_uses'] ?></td>
                <td>
                  <?php if (!$isActive): ?><span class="pill off">غیرفعال</span>
                  <?php elseif ($expired): ?><span class="pill off">منقضی</span>
                  <?php elseif ($full): ?><span class="pill off">پر شده</span>
                  <?php else: ?><span class="pill ok">فعال</span><?php endif; ?>
                </td>
                <td dir="ltr"><?= h($c['expires_at'] ? substr((string)$c['expires_at'], 0, 10) : '—') ?></td>
                <td style="white-space:nowrap">
                  <form method="post" class="inline">
                    <input type="hidden" name="action" value="toggle_redeem">
                    <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                    <input type="hidden" name="id" value="<?= (int)$c['id'] ?>">
                    <input type="hidden" name="back" value="redeem">
                    <button class="ghost small" type="submit"><?= $isActive ? 'غیرفعال' : 'فعال' ?></button>
                  </form>
                  <form method="post" class="inline" onsubmit="return confirm('این کد حذف شود؟')">
                    <input type="hidden" name="action" value="delete_redeem">
                    <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
                    <input type="hidden" name="id" value="<?= (int)$c['id'] ?>">
                    <input type="hidden" name="back" value="redeem">
                    <button class="ghost small" type="submit">حذف</button>
                  </form>
                </td>
              </tr>
            <?php endforeach; ?>
          </table>
        <?php endif; ?>
      </div>

    <?php else:
      $group = GROUPS[$current]; ?>
      <div class="card">
        <form method="post">
          <input type="hidden" name="action" value="save">
          <input type="hidden" name="group" value="<?= h($current) ?>">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
          <?php foreach ($group['fields'] as $f):
            [$name, $label, $type] = $f;
            $default = $f[3] ?? '';
            $value = $s[$name] ?? $default;
            if ($type === 'bool'): ?>
              <div class="row">
                <input type="hidden" name="<?= h($name) ?>" value="0">
                <input type="checkbox" id="<?= h($name) ?>" name="<?= h($name) ?>" value="1" <?= ($value === '1') ? 'checked' : '' ?>>
                <label for="<?= h($name) ?>" style="margin:0"><?= h($label) ?></label>
              </div>
            <?php elseif ($type === 'select'): ?>
              <label><?= h($label) ?></label>
              <select name="<?= h($name) ?>">
                <?php foreach ($f[3] as $ok => $ov): ?>
                  <option value="<?= h($ok) ?>" <?= ($value === $ok) ? 'selected' : '' ?>><?= h($ov) ?></option>
                <?php endforeach; ?>
              </select>
            <?php elseif ($type === 'textarea'): ?>
              <label><?= h($label) ?></label>
              <textarea name="<?= h($name) ?>" dir="ltr"><?= h($value) ?></textarea>
            <?php else: ?>
              <label><?= h($label) ?></label>
              <input type="text" name="<?= h($name) ?>" value="<?= h($value) ?>" dir="auto">
            <?php endif;
          endforeach; ?>
          <div class="row"><button type="submit">ذخیره</button></div>
        </form>
      </div>
    <?php endif; ?>
  </main>
<?php endif; ?>
</body>
</html>
