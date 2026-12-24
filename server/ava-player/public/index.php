<?php
// AVA Player public API — https://ava.signalmajazi.ir
declare(strict_types=1);

require __DIR__ . '/../config.php';

header('Content-Type: application/json; charset=utf-8');
header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Content-Type, Authorization');
header('Access-Control-Allow-Methods: GET, POST, OPTIONS');
if (($_SERVER['REQUEST_METHOD'] ?? 'GET') === 'OPTIONS') {
    http_response_code(204);
    exit;
}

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

function settings(bool $fresh = false): array {
    static $out = null;
    if ($out === null || $fresh) {
        $out = [];
        foreach (db()->query('SELECT name, value FROM settings') as $row) {
            $out[$row['name']] = $row['value'];
        }
    }
    return $out;
}

function setting(string $key, string $default = ''): string {
    $s = settings();
    return isset($s[$key]) && $s[$key] !== '' ? (string)$s[$key] : $default;
}

function flag(string $key): bool {
    return setting($key) === '1';
}

function respond(array $data, int $status = 200): never {
    http_response_code($status);
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function fail(string $error, string $message, int $status = 400): never {
    respond(['ok' => false, 'error' => $error, 'message' => $message], $status);
}

function body(): array {
    $raw = file_get_contents('php://input');
    if (is_string($raw) && trim($raw) !== '') {
        $json = json_decode($raw, true);
        if (is_array($json)) return $json;
    }
    return $_POST;
}

function to_english_digits(string $s): string {
    return strtr($s, [
        '۰' => '0', '۱' => '1', '۲' => '2', '۳' => '3', '۴' => '4',
        '۵' => '5', '۶' => '6', '۷' => '7', '۸' => '8', '۹' => '9',
        '٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4',
        '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9',
    ]);
}

function normalize_phone(string $raw): ?string {
    $digits = preg_replace('/[^0-9]/', '', to_english_digits($raw)) ?? '';
    if (str_starts_with($digits, '0098')) {
        $digits = '0' . substr($digits, 4);
    } elseif (str_starts_with($digits, '98') && strlen($digits) === 12) {
        $digits = '0' . substr($digits, 2);
    } elseif (str_starts_with($digits, '9') && strlen($digits) === 10) {
        $digits = '0' . $digits;
    }
    return preg_match('/^09\d{9}$/', $digits) ? $digits : null;
}

function format_price(int $price): string {
    if ($price <= 0) return 'رایگان';
    return number_format($price) . ' تومان';
}

/* ---------------- plans ---------------- */

function plan_defs(): array {
    return [
        'week' => ['title' => 'یک هفته', 'days' => 7, 'field' => 'plan_week', 'bazaar' => 'week'],
        'month' => ['title' => 'یک ماه', 'days' => 30, 'field' => 'plan_month', 'bazaar' => 'month'],
        '3month' => ['title' => 'سه ماه', 'days' => 90, 'field' => 'plan_3month', 'bazaar' => '3month'],
        '6month' => ['title' => 'شش ماه', 'days' => 180, 'field' => 'plan_6month', 'bazaar' => '6month'],
        'year' => ['title' => 'یک سال', 'days' => 365, 'field' => 'plan_year', 'bazaar' => 'year'],
    ];
}

function bazaar_products(): array {
    $decoded = json_decode(setting('bazaar_products_json', '{}'), true);
    return is_array($decoded) ? $decoded : [];
}

function plans(): array {
    $s = settings();
    $bazaar = bazaar_products();
    $myketProduct = setting('myket_product_id', 'avapro');
    $out = [];
    foreach (plan_defs() as $id => $def) {
        $raw = (string)($s[$def['field']] ?? '');
        $price = (int)preg_replace('/[^0-9]/', '', to_english_digits($raw));
        $bProduct = $bazaar[$def['bazaar']] ?? ($bazaar[$id] ?? '');
        if (is_array($bProduct)) $bProduct = $bProduct['product_id'] ?? '';
        $out[] = [
            'id' => $id,
            'title' => $def['title'],
            'days' => $def['days'],
            'price' => $price,
            'price_text' => format_price($price),
            'product_myket' => $myketProduct,
            'product_bazaar' => (string)$bProduct,
        ];
    }
    return $out;
}

function plan_by_id(string $id): ?array {
    foreach (plans() as $plan) {
        if ($plan['id'] === $id) return $plan;
    }
    return null;
}

/* ---------------- SMS (ippanel) ---------------- */

function send_pattern_sms(string $phone, string $pattern, array $variable): bool {
    $key = trim(setting('sms_api_key'));
    $sender = trim(setting('sms_sender'));
    if ($key === '' || $pattern === '') return false;
    $payload = json_encode([
        'code' => $pattern,
        'sender' => $sender,
        'recipient' => ['+98' . substr($phone, 1)],
        'variable' => $variable,
    ], JSON_UNESCAPED_UNICODE);
    $url = 'https://api2.ippanel.com/api/v1/sms/pattern/normal/send';
    if (function_exists('curl_init')) {
        $ch = curl_init($url);
        curl_setopt_array($ch, [
            CURLOPT_POST => true,
            CURLOPT_POSTFIELDS => $payload,
            CURLOPT_HTTPHEADER => ['Content-Type: application/json', 'apikey: ' . $key],
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_CONNECTTIMEOUT => 8,
            CURLOPT_TIMEOUT => 12,
        ]);
        $result = curl_exec($ch);
        $status = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
        curl_close($ch);
        if ($result === false) error_log('ava sms: ' . curl_error($ch));
        return $status >= 200 && $status < 300;
    }
    $ctx = stream_context_create([
        'http' => [
            'method' => 'POST',
            'header' => "Content-Type: application/json\r\napikey: " . $key . "\r\n",
            'content' => $payload,
            'timeout' => 12,
            'ignore_errors' => true,
        ],
    ]);
    $result = @file_get_contents($url, false, $ctx);
    if ($result === false) return false;
    $status = 0;
    if (isset($http_response_header[0]) && preg_match('/\s(\d{3})\s/', $http_response_header[0], $m)) {
        $status = (int)$m[1];
    }
    return $status >= 200 && $status < 300;
}

function send_otp_sms(string $phone, string $code): bool {
    $pattern = trim(setting('sms_otp_pattern'));
    return send_pattern_sms($phone, $pattern, ['code' => $code]);
}

/* ---------------- auth ---------------- */

function bearer_token(): ?string {
    $header = $_SERVER['HTTP_AUTHORIZATION'] ?? '';
    if ($header === '' && function_exists('getallheaders')) {
        foreach (getallheaders() as $k => $v) {
            if (strtolower($k) === 'authorization') $header = $v;
        }
    }
    if (preg_match('/Bearer\s+(.+)/i', trim($header), $m)) return trim($m[1]);
    return null;
}

function current_user(): ?array {
    $token = bearer_token();
    if ($token === null || strlen($token) < 20) return null;
    $hash = hash('sha256', $token);
    $stmt = db()->prepare(
        'SELECT u.id, u.phone, u.name, u.created_at, s.expires_at
         FROM sessions s JOIN users u ON u.id = s.user_id
         WHERE s.token_hash = ? AND s.expires_at > NOW() LIMIT 1'
    );
    $stmt->execute([$hash]);
    $row = $stmt->fetch();
    return $row ?: null;
}

function require_user(): array {
    $user = current_user();
    if ($user === null) fail('unauthorized', 'ابتدا وارد حساب شوید.', 401);
    return $user;
}

function subscription_state(int $userId): array {
    $stmt = db()->prepare(
        'SELECT plan, days, starts_at, expires_at
         FROM subscriptions
         WHERE user_id = ? AND expires_at > NOW()
         ORDER BY expires_at DESC LIMIT 1'
    );
    $stmt->execute([$userId]);
    $row = $stmt->fetch();
    if (!$row) {
        return [
            'active' => false,
            'plan' => null,
            'plan_title' => null,
            'expires_at' => null,
            'expires_at_ms' => 0,
            'days_left' => 0,
        ];
    }
    $expiresMs = strtotime($row['expires_at'] . ' UTC') * 1000;
    $daysLeft = (int)ceil((strtotime($row['expires_at'] . ' UTC') - time()) / 86400);
    $plan = plan_by_id($row['plan']);
    return [
        'active' => true,
        'plan' => $row['plan'],
        'plan_title' => $plan['title'] ?? $row['plan'],
        'expires_at' => $row['expires_at'],
        'expires_at_ms' => $expiresMs,
        'days_left' => max(0, $daysLeft),
    ];
}

function grant_subscription(int $userId, string $plan, int $days, string $source, string $ref = ''): array {
    $pdo = db();
    $stmt = $pdo->prepare(
        'SELECT MAX(expires_at) AS last_expiry FROM subscriptions WHERE user_id = ? AND expires_at > NOW()'
    );
    $stmt->execute([$userId]);
    $last = $stmt->fetchColumn();
    $startTs = $last ? strtotime((string)$last) : time();
    if ($startTs < time()) $startTs = time();
    $endTs = $startTs + max(1, $days) * 86400;
    $stmt = $pdo->prepare(
        'INSERT INTO subscriptions (user_id, plan, days, starts_at, expires_at, source, ref, created_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, NOW())'
    );
    $stmt->execute([
        $userId,
        $plan,
        max(1, $days),
        date('Y-m-d H:i:s', $startTs),
        date('Y-m-d H:i:s', $endTs),
        $source,
        $ref,
    ]);
    return subscription_state($userId);
}

function user_public(array $user): array {
    return [
        'id' => (int)$user['id'],
        'phone' => $user['phone'],
        'name' => (string)($user['name'] ?? ''),
        'created_at' => $user['created_at'] ?? null,
    ];
}

function emit_session(int $userId): array {
    $token = bin2hex(random_bytes(32));
    $stmt = db()->prepare(
        'INSERT INTO sessions (user_id, token_hash, expires_at, created_at)
         VALUES (?, ?, DATE_ADD(NOW(), INTERVAL 90 DAY), NOW())'
    );
    $stmt->execute([$userId, hash('sha256', $token)]);
    return ['token' => $token];
}

/* ---------------- purchase verification (store flavors) ---------------- */

function verify_signed_payload(string $token, string $publicKeyPem): ?array {
    // Bazaar / Myket purchase tokens are "<base64 payload>.<base64 signature>".
    $parts = explode('.', trim($token));
    if (count($parts) < 2) return null;
    $payloadB64 = $parts[0];
    $signatureB64 = end($parts);
    $payload = base64_decode(strtr($payloadB64, '-_', '+/'), true);
    $signature = base64_decode(strtr($signatureB64, '-_', '+/'), true);
    if ($payload === false || $signature === false || $publicKeyPem === '') return null;
    $key = openssl_pkey_get_public($publicKeyPem);
    if ($key === false) return null;
    foreach ([OPENSSL_ALGO_SHA256, OPENSSL_ALGO_SHA1] as $algo) {
        if (openssl_verify($payload, $signature, $key, $algo) === 1) {
            $data = json_decode($payload, true);
            return is_array($data) ? $data : null;
        }
    }
    return null;
}

/* ---------------- routing ---------------- */

$path = parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH) ?: '/';
$method = $_SERVER['REQUEST_METHOD'] ?? 'GET';

if ($path === '/' && $method === 'GET') {
    header('Content-Type: text/html; charset=utf-8');
    echo '<!doctype html><html lang="fa" dir="rtl"><head><meta charset="utf-8">'
        . '<meta name="viewport" content="width=device-width, initial-scale=1">'
        . '<title>آوا پلیر · AVA API</title>'
        . '<style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;'
        . 'font-family:Tahoma,sans-serif;background:#0b0d12;color:#e8eaf0;text-align:center}'
        . 'main{max-width:420px;padding:28px}a{color:#6c9cff}</style></head><body><main>'
        . '<h1>آوا پلیر</h1><p>سرویس API فعال است.</p>'
        . '<p><a href="/api/health">/api/health</a></p></main></body></html>';
    exit;
}

if ($path === '/api/config' && $method === 'GET') {
    $s = settings();
    $on = fn(string $k): bool => ($s[$k] ?? '0') === '1';
    respond([
        'ok' => true,
        'app' => [
            'min_version' => (int)($s['app_min_version'] ?? 0),
            'update_url' => $s['app_update_url'] ?? '',
            'notice' => $s['app_notice'] ?? '',
            'notice_enabled' => $on('app_notice_enabled'),
        ],
        'billing' => [
            'active_store' => $s['active_store'] ?? 'none',
            'myket' => [
                'enabled' => $on('myket_enabled'),
                'product_id' => $s['myket_product_id'] ?? 'avapro',
                'public_key' => $s['myket_public_key'] ?? '',
            ],
            'bazaar' => [
                'enabled' => $on('bazaar_enabled'),
                'public_key' => $s['bazaar_public_key'] ?? '',
                'products' => bazaar_products() ?: new stdClass(),
            ],
        ],
        'account' => [
            'sms_enabled' => $on('sms_enabled'),
            'login_enabled' => true,
        ],
        'plans' => plans(),
        'support' => [
            'email' => $s['support_email'] ?? '',
            'bale' => $s['support_bale'] ?? '',
        ],
    ]);
}

if ($path === '/api/health') {
    respond(['ok' => true, 'time' => date('c')]);
}

if ($path === '/api/plans' && $method === 'GET') {
    respond(['ok' => true, 'plans' => plans()]);
}

if ($path === '/api/auth/request-code' && $method === 'POST') {
    $in = body();
    $phone = normalize_phone((string)($in['phone'] ?? ''));
    if ($phone === null) fail('invalid_phone', 'شمارهٔ موبایل درست وارد کن (مثل ۰۹۱۲۳۴۵۶۷۸۹).');

    $pdo = db();
    $ip = $_SERVER['REMOTE_ADDR'] ?? '0.0.0.0';
    $stmt = $pdo->prepare('SELECT COUNT(*) FROM otp_codes WHERE phone = ? AND created_at > DATE_SUB(NOW(), INTERVAL 1 HOUR)');
    $stmt->execute([$phone]);
    if ((int)$stmt->fetchColumn() >= 5) {
        fail('too_many', 'تعداد درخواست‌ها زیاد بود؛ یک ساعت دیگر دوباره تلاش کن.', 429);
    }
    $stmt = $pdo->prepare('SELECT COUNT(*) FROM otp_codes WHERE ip = ? AND created_at > DATE_SUB(NOW(), INTERVAL 1 HOUR)');
    $stmt->execute([$ip]);
    if ((int)$stmt->fetchColumn() >= 20) {
        fail('too_many', 'تعداد درخواست‌ها زیاد بود؛ کمی بعد دوباره تلاش کن.', 429);
    }

    $testCode = trim(setting('otp_test_code'));
    $useSms = flag('sms_enabled') && trim(setting('sms_api_key')) !== '' &&
        trim(setting('sms_otp_pattern')) !== '';
    if (!$useSms && $testCode === '') {
        fail('sms_disabled', 'ورود پیامکی هنوز فعال نشده است؛ کمی بعد دوباره سر بزن.', 503);
    }

    $code = $testCode !== '' ? $testCode : (string)random_int(100000, 999999);
    if ($useSms && $testCode === '') {
        if (!send_otp_sms($phone, $code)) {
            fail('sms_failed', 'ارسال پیامک ممکن نشد؛ کمی بعد دوباره تلاش کن.', 502);
        }
    }
    $pdo->prepare('DELETE FROM otp_codes WHERE phone = ? AND (expires_at < DATE_SUB(NOW(), INTERVAL 1 DAY) OR created_at < DATE_SUB(NOW(), INTERVAL 1 DAY))')
        ->execute([$phone]);
    $stmt = $pdo->prepare(
        'INSERT INTO otp_codes (phone, code_hash, expires_at, attempts, created_at, ip)
         VALUES (?, ?, DATE_ADD(NOW(), INTERVAL 120 SECOND), 0, NOW(), ?)'
    );
    $stmt->execute([$phone, hash('sha256', $code), $ip]);
    respond(['ok' => true, 'expires_in' => 120, 'message' => 'کد تأیید پیامک شد.']);
}

if ($path === '/api/auth/verify-code' && $method === 'POST') {
    $in = body();
    $phone = normalize_phone((string)($in['phone'] ?? ''));
    $code = preg_replace('/[^0-9]/', '', to_english_digits((string)($in['code'] ?? ''))) ?? '';
    if ($phone === null) fail('invalid_phone', 'شمارهٔ موبایل درست نیست.');
    if (strlen($code) < 4) fail('invalid_code', 'کد تأیید را کامل وارد کن.');

    $pdo = db();
    $stmt = $pdo->prepare(
        'SELECT id, code_hash, attempts, (expires_at > NOW()) AS valid
         FROM otp_codes WHERE phone = ? ORDER BY id DESC LIMIT 1'
    );
    $stmt->execute([$phone]);
    $otp = $stmt->fetch();
    if (!$otp || !$otp['valid']) {
        fail('code_expired', 'کد منقضی شده؛ دوباره کد بگیر.');
    }
    if ((int)$otp['attempts'] >= 5) {
        $pdo->prepare('DELETE FROM otp_codes WHERE id = ?')->execute([$otp['id']]);
        fail('too_many_attempts', 'تلاش‌های اشتباه زیاد شد؛ کد تازه بگیر.');
    }
    if (!hash_equals($otp['code_hash'], hash('sha256', $code))) {
        $pdo->prepare('UPDATE otp_codes SET attempts = attempts + 1 WHERE id = ?')->execute([$otp['id']]);
        fail('wrong_code', 'کد تأیید درست نیست.');
    }
    $pdo->prepare('DELETE FROM otp_codes WHERE id = ?')->execute([$otp['id']]);

    $stmt = $pdo->prepare('SELECT id, phone, name, created_at FROM users WHERE phone = ? LIMIT 1');
    $stmt->execute([$phone]);
    $user = $stmt->fetch();
    if (!$user) {
        $pdo->prepare('INSERT INTO users (phone, name, created_at, last_login_at) VALUES (?, ?, NOW(), NOW())')
            ->execute([$phone, '']);
        $stmt->execute([$phone]);
        $user = $stmt->fetch();
    } else {
        $pdo->prepare('UPDATE users SET last_login_at = NOW() WHERE id = ?')->execute([$user['id']]);
    }
    $session = emit_session((int)$user['id']);
    respond([
        'ok' => true,
        'token' => $session['token'],
        'user' => user_public($user),
        'subscription' => subscription_state((int)$user['id']),
    ]);
}

if ($path === '/api/auth/logout' && $method === 'POST') {
    $token = bearer_token();
    if ($token !== null) {
        db()->prepare('DELETE FROM sessions WHERE token_hash = ?')->execute([hash('sha256', $token)]);
    }
    respond(['ok' => true]);
}

if ($path === '/api/me' && $method === 'GET') {
    $user = require_user();
    respond([
        'ok' => true,
        'user' => user_public($user),
        'subscription' => subscription_state((int)$user['id']),
    ]);
}

if ($path === '/api/me/update' && $method === 'POST') {
    $user = require_user();
    $in = body();
    $name = trim((string)($in['name'] ?? ''));
    $name = preg_replace('/\s+/u', ' ', $name) ?? '';
    if (mb_strlen($name) > 60) $name = mb_substr($name, 0, 60);
    db()->prepare('UPDATE users SET name = ? WHERE id = ?')->execute([$name, $user['id']]);
    $user['name'] = $name;
    respond(['ok' => true, 'user' => user_public($user)]);
}

if ($path === '/api/me/delete' && $method === 'POST') {
    $user = require_user();
    $id = (int)$user['id'];
    $pdo = db();
    foreach (['sessions', 'subscriptions', 'purchases'] as $table) {
        $pdo->prepare("DELETE FROM $table WHERE user_id = ?")->execute([$id]);
    }
    $pdo->prepare('DELETE FROM users WHERE id = ?')->execute([$id]);
    respond(['ok' => true]);
}

if ($path === '/api/subscription/history' && $method === 'GET') {
    $user = require_user();
    $stmt = db()->prepare(
        'SELECT plan, days, starts_at, expires_at, source, created_at
         FROM subscriptions WHERE user_id = ? ORDER BY id DESC LIMIT 30'
    );
    $stmt->execute([$user['id']]);
    $items = array_map(static function (array $row): array {
        $plan = plan_by_id($row['plan']);
        return [
            'plan' => $row['plan'],
            'plan_title' => $plan['title'] ?? $row['plan'],
            'days' => (int)$row['days'],
            'starts_at' => $row['starts_at'],
            'expires_at' => $row['expires_at'],
            'source' => $row['source'],
            'created_at' => $row['created_at'],
        ];
    }, $stmt->fetchAll());
    respond(['ok' => true, 'items' => $items]);
}

if ($path === '/api/subscription/redeem' && $method === 'POST') {
    $user = require_user();
    $in = body();
    $code = strtoupper(trim((string)($in['code'] ?? '')));
    if ($code === '') fail('invalid_code', 'کد فعال‌سازی را وارد کن.');
    $pdo = db();
    $stmt = $pdo->prepare('SELECT * FROM redeem_codes WHERE code = ? LIMIT 1');
    $stmt->execute([$code]);
    $row = $stmt->fetch();
    if (!$row || (int)$row['active'] !== 1) {
        fail('code_not_found', 'این کد فعال‌سازی معتبر نیست.');
    }
    if ($row['expires_at'] !== null && strtotime($row['expires_at']) < time()) {
        fail('code_expired', 'مدت اعتبار این کد تمام شده است.');
    }
    if ((int)$row['used_count'] >= (int)$row['max_uses']) {
        fail('code_used', 'ظرفیت استفاده از این کد تمام شده است.');
    }
    $plan = $row['plan'] ?: 'custom';
    $days = (int)$row['days'] > 0 ? (int)$row['days'] : (plan_by_id($plan)['days'] ?? 0);
    if ($days <= 0) {
        fail('invalid_code', 'این کد فعال‌سازی معتبر نیست.');
    }
    $used = $pdo->prepare(
        'UPDATE redeem_codes SET used_count = used_count + 1
         WHERE id = ? AND used_count < max_uses AND active = 1'
    );
    $used->execute([$row['id']]);
    if ($used->rowCount() === 0) fail('code_used', 'ظرفیت استفاده از این کد تمام شده است.');
    $state = grant_subscription((int)$user['id'], $plan, $days, 'redeem', 'code:' . $row['id']);
    respond([
        'ok' => true,
        'message' => 'اشتراک فعال شد.',
        'subscription' => $state,
    ]);
}

if ($path === '/api/subscription/verify' && $method === 'POST') {
    $user = require_user();
    $in = body();
    $store = strtolower(trim((string)($in['store'] ?? '')));
    $token = trim((string)($in['token'] ?? ''));
    $productId = trim((string)($in['product_id'] ?? ''));
    if (!in_array($store, ['myket', 'bazaar'], true) || $token === '') {
        fail('invalid_request', 'اطلاعات خرید کامل نیست.');
    }
    if (!flag($store . '_enabled')) {
        fail('store_disabled', 'فروشگاه هنوز فعال نشده است.', 503);
    }
    $publicKey = trim(setting($store . '_public_key'));
    $payload = verify_signed_payload($token, $publicKey);
    if ($payload === null) {
        fail('verify_failed', 'تأیید خرید ممکن نشد؛ رسید خرید بررسی نشد.', 422);
    }
    $signedProduct = (string)($payload['productId'] ?? $payload['product_id'] ?? '');
    $purchaseState = $payload['purchaseState'] ?? $payload['purchase_state'] ?? 0;
    if ($signedProduct === '' || ($purchaseState !== 0 && $purchaseState !== '0' && $purchaseState !== false)) {
        fail('verify_failed', 'خرید معتبر نیست.', 422);
    }
    $matched = null;
    foreach (plans() as $plan) {
        $storeProduct = $store === 'myket' ? $plan['product_myket'] : $plan['product_bazaar'];
        if ($storeProduct !== '' && $storeProduct === $signedProduct) {
            $matched = $plan;
            break;
        }
    }
    if ($matched === null) {
        fail('unknown_product', 'این محصول به هیچ پلنی مربوط نیست.', 422);
    }
    $ref = hash('sha256', $store . ':' . $token);
    $pdo = db();
    $stmt = $pdo->prepare('SELECT id FROM purchases WHERE ref = ? LIMIT 1');
    $stmt->execute([$ref]);
    if ($stmt->fetch()) {
        respond(['ok' => true, 'already' => true, 'subscription' => subscription_state((int)$user['id'])]);
    }
    $pdo->prepare(
        'INSERT INTO purchases (user_id, store, product_id, ref, plan, amount, status, created_at, verified_at)
         VALUES (?, ?, ?, ?, ?, ?, "verified", NOW(), NOW())'
    )->execute([$user['id'], $store, $signedProduct, $ref, $matched['id'], $matched['price']]);
    $state = grant_subscription((int)$user['id'], $matched['id'], (int)$matched['days'], $store, $ref);
    respond(['ok' => true, 'subscription' => $state]);
}

http_response_code(404);
echo json_encode(['ok' => false, 'error' => 'not_found']);
