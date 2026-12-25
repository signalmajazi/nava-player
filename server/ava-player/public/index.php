<?php
// AVA Player public API — https://ava.signalmajazi.ir
declare(strict_types=1);

require __DIR__ . '/../config.php';
require __DIR__ . '/../common.php';

header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('Cache-Control: no-store, max-age=0');
header('Referrer-Policy: no-referrer');

function json_404(): never {
    http_response_code(404);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode(['ok' => false, 'error' => 'not_found']);
    exit;
}

/* Only the Android app knows the client key header (also enforced in nginx).
   Everyone else just sees a plain 404, so the API surface stays hidden. */
function client_key_ok(): bool {
    if (!defined('AVA_CLIENT_KEY') || AVA_CLIENT_KEY === '') return false;
    $got = $_SERVER['HTTP_X_AVA_CLIENT'] ?? '';
    return is_string($got) && $got !== '' && hash_equals(AVA_CLIENT_KEY, trim($got));
}
if (!client_key_ok()) json_404();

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

function client_ip(): string {
    $xff = $_SERVER['HTTP_X_FORWARDED_FOR'] ?? '';
    if (is_string($xff) && $xff !== '') {
        $first = trim(explode(',', $xff)[0]);
        if (filter_var($first, FILTER_VALIDATE_IP)) return $first;
    }
    $real = $_SERVER['HTTP_X_REAL_IP'] ?? '';
    if (is_string($real) && filter_var(trim($real), FILTER_VALIDATE_IP)) return trim($real);
    $ip = $_SERVER['REMOTE_ADDR'] ?? '0.0.0.0';
    return filter_var($ip, FILTER_VALIDATE_IP) ? $ip : '0.0.0.0';
}

/** Simple DB-backed sliding window rate limit (per bucket + client IP). */
function rate_limit(string $bucket, int $max, int $seconds): void {
    try {
        $pdo = db();
        $key = substr(hash('sha256', $bucket . '|' . client_ip()), 0, 48);
        $stmt = $pdo->prepare('SELECT hits, (expires_at > NOW()) AS valid FROM api_rate WHERE rkey = ?');
        $stmt->execute([$key]);
        $row = $stmt->fetch();
        if (!$row || !(int)$row['valid']) {
            $sec = (int)$seconds;
            $pdo->prepare(
                'INSERT INTO api_rate (rkey, hits, expires_at) VALUES (?, 1, DATE_ADD(NOW(), INTERVAL ' . $sec . ' SECOND))
                 ON DUPLICATE KEY UPDATE hits = 1, expires_at = DATE_ADD(NOW(), INTERVAL ' . $sec . ' SECOND)'
            )->execute([$key]);
            return;
        }
        if ((int)$row['hits'] >= $max) {
            fail('too_many', 'تعداد درخواست‌ها زیاد بود؛ کمی بعد دوباره تلاش کن.', 429);
        }
        $pdo->prepare('UPDATE api_rate SET hits = hits + 1 WHERE rkey = ?')->execute([$key]);
    } catch (Throwable $e) {
        error_log('ava rate: ' . $e->getMessage());
    }
}

function format_price(int $price): string {
    if ($price <= 0) return 'رایگان';
    return number_format($price) . ' تومان';
}

/* ---------------- plans (custom, managed from the panel) ---------------- */

function plans(): array {
    $out = [];
    foreach (all_plans(true) as $plan) {
        unset($plan['sort_order']);
        $out[] = $plan;
    }
    return $out;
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
    $defaultLimits = limits_for_plan(null);
    if (!$row) {
        return [
            'active' => false,
            'plan' => null,
            'plan_title' => null,
            'expires_at' => null,
            'expires_at_ms' => 0,
            'days_left' => 0,
            'hours_left' => 0,
            'seconds_left' => 0,
            'source' => null,
            'limits' => $defaultLimits,
        ];
    }
    $endTs = strtotime($row['expires_at'] . ' UTC');
    $expiresMs = $endTs * 1000;
    $secondsLeft = max(0, $endTs - time());
    $daysLeft = (int)ceil($secondsLeft / 86400);
    $hoursLeft = (int)ceil($secondsLeft / 3600);
    $plan = plan_by_id($row['plan']);
    return [
        'active' => true,
        'plan' => $row['plan'],
        'plan_title' => $plan['title'] ?? ($row['plan'] === 'gift' ? 'هدیهٔ خوش‌آمد' : $row['plan']),
        'expires_at' => $row['expires_at'],
        'expires_at_ms' => $expiresMs,
        'days_left' => $daysLeft,
        'hours_left' => $hoursLeft,
        'seconds_left' => $secondsLeft,
        'limits' => limits_for_plan($plan),
    ];
}

/** Extends an active subscription, or starts a new one. $hours > 0 enables hour-precise gifts. */
function grant_subscription(int $userId, string $plan, int $days, string $source, string $ref = '', int $hours = 0): array {
    $pdo = db();
    $stmt = $pdo->prepare(
        'SELECT MAX(expires_at) AS last_expiry FROM subscriptions WHERE user_id = ? AND expires_at > NOW()'
    );
    $stmt->execute([$userId]);
    $last = $stmt->fetchColumn();
    $startTs = $last ? strtotime((string)$last) : time();
    if ($startTs < time()) $startTs = time();
    $seconds = $hours > 0 ? $hours * 3600 : max(1, $days) * 86400;
    $endTs = $startTs + $seconds;
    $stmt = $pdo->prepare(
        'INSERT INTO subscriptions (user_id, plan, days, starts_at, expires_at, source, ref, created_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, NOW())'
    );
    $stmt->execute([
        $userId,
        $plan,
        max(1, (int)ceil($seconds / 86400)),
        date('Y-m-d H:i:s', $startTs),
        date('Y-m-d H:i:s', $endTs),
        $source,
        $ref,
    ]);
    return subscription_state($userId);
}

/** Grants the welcome gift if the user is eligible. Returns true when granted. */
function try_grant_gift(array $user, bool $justCreated): bool {
    $ent = gift_entitlement($user, $justCreated);
    if ($ent === null) return false;
    [$hours, $amount, $unit] = $ent;
    $uid = (int)$user['id'];
    $pdo = db();
    try {
        $pdo->beginTransaction();
        $check = $pdo->prepare('SELECT id FROM user_gifts WHERE user_id = ? LIMIT 1');
        $check->execute([$uid]);
        if ($check->fetch()) {
            $pdo->rollBack();
            return false;
        }
        $pdo->prepare(
            'INSERT INTO user_gifts (user_id, amount, unit, popup_seen, created_at) VALUES (?, ?, ?, 0, NOW())'
        )->execute([$uid, $amount, $unit]);
        grant_subscription($uid, 'gift', (int)ceil($hours / 24), 'gift', 'welcome', $hours);
        $pdo->commit();
        return true;
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) $pdo->rollBack();
        error_log('ava gift grant: ' . $e->getMessage());
        return false;
    }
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

/* ---------------- devices / installs ---------------- */

function clean_device_id(string $raw): string {
    $id = preg_replace('/[^a-zA-Z0-9_-]/', '', $raw) ?? '';
    return strlen($id) >= 8 && strlen($id) <= 64 ? $id : '';
}

function link_device_user(string $deviceId, int $userId): void {
    if ($deviceId === '') return;
    try {
        db()->prepare('UPDATE devices SET user_id = ? WHERE device_id = ?')->execute([$userId, $deviceId]);
    } catch (Throwable $e) {
        error_log('ava device link: ' . $e->getMessage());
    }
}

function clean_text_field(array $in, string $key, int $max): string {
    $v = trim((string)($in[$key] ?? ''));
    $v = preg_replace('/[\x00-\x1F\x7F]/u', '', $v) ?? '';
    return mb_substr($v, 0, $max);
}

/* ---------------- purchase verification (store flavors) ---------------- */

function verify_signed_payload(string $token, string $publicKeyPem): ?array {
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

if ($method === 'OPTIONS') {
    http_response_code(204);
    exit;
}

// Global soft limit per client IP; heavier limits are applied per endpoint below.
rate_limit('api_global', 400, 600);
if (random_int(1, 80) === 1) {
    try { db()->exec('DELETE FROM api_rate WHERE expires_at < DATE_SUB(NOW(), INTERVAL 1 DAY)'); } catch (Throwable $e) {}
}

if ($path === '/api/config' && $method === 'GET') {
    rate_limit('config', 90, 600);
    stat_bump('config_request');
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
            'myket' => ['enabled' => $on('myket_enabled')],
            'bazaar' => ['enabled' => $on('bazaar_enabled')],
        ],
        'account' => [
            'sms_enabled' => sms_enabled(),
            'login_enabled' => true,
        ],
        'plans' => plans(),
        'gift' => gift_public(),
        'media' => [
            'upload_enabled' => true,
            'share_code_minutes' => max(1, min(1440, (int)setting('share_code_minutes', '30'))),
            'sync_enabled' => setting('sync_enabled', '1') !== '0',
            'upload_requires_sub' => setting('upload_requires_sub', '1') !== '0',
            'max_upload_mb' => max(0, (int)setting('default_max_upload_mb', '100')),
            'monthly_upload_mb' => max(0, (int)setting('default_monthly_upload_mb', '500')),
        ],
        'support' => [
            'email' => $s['support_email'] ?? '',
            'bale' => $s['support_bale'] ?? '',
        ],
        'donate' => [
            'enabled' => $on('donate_enabled'),
            'title' => $s['donate_title'] ?? '',
            'text' => $s['donate_text'] ?? '',
            'button' => $s['donate_button'] ?? '',
            'link' => $s['donate_link'] ?? '',
        ],
        'ads' => [
            'enabled' => $on('ads_enabled'),
            'provider' => (string)($s['ads_provider'] ?? 'none'),
            'tapsell' => [
                'app_id' => $s['tapsell_app_id'] ?? '',
                'banner_zone' => $s['tapsell_banner_zone'] ?? '',
                'interstitial_zone' => $s['tapsell_interstitial_zone'] ?? '',
            ],
            'adivery' => [
                'app_id' => $s['adivery_app_id'] ?? '',
                'banner_zone' => $s['adivery_banner_zone'] ?? '',
                'interstitial_zone' => $s['adivery_interstitial_zone'] ?? '',
            ],
        ],
    ]);
}

if ($path === '/api/health') {
    respond(['ok' => true, 'time' => date('c')]);
}

if ($path === '/api/plans' && $method === 'GET') {
    rate_limit('plans', 90, 600);
    respond(['ok' => true, 'plans' => plans()]);
}

if ($path === '/api/app/track' && $method === 'POST') {
    rate_limit('track', 150, 600);
    $in = body();
    $deviceId = clean_device_id((string)($in['device_id'] ?? ''));
    if ($deviceId === '') respond(['ok' => true]);
    $event = (string)($in['event'] ?? 'launch');
    if (!in_array($event, ['install', 'launch', 'heartbeat'], true)) $event = 'launch';
    $brand = clean_text_field($in, 'brand', 60);
    $model = clean_text_field($in, 'model', 90);
    $manufacturer = clean_text_field($in, 'manufacturer', 60);
    $release = clean_text_field($in, 'android_release', 20);
    $sdk = max(0, min(99, (int)($in['sdk'] ?? 0)));
    $verCode = max(0, min(999999, (int)($in['app_version_code'] ?? 0)));
    $verName = clean_text_field($in, 'app_version_name', 30);
    $ip = client_ip();
    $user = current_user();
    $userId = $user ? (int)$user['id'] : null;

    $pdo = db();
    $stmt = $pdo->prepare('SELECT id, launches FROM devices WHERE device_id = ? LIMIT 1');
    $stmt->execute([$deviceId]);
    $row = $stmt->fetch();
    if ($row) {
        $launches = (int)$row['launches'] + ($event === 'launch' || $event === 'install' ? 1 : 0);
        $pdo->prepare(
            'UPDATE devices SET brand = ?, model = ?, manufacturer = ?, sdk = ?, android_release = ?,
                    app_version_code = ?, app_version_name = ?, launches = ?, ip = ?, last_seen_at = NOW(),
                    user_id = COALESCE(?, user_id)
             WHERE id = ?'
        )->execute([$brand, $model, $manufacturer, $sdk, $release, $verCode, $verName, $launches, $ip, $userId, $row['id']]);
    } else {
        $pdo->prepare(
            'INSERT INTO devices (device_id, brand, model, manufacturer, sdk, android_release,
                    app_version_code, app_version_name, user_id, launches, ip, first_seen_at, last_seen_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())'
        )->execute([$deviceId, $brand, $model, $manufacturer, $sdk, $release, $verCode, $verName, $userId,
            ($event === 'launch' || $event === 'install') ? 1 : 0, $ip]);
        stat_bump('install');
    }
    if ($event === 'launch' || $event === 'install') stat_bump('app_open');
    respond(['ok' => true]);
}

if ($path === '/api/auth/request-code' && $method === 'POST') {
    rate_limit('otp_req', 30, 600);
    $in = body();
    $phone = normalize_phone((string)($in['phone'] ?? ''));
    if ($phone === null) fail('invalid_phone', 'شمارهٔ موبایل درست وارد کن (مثل ۰۹۱۲۳۴۵۶۷۸۹).');

    $pdo = db();
    $ip = client_ip();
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
    $useSms = sms_enabled();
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
    stat_bump('otp_request');
    respond(['ok' => true, 'expires_in' => 120, 'message' => 'کد تأیید پیامک شد.']);
}

if ($path === '/api/auth/verify-code' && $method === 'POST') {
    rate_limit('otp_verify', 40, 600);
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
    $justCreated = false;
    if (!$user) {
        $pdo->prepare('INSERT INTO users (phone, name, created_at, last_login_at) VALUES (?, ?, NOW(), NOW())')
            ->execute([$phone, '']);
        $stmt->execute([$phone]);
        $user = $stmt->fetch();
        $justCreated = true;
    } else {
        $pdo->prepare('UPDATE users SET last_login_at = NOW() WHERE id = ?')->execute([$user['id']]);
    }
    $gifted = try_grant_gift($user, $justCreated);
    if ($gifted) stat_bump('gift');
    $deviceId = clean_device_id((string)($in['device_id'] ?? ''));
    link_device_user($deviceId, (int)$user['id']);
    $session = emit_session((int)$user['id']);
    stat_bump('login');
    respond([
        'ok' => true,
        'token' => $session['token'],
        'user' => user_public($user),
        'subscription' => subscription_state((int)$user['id']),
        'gift' => gift_state((int)$user['id']),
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
    $deviceId = clean_device_id((string)($_SERVER['HTTP_X_AVA_DEVICE'] ?? ''));
    if ($deviceId !== '') link_device_user($deviceId, (int)$user['id']);
    respond([
        'ok' => true,
        'user' => user_public($user),
        'subscription' => subscription_state((int)$user['id']),
        'gift' => gift_state((int)$user['id']),
    ]);
}

if ($path === '/api/gift/seen' && $method === 'POST') {
    $user = require_user();
    db()->prepare('UPDATE user_gifts SET popup_seen = 1, seen_at = NOW() WHERE user_id = ? AND popup_seen = 0')
        ->execute([$user['id']]);
    respond(['ok' => true, 'gift' => gift_state((int)$user['id'])]);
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
    $pdo->prepare('UPDATE devices SET user_id = NULL WHERE user_id = ?')->execute([$id]);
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
        $fallback = $row['plan'] === 'gift' ? 'هدیهٔ خوش‌آمد' : ($row['plan'] === 'custom' ? 'دلخواه' : $row['plan']);
        return [
            'plan' => $row['plan'],
            'plan_title' => $plan['title'] ?? $fallback,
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
    rate_limit('redeem', 20, 600);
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
    rate_limit('verify', 30, 600);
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
    stat_bump('purchase');
    respond(['ok' => true, 'subscription' => $state]);
}


/* ================= media: upload, 6-digit send code, inbox ================= */

function media_dir(): string {
    return dirname(__DIR__) . '/media';
}

function media_row(int $id): ?array {
    $stmt = db()->prepare('SELECT * FROM media_items WHERE id = ? LIMIT 1');
    $stmt->execute([$id]);
    $row = $stmt->fetch();
    return $row ?: null;
}

function user_can_use_media(int $userId, int $mediaId): ?array {
    $row = media_row($mediaId);
    if ($row === null) return null;
    if ((int)$row['owner_id'] === $userId) return $row;
    $stmt = db()->prepare('SELECT id FROM inbox WHERE user_id = ? AND media_id = ? LIMIT 1');
    $stmt->execute([$userId, $mediaId]);
    return $stmt->fetch() ? $row : null;
}

function media_allowed_ext(string $ext, string $kind): string {
    $audio = ['mp3', 'm4a', 'aac', 'flac', 'wav', 'ogg', 'opus', 'oga', 'wma', 'amr'];
    $video = ['mp4', 'm4v', 'mkv', 'webm', 'mov', 'avi', 'ts', '3gp', 'flv', 'wmv', 'mpg', 'mpeg'];
    $ext = strtolower($ext);
    if ($kind === 'video' && in_array($ext, $video, true)) return $ext;
    if ($kind !== 'video' && in_array($ext, $audio, true)) return $ext;
    return $kind === 'video' ? 'mp4' : 'mp3';
}

/** Only songs and films may be uploaded: reject pictures and other files. */
function media_upload_kind(string $rawExt, string $rawMime, string $kind): array {
    $audio = ['mp3', 'm4a', 'aac', 'flac', 'wav', 'ogg', 'opus', 'oga', 'wma', 'amr'];
    $video = ['mp4', 'm4v', 'mkv', 'webm', 'mov', 'avi', 'ts', '3gp', 'flv', 'wmv', 'mpg', 'mpeg'];
    $ext = strtolower($rawExt);
    $mime = strtolower(trim($rawMime));
    if (str_starts_with($mime, 'image/')) {
        fail('invalid_type', 'فقط آهنگ و فیلم می‌شود فرستاد؛ عکس قبول نیست.', 415);
    }
    if ($kind === 'video') {
        if (in_array($ext, $video, true) || str_starts_with($mime, 'video/')) {
            return ['video', media_allowed_ext($ext, 'video')];
        }
        fail('invalid_type', 'فایل انتخاب‌شده فیلم نیست.', 415);
    }
    if (in_array($ext, $audio, true) || str_starts_with($mime, 'audio/')) {
        return ['audio', media_allowed_ext($ext, 'audio')];
    }
    fail('invalid_type', 'فقط آهنگ و فیلم می‌شود فرستاد؛ عکس و فایل دیگر قبول نیست.', 415);
}

/** Creates (or refreshes) the automatic 6-digit code that sends a media item to a friend. */
function create_media_share(int $mediaId, int $senderId): array {
    $minutes = max(1, min(1440, (int)setting('share_code_minutes', '30')));
    $pdo = db();
    // Keep one open code per media item: expire older unused codes.
    $pdo->prepare('UPDATE media_shares SET expires_at = NOW() WHERE media_id = ? AND used_at IS NULL AND expires_at > NOW()')
        ->execute([$mediaId]);
    $code = unique_code6('media_shares');
    $pdo->prepare(
        'INSERT INTO media_shares (media_id, sender_id, code, expires_at, created_at)
         VALUES (?, ?, ?, DATE_ADD(NOW(), INTERVAL ' . $minutes . ' MINUTE), NOW())'
    )->execute([$mediaId, $senderId, $code]);
    return [
        'code' => $code,
        'expires_minutes' => $minutes,
        'expires_at_ms' => (time() + $minutes * 60) * 1000,
    ];
}

/* ---- resumable chunked upload: fast, survives network drops ---- */

function chunk_dir(): string {
    return dirname(__DIR__) . '/media_tmp';
}

function chunk_cleanup(): void {
    $dir = chunk_dir();
    if (!is_dir($dir)) return;
    foreach ((array)@glob($dir . '/*') as $f) {
        if (is_file($f) && filemtime($f) < time() - 86400) @unlink($f);
    }
}

function chunk_id_ok(string $id): bool {
    return (bool)preg_match('/^[a-f0-9]{24}$/', $id);
}

function chunk_meta_path(string $id): string {
    return chunk_dir() . '/' . $id . '.json';
}

function chunk_meta(string $id): ?array {
    if (!chunk_id_ok($id)) return null;
    $p = chunk_meta_path($id);
    if (!is_file($p)) return null;
    $meta = json_decode((string)@file_get_contents($p), true);
    return is_array($meta) ? $meta : null;
}

function chunk_save_meta(string $id, array $meta): void {
    @file_put_contents(chunk_meta_path($id), json_encode($meta, JSON_UNESCAPED_UNICODE));
    @chmod(chunk_meta_path($id), 0600);
}

/** Shared plan/quota gate for both the old one-shot upload and the chunked upload. */
function media_upload_gate(array $user, int $size): array {
    $uid = (int)$user['id'];
    $sub = subscription_state($uid);
    if (setting('upload_requires_sub', '1') !== '0' && !$sub['active']) {
        fail('subscription_required', 'برای ارسال آهنگ و فیلم به دوستانت اول اشتراک فعال بگیر.', 403);
    }
    $limits = $sub['limits'];
    $maxFileBytes = (int)$limits['max_upload_mb'] * 1048576;
    $monthBytes = (int)$limits['monthly_upload_mb'] * 1048576;
    if ($maxFileBytes > 0 && $size > $maxFileBytes) {
        fail('file_too_large', 'حجم فایل از سقف مجاز اشتراک تو (' . (int)$limits['max_upload_mb'] . ' مگابایت) بیشتر است.', 413);
    }
    $used = media_quota_used($uid);
    if ($monthBytes > 0 && $used + $size > $monthBytes) {
        $left = max(0, (int)$limits['monthly_upload_mb'] - (int)floor($used / 1048576));
        fail('quota_exceeded', 'سهمیهٔ ماهانهٔ ارسال رسانهٔ تو پر شده است (باقی‌مانده: ' . $left . ' مگابایت).', 403);
    }
    return [$limits, $maxFileBytes, $monthBytes];
}

function media_created_response(int $uid, int $id, array $limits, int $monthBytes): never {
    $row = media_row($id);
    $usedAfter = media_quota_used($uid);
    $share = create_media_share($id, $uid);
    respond([
        'ok' => true,
        'media' => media_public($row),
        'share' => $share + ['media' => media_public($row)],
        'quota' => [
            'used_bytes' => $usedAfter,
            'limit_bytes' => $monthBytes,
            'remaining_bytes' => $monthBytes > 0 ? max(0, $monthBytes - $usedAfter) : 0,
            'used_text' => format_bytes($usedAfter),
            'limit_text' => $monthBytes > 0 ? format_bytes($monthBytes) : 'نامحدود',
        ],
        'limits' => $limits,
    ]);
}

/** Starts a resumable upload: validates plan/quota once and returns an upload id. */
if ($path === '/api/media/chunk/init' && $method === 'POST') {
    rate_limit('media_upload', 80, 600);
    $user = require_user();
    $uid = (int)$user['id'];
    $in = body();
    $size = max(0, (int)($in['size'] ?? 0));
    if ($size <= 0) fail('invalid_upload', 'حجم فایل مشخص نیست.', 400);
    [$limits, $maxFileBytes, $monthBytes] = media_upload_gate($user, $size);
    $originalName = clean_text_field($in, 'name', 180);
    $rawExt = strtolower((string)pathinfo($originalName, PATHINFO_EXTENSION));
    $kindIn = strtolower(trim((string)($in['kind'] ?? ''))) === 'video' ? 'video' : 'audio';
    [$kind, $ext] = media_upload_kind($rawExt, (string)($in['mime'] ?? ''), $kindIn);
    $postMime = trim((string)($in['mime'] ?? ''));
    if ($postMime !== '' && str_starts_with(strtolower($postMime), 'image/')) {
        fail('invalid_type', 'فقط آهنگ و فیلم می‌شود فرستاد؛ عکس قبول نیست.', 415);
    }
    $mime = $postMime;
    if ($mime === '' || strlen($mime) > 100) $mime = ($kind === 'video' ? 'video/' : 'audio/') . ($ext === 'mp3' ? 'mpeg' : $ext);
    $title = clean_text_field($in, 'title', 150);
    if ($title === '') $title = (string)pathinfo($originalName, PATHINFO_FILENAME);
    if ($title === '') $title = 'رسانهٔ بدون نام';
    $artist = clean_text_field($in, 'artist', 110);
    $duration = max(0, min(24 * 3600 * 1000, (int)($in['duration_ms'] ?? 0)));
    $dir = chunk_dir();
    if (!is_dir($dir) && !@mkdir($dir, 0775, true)) {
        fail('server_error', 'پوشهٔ ذخیرهٔ موقت آماده نیست.', 500);
    }
    chunk_cleanup();
    $id = bin2hex(random_bytes(12));
    $meta = [
        'uid' => $uid, 'size' => $size, 'kind' => $kind, 'ext' => $ext, 'mime' => $mime,
        'title' => $title, 'artist' => $artist, 'duration_ms' => $duration,
        'name' => $originalName, 'created' => time(),
    ];
    chunk_save_meta($id, $meta);
    respond(['ok' => true, 'upload_id' => $id, 'chunk_size' => 4194304, 'received' => 0, 'size' => $size]);
}

/** Receives one raw binary slice at ?offset= (idempotent: a retry rewrites just that slice). */
if ($path === '/api/media/chunk/part' && $method === 'POST') {
    $user = require_user();
    $uid = (int)$user['id'];
    $id = preg_replace('/[^a-f0-9]/', '', (string)($_GET['upload_id'] ?? '')) ?? '';
    $meta = chunk_meta($id);
    if ($meta === null || (int)$meta['uid'] !== $uid) fail('upload_not_found', 'این آپلود پیدا نشد یا منقضی شده است.', 404);
    $offset = max(0, (int)($_GET['offset'] ?? -1));
    $size = (int)$meta['size'];
    $partPath = chunk_dir() . '/' . $id . '.part';
    clearstatcache(true, $partPath);
    $current = is_file($partPath) ? (int)filesize($partPath) : 0;
    if ($offset < 0 || $offset > $size) fail('bad_offset', 'موقعیت آپلود نامعتبر است.', 400);
    // If the server already has bytes beyond the offset (e.g. the last reply was
    // lost), keep them: the client only needs to send what is still missing.
    if ($offset > $current) $offset = $current;
    $fh = @fopen($partPath, 'c+b');
    if (!$fh) fail('server_error', 'فایل موقت آپلود باز نشد.', 500);
    if (!@ftruncate($fh, $offset) || @fseek($fh, $offset) !== 0) {
        fclose($fh);
        fail('server_error', 'نوشتن فایل موقت ناموفق بود.', 500);
    }
    $in = fopen('php://input', 'rb');
    $written = 0;
    if ($in) {
        while (!feof($in)) {
            $buf = fread($in, 262144);
            if ($buf === false || $buf === '') break;
            $room = $size - ($offset + $written);
            if ($room <= 0) break;
            if (strlen($buf) > $room) $buf = substr($buf, 0, $room);
            $w = fwrite($fh, $buf);
            if ($w === false) break;
            $written += $w;
            if ($w < strlen($buf)) break;
        }
        fclose($in);
    }
    fflush($fh);
    fclose($fh);
    clearstatcache(true, $partPath);
    $received = is_file($partPath) ? (int)filesize($partPath) : 0;
    respond(['ok' => true, 'received' => $received, 'size' => $size]);
}

if ($path === '/api/media/chunk/status' && $method === 'GET') {
    $user = require_user();
    $uid = (int)$user['id'];
    $id = preg_replace('/[^a-f0-9]/', '', (string)($_GET['upload_id'] ?? '')) ?? '';
    $meta = chunk_meta($id);
    if ($meta === null || (int)$meta['uid'] !== $uid) fail('upload_not_found', 'این آپلود پیدا نشد یا منقضی شده است.', 404);
    $partPath = chunk_dir() . '/' . $id . '.part';
    clearstatcache(true, $partPath);
    respond(['ok' => true, 'received' => is_file($partPath) ? (int)filesize($partPath) : 0, 'size' => (int)$meta['size']]);
}

/** Finishes a resumable upload: checks size/type again, stores the media and makes its code. */
if ($path === '/api/media/chunk/complete' && $method === 'POST') {
    rate_limit('media_upload', 80, 600);
    $user = require_user();
    $uid = (int)$user['id'];
    $in = body();
    $id = preg_replace('/[^a-f0-9]/', '', (string)($in['upload_id'] ?? '')) ?? '';
    $meta = chunk_meta($id);
    if ($meta === null || (int)$meta['uid'] !== $uid) fail('upload_not_found', 'این آپلود پیدا نشد یا منقضی شده است.', 404);
    $size = (int)$meta['size'];
    $partPath = chunk_dir() . '/' . $id . '.part';
    clearstatcache(true, $partPath);
    $received = is_file($partPath) ? (int)filesize($partPath) : 0;
    if ($received < $size) {
        respond(['ok' => false, 'error' => 'incomplete', 'message' => 'آپلود هنوز کامل نشده است.', 'received' => $received, 'size' => $size], 200);
    }
    [$limits, $maxFileBytes, $monthBytes] = media_upload_gate($user, $size);
    if (function_exists('mime_content_type')) {
        $realMime = strtolower((string)@mime_content_type($partPath));
        if (str_starts_with($realMime, 'image/')) fail('invalid_type', 'فقط آهنگ و فیلم می‌شود فرستاد؛ عکس قبول نیست.', 415);
    }
    $dir = media_dir();
    if (!is_dir($dir) && !@mkdir($dir, 0775, true)) fail('server_error', 'پوشهٔ ذخیرهٔ رسانه آماده نیست.', 500);
    $token = bin2hex(random_bytes(16));
    $stored = $token . '.' . $meta['ext'];
    if (!@rename($partPath, $dir . '/' . $stored) && !@copy($partPath, $dir . '/' . $stored)) {
        fail('server_error', 'ذخیرهٔ فایل ناموفق بود؛ دوباره تلاش کن.', 500);
    }
    @unlink($partPath);
    @unlink(chunk_meta_path($id));
    @chmod($dir . '/' . $stored, 0644);
    // Move to the download host (dl.…/ava/…) when its public link is verified;
    // otherwise keep the /media/ URL of this server.
    $publicUrl = media_ftp_store($dir . '/' . $stored, $stored) ?? '';
    $pdo = db();
    $pdo->prepare(
        'INSERT INTO media_items (owner_id, token, file_name, kind, title, artist, mime, size_bytes, duration_ms, public_url, created_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())'
    )->execute([$uid, $token, $stored, $meta['kind'], $meta['title'], $meta['artist'], $meta['mime'], $size, (int)$meta['duration_ms'], $publicUrl]);
    $newId = (int)$pdo->lastInsertId();
    media_quota_add($uid, $size);
    stat_bump('media_upload');
    media_created_response($uid, $newId, $limits, $monthBytes);
}

if ($path === '/api/media/upload' && $method === 'POST') {
    rate_limit('media_upload', 40, 600);
    $user = require_user();
    $uid = (int)$user['id'];
    if (setting('upload_requires_sub', '1') !== '0' && !subscription_state($uid)['active']) {
        fail('subscription_required', 'برای ارسال آهنگ و فیلم به دوستانت اول اشتراک فعال بگیر.', 403);
    }
    $sub = subscription_state($uid);
    $limits = $sub['limits'];
    $maxFileBytes = (int)$limits['max_upload_mb'] * 1048576;
    $monthBytes = (int)$limits['monthly_upload_mb'] * 1048576;
    $contentLength = (int)($_SERVER['CONTENT_LENGTH'] ?? 0);
    if ($contentLength > 0 && $maxFileBytes > 0 && $contentLength > $maxFileBytes + 262144) {
        fail('file_too_large', 'حجم فایل از سقف مجاز اشتراک تو (' . (int)$limits['max_upload_mb'] . ' مگابایت) بیشتر است.', 413);
    }
    $file = $_FILES['file'] ?? null;
    if (!is_array($file) || !isset($file['tmp_name']) || (int)($file['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_OK) {
        $err = is_array($file) ? (int)($file['error'] ?? 0) : 0;
        if ($err === UPLOAD_ERR_INI_SIZE || $err === UPLOAD_ERR_FORM_SIZE) {
            fail('file_too_large', 'حجم فایل از سقف سرور بیشتر است.', 413);
        }
        fail('invalid_upload', 'فایلی برای آپلود دریافت نشد.', 400);
    }
    $size = (int)$file['size'];
    if ($size <= 0) fail('invalid_upload', 'فایل خالی است.', 400);
    if ($maxFileBytes > 0 && $size > $maxFileBytes) {
        fail('file_too_large', 'حجم فایل از سقف مجاز اشتراک تو (' . (int)$limits['max_upload_mb'] . ' مگابایت) بیشتر است.', 413);
    }
    $used = media_quota_used($uid);
    if ($monthBytes > 0 && $used + $size > $monthBytes) {
        $left = max(0, (int)$limits['monthly_upload_mb'] - (int)floor($used / 1048576));
        fail('quota_exceeded', 'سهمیهٔ ماهانهٔ ارسال رسانهٔ تو پر شده است (باقی‌مانده: ' . $left . ' مگابایت).', 403);
    }
    $realMime = '';
    if (function_exists('mime_content_type')) {
        $realMime = strtolower((string)@mime_content_type((string)$file['tmp_name']));
    }
    if (str_starts_with($realMime, 'image/')) {
        fail('invalid_type', 'فقط آهنگ و فیلم می‌شود فرستاد؛ عکس قبول نیست.', 415);
    }
    $originalName = (string)($file['name'] ?? '');
    $rawExt = strtolower((string)pathinfo($originalName, PATHINFO_EXTENSION));
    $kind = strtolower(trim((string)($_POST['kind'] ?? ''))) === 'video' ? 'video' : 'audio';
    [$kind, $ext] = media_upload_kind($rawExt, (string)($_POST['mime'] ?? ''), $kind);
    $postMime = trim((string)($_POST['mime'] ?? ''));
    if ($postMime !== '' && str_starts_with(strtolower($postMime), 'image/')) {
        fail('invalid_type', 'فقط آهنگ و فیلم می‌شود فرستاد؛ عکس قبول نیست.', 415);
    }
    $mime = $postMime;
    if ($mime !== '' && str_starts_with(strtolower($mime), 'image/')) $mime = '';
    if ($mime === '' || strlen($mime) > 100) $mime = ($kind === 'video' ? 'video/' : 'audio/') . ($ext === 'mp3' ? 'mpeg' : $ext);
    $title = clean_text_field($_POST, 'title', 150);
    if ($title === '') $title = (string)pathinfo($originalName, PATHINFO_FILENAME);
    if ($title === '') $title = 'رسانهٔ بدون نام';
    $artist = clean_text_field($_POST, 'artist', 110);
    $duration = max(0, min(24 * 3600 * 1000, (int)($_POST['duration_ms'] ?? 0)));

    $dir = media_dir();
    if (!is_dir($dir) && !@mkdir($dir, 0775, true)) {
        fail('server_error', 'پوشهٔ ذخیرهٔ رسانه آماده نیست.', 500);
    }
    $token = bin2hex(random_bytes(16));
    $stored = $token . '.' . $ext;
    if (!move_uploaded_file($file['tmp_name'], $dir . '/' . $stored)) {
        fail('server_error', 'ذخیرهٔ فایل ناموفق بود؛ دوباره تلاش کن.', 500);
    }
    @chmod($dir . '/' . $stored, 0644);
    $publicUrl = media_ftp_store($dir . '/' . $stored, $stored) ?? '';
    $pdo = db();
    $pdo->prepare(
        'INSERT INTO media_items (owner_id, token, file_name, kind, title, artist, mime, size_bytes, duration_ms, public_url, created_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())'
    )->execute([$uid, $token, $stored, $kind, $title, $artist, $mime, $size, $duration, $publicUrl]);
    $id = (int)$pdo->lastInsertId();
    media_quota_add($uid, $size);
    stat_bump('media_upload');
    $row = media_row($id);
    $usedAfter = media_quota_used($uid);
    // The 6-digit code is generated automatically right after the upload.
    $share = create_media_share($id, $uid);
    respond([
        'ok' => true,
        'media' => media_public($row),
        'share' => $share + ['media' => media_public($row)],
        'quota' => [
            'used_bytes' => $usedAfter,
            'limit_bytes' => $monthBytes,
            'remaining_bytes' => $monthBytes > 0 ? max(0, $monthBytes - $usedAfter) : 0,
            'used_text' => format_bytes($usedAfter),
            'limit_text' => $monthBytes > 0 ? format_bytes($monthBytes) : 'نامحدود',
        ],
        'limits' => $limits,
    ]);
}

if ($path === '/api/media/send' && $method === 'POST') {
    rate_limit('media_send', 60, 600);
    $user = require_user();
    $uid = (int)$user['id'];
    $in = body();
    $mediaId = (int)($in['media_id'] ?? 0);
    $row = media_row($mediaId);
    if ($row === null || (int)$row['owner_id'] !== $uid) {
        fail('not_found', 'این رسانه پیدا نشد.', 404);
    }
    $share = create_media_share($mediaId, $uid);
    respond([
        'ok' => true,
        'code' => $share['code'],
        'expires_minutes' => $share['expires_minutes'],
        'expires_at_ms' => $share['expires_at_ms'],
        'media' => media_public($row),
    ]);
}

if ($path === '/api/media/redeem' && $method === 'POST') {
    rate_limit('media_redeem', 40, 600);
    $user = require_user();
    $uid = (int)$user['id'];
    $in = body();
    $code = preg_replace('/[^0-9]/', '', to_english_digits((string)($in['code'] ?? ''))) ?? '';
    if (strlen($code) !== 6) fail('invalid_code', 'کد شش رقمی را کامل وارد کن.');
    $pdo = db();
    // Brute-force guard: 8 wrong codes per 10 minutes per user.
    $stmt = $pdo->prepare(
        "SELECT COUNT(*) FROM api_rate WHERE rkey LIKE ? AND expires_at > NOW() AND hits >= 8"
    );
    $guard = substr(hash('sha256', 'media_redeem_bad|' . $uid), 0, 40);
    $stmt->execute([$guard . '%']);
    if ((int)$stmt->fetchColumn() > 0) {
        fail('too_many', 'تعداد کدهای اشتباه زیاد بود؛ ده دقیقه دیگر دوباره تلاش کن.', 429);
    }
    $stmt = $pdo->prepare(
        'SELECT * FROM media_shares WHERE code = ? AND used_at IS NULL AND expires_at > NOW() ORDER BY id DESC LIMIT 1'
    );
    $stmt->execute([$code]);
    $share = $stmt->fetch();
    if (!$share) {
        $key = $guard . '|' . substr(hash('sha256', client_ip()), 0, 8);
        $pdo->prepare(
            'INSERT INTO api_rate (rkey, hits, expires_at) VALUES (?, 1, DATE_ADD(NOW(), INTERVAL 10 MINUTE))
             ON DUPLICATE KEY UPDATE hits = hits + 1'
        )->execute([$key]);
        fail('code_not_found', 'این کد معتبر نیست یا منقضی شده است.');
    }
    $claim = $pdo->prepare('UPDATE media_shares SET used_by = ?, used_at = NOW() WHERE id = ? AND used_at IS NULL');
    $claim->execute([$uid, $share['id']]);
    if ($claim->rowCount() === 0) fail('code_not_found', 'این کد همین حالا استفاده شد.');
    $row = media_row((int)$share['media_id']);
    if ($row === null) fail('not_found', 'این رسانه دیگر در دسترس نیست.', 404);
    $senderStmt = $pdo->prepare('SELECT name, phone FROM users WHERE id = ? LIMIT 1');
    $senderStmt->execute([(int)$share['sender_id']]);
    $sender = $senderStmt->fetch() ?: ['name' => '', 'phone' => ''];
    $fromName = trim((string)$sender['name']);
    if ($fromName === '') {
        $p = (string)$sender['phone'];
        $fromName = strlen($p) >= 7 ? substr($p, 0, 4) . '***' . substr($p, -2) : 'یک کاربر آوا';
    }
    $stmt = $pdo->prepare('SELECT id FROM inbox WHERE user_id = ? AND media_id = ? LIMIT 1');
    $stmt->execute([$uid, $row['id']]);
    if (!$stmt->fetch()) {
        $pdo->prepare('INSERT INTO inbox (user_id, media_id, from_id, from_name, created_at) VALUES (?, ?, ?, ?, NOW())')
            ->execute([$uid, $row['id'], (int)$share['sender_id'], $fromName]);
    }
    stat_bump('media_redeem');
    respond([
        'ok' => true,
        'from_name' => $fromName,
        'media' => media_public($row),
    ]);
}

if ($path === '/api/media/mine' && $method === 'GET') {
    $user = require_user();
    $uid = (int)$user['id'];
    $stmt = db()->prepare('SELECT * FROM media_items WHERE owner_id = ? ORDER BY id DESC LIMIT 60');
    $stmt->execute([$uid]);
    $items = array_map('media_public', $stmt->fetchAll());
    $sub = subscription_state($uid);
    $monthBytes = (int)$sub['limits']['monthly_upload_mb'] * 1048576;
    $used = media_quota_used($uid);
    respond([
        'ok' => true,
        'items' => $items,
        'quota' => [
            'used_bytes' => $used,
            'limit_bytes' => $monthBytes,
            'remaining_bytes' => $monthBytes > 0 ? max(0, $monthBytes - $used) : 0,
            'used_text' => format_bytes($used),
            'limit_text' => $monthBytes > 0 ? format_bytes($monthBytes) : 'نامحدود',
        ],
        'limits' => $sub['limits'],
    ]);
}

if ($path === '/api/inbox' && $method === 'GET') {
    $user = require_user();
    $stmt = db()->prepare(
        'SELECT i.id AS inbox_id, i.from_name, i.created_at AS received_at, m.*
         FROM inbox i JOIN media_items m ON m.id = i.media_id
         WHERE i.user_id = ? ORDER BY i.id DESC LIMIT 60'
    );
    $stmt->execute([$user['id']]);
    $items = [];
    foreach ($stmt->fetchAll() as $r) {
        $m = media_public($r);
        $m['inbox_id'] = (int)$r['inbox_id'];
        $m['from_name'] = (string)$r['from_name'];
        $m['received_at'] = (string)$r['received_at'];
        $items[] = $m;
    }
    respond(['ok' => true, 'items' => $items]);
}

if ($path === '/api/inbox/delete' && $method === 'POST') {
    $user = require_user();
    $in = body();
    db()->prepare('DELETE FROM inbox WHERE id = ? AND user_id = ?')
        ->execute([(int)($in['id'] ?? 0), $user['id']]);
    respond(['ok' => true]);
}

/* ================= synchronized listen/watch rooms ================= */

function sync_room_by_code(string $code): ?array {
    $stmt = db()->prepare('SELECT * FROM sync_rooms WHERE code = ? AND closed_at IS NULL ORDER BY id DESC LIMIT 1');
    $stmt->execute([$code]);
    $row = $stmt->fetch();
    return $row ?: null;
}

/** Stable random key the app keeps per install so a guest can listen without an account. */
function sync_guest_key(array $src, string $field = 'guest_key'): string {
    $g = preg_replace('/[^A-Za-z0-9_-]/', '', (string)($src[$field] ?? '')) ?? '';
    return strlen($g) >= 16 ? substr($g, 0, 48) : '';
}

/** Songs/films queued in a room so the host can pick and play several of them. */
function sync_queue_for(int $roomId): array {
    $stmt = db()->prepare('SELECT * FROM sync_queue WHERE room_id = ? ORDER BY id ASC');
    $stmt->execute([$roomId]);
    $out = [];
    foreach ($stmt->fetchAll() as $q) {
        $m = media_row((int)$q['media_id']);
        $out[] = [
            'id' => (int)$q['id'],
            'media_id' => (int)$q['media_id'],
            'title' => (string)$q['title'],
            'kind' => (string)$q['kind'],
            'duration_ms' => (int)$q['duration_ms'],
            'url' => $m !== null ? media_public($m)['url'] : '',
        ];
    }
    return $out;
}

function sync_state_for(array $room, int $userId, string $guestKey = ''): array {
    $pdo = db();
    $stmt = $pdo->prepare('SELECT * FROM sync_state WHERE room_id = ? LIMIT 1');
    $stmt->execute([$room['id']]);
    $st = $stmt->fetch() ?: [
        'media_id' => 0, 'title' => '', 'kind' => 'audio', 'position_ms' => 0,
        'duration_ms' => 0, 'playing' => 0, 'version' => 1, 'updated_at_ms' => (int)(microtime(true) * 1000),
    ];
    $nowMs = (int)(microtime(true) * 1000);
    $pos = (int)$st['position_ms'];
    if ((int)$st['playing'] === 1) {
        $pos += max(0, $nowMs - (int)$st['updated_at_ms']);
        if ((int)$st['duration_ms'] > 0) $pos = min($pos, (int)$st['duration_ms']);
    }
    $media = null;
    $mediaId = (int)$st['media_id'];
    if ($mediaId > 0) {
        $row = media_row($mediaId);
        if ($row !== null) $media = media_public($row);
    }
    $stmt = $pdo->prepare('SELECT user_id, guest_key, name, last_seen_at FROM sync_members WHERE room_id = ? ORDER BY joined_at ASC');
    $stmt->execute([$room['id']]);
    $members = [];
    $isHost = $userId > 0 && (int)$room['host_id'] === $userId;
    $onlineSince = time() - 20;
    foreach ($stmt->fetchAll() as $m) {
        $seen = strtotime((string)$m['last_seen_at']);
        $members[] = [
            'is_host' => (int)$m['user_id'] > 0 && (int)$m['user_id'] === (int)$room['host_id'],
            'is_guest' => (int)$m['user_id'] === 0,
            'is_me' => $userId > 0
                ? (int)$m['user_id'] === $userId
                : ((int)$m['user_id'] === 0 && $guestKey !== '' && hash_equals((string)$m['guest_key'], $guestKey)),
            'name' => (string)$m['name'],
            'online' => $seen !== false && $seen >= $onlineSince,
        ];
    }
    $title = (string)$st['title'];
    if ($title === '' && $media !== null) $title = $media['title'];
    $queue = sync_queue_for((int)$room['id']);
    $queueIndex = -1;
    foreach ($queue as $qi => $q) {
        if ((int)$q['media_id'] === $mediaId) { $queueIndex = $qi; break; }
    }
    return [
        'code' => (string)$room['code'],
        'is_host' => $isHost,
        'closed' => false,
        'title' => $title,
        'kind' => (string)$st['kind'],
        'media' => $media,
        'playing' => (int)$st['playing'] === 1,
        'position_ms' => max(0, $pos),
        'duration_ms' => (int)$st['duration_ms'],
        'version' => (int)$st['version'],
        'server_ms' => $nowMs,
        'members' => $members,
        'queue' => $queue,
        'queue_index' => $queueIndex,
    ];
}

if ($path === '/api/sync/mine' && $method === 'GET') {
    $user = require_user();
    $uid = (int)$user['id'];
    $pdo = db();
    $stmt = $pdo->prepare(
        'SELECT r.*, m.title AS media_title, m.kind AS media_kind,
                s.title AS state_title, s.kind AS state_kind,
                (SELECT COUNT(*) FROM sync_members sm WHERE sm.room_id = r.id) AS member_count
         FROM sync_rooms r
         LEFT JOIN media_items m ON m.id = r.media_id
         LEFT JOIN sync_state s ON s.room_id = r.id
         WHERE r.host_id = ? OR EXISTS (
             SELECT 1 FROM sync_members mm WHERE mm.room_id = r.id AND mm.user_id = ?
         )
         ORDER BY r.id DESC LIMIT 12'
    );
    $stmt->execute([$uid, $uid]);
    $rooms = [];
    foreach ($stmt->fetchAll() as $r) {
        $title = (string)($r['state_title'] ?? '');
        if ($title === '') $title = (string)($r['media_title'] ?? '');
        $kind = (string)($r['state_kind'] ?? '');
        if ($kind === '') $kind = (string)($r['media_kind'] ?? 'audio');
        $rooms[] = [
            'code' => (string)$r['code'],
            'title' => $title,
            'kind' => $kind,
            'is_host' => (int)$r['host_id'] === $uid,
            'closed' => $r['closed_at'] !== null,
            'media_id' => (int)$r['media_id'],
            'member_count' => (int)$r['member_count'],
            'created_at' => (string)$r['created_at'],
        ];
    }
    $stmt = $pdo->prepare('SELECT COUNT(*) FROM sync_rooms WHERE host_id = ?');
    $stmt->execute([$uid]);
    $hosted = (int)$stmt->fetchColumn();
    $stmt = $pdo->prepare('SELECT COUNT(DISTINCT room_id) FROM sync_members WHERE user_id = ?');
    $stmt->execute([$uid]);
    $joined = (int)$stmt->fetchColumn();
    respond([
        'ok' => true,
        'rooms' => $rooms,
        'stats' => ['rooms_hosted' => $hosted, 'rooms_joined' => $joined],
    ]);
}

if ($path === '/api/sync/create' && $method === 'POST') {
    rate_limit('sync_create', 30, 600);
    if (setting('sync_enabled', '1') === '0') fail('disabled', 'پخش همگام فعلاً غیرفعال است.', 503);
    $user = require_user();
    $uid = (int)$user['id'];
    $in = body();
    $mediaId = (int)($in['media_id'] ?? 0);
    $row = user_can_use_media($uid, $mediaId);
    if ($row === null) fail('not_found', 'اول یک آهنگ یا فیلم ارسال‌شده انتخاب کن.', 404);
    if (!subscription_state($uid)['active']) {
        fail('subscription_required', 'برای ساختن اتاق پخش همگام اول اشتراک فعال بگیر.', 403);
    }
    $pdo = db();
    // One open room per host: close previous ones.
    $pdo->prepare('UPDATE sync_rooms SET closed_at = NOW() WHERE host_id = ? AND closed_at IS NULL')->execute([$uid]);
    $code = unique_code6('sync_rooms');
    $pdo->prepare('INSERT INTO sync_rooms (code, host_id, media_id, created_at, updated_at) VALUES (?, ?, ?, NOW(), NOW())')
        ->execute([$code, $uid, $mediaId]);
    $roomId = (int)$pdo->lastInsertId();
    $name = trim((string)($user['name'] ?? '')) ?: 'میزبان';
    $pdo->prepare('INSERT INTO sync_members (room_id, user_id, name, joined_at, last_seen_at) VALUES (?, ?, ?, NOW(), NOW())')
        ->execute([$roomId, $uid, mb_substr($name, 0, 60)]);
    $pdo->prepare(
        'INSERT INTO sync_state (room_id, media_id, title, kind, position_ms, duration_ms, playing, version, updated_at_ms)
         VALUES (?, ?, ?, ?, 0, ?, 0, 1, ?)'
    )->execute([$roomId, $mediaId, $row['title'], $row['kind'], (int)$row['duration_ms'], (int)(microtime(true) * 1000)]);
    // Optional playlist: the first item is the room's starting song, the rest join the queue.
    $queueIds = [];
    foreach ((array)($in['media_ids'] ?? []) as $qid) {
        $qid = (int)$qid;
        if ($qid > 0 && !in_array($qid, $queueIds, true)) $queueIds[] = $qid;
    }
    if (!in_array($mediaId, $queueIds, true)) array_unshift($queueIds, $mediaId);
    $ins = $pdo->prepare('INSERT INTO sync_queue (room_id, media_id, title, kind, duration_ms, added_at) VALUES (?, ?, ?, ?, ?, NOW())');
    foreach ($queueIds as $qid) {
        $qrow = $qid === $mediaId ? $row : user_can_use_media($uid, $qid);
        if ($qrow === null) continue;
        $ins->execute([$roomId, (int)$qrow['id'], (string)$qrow['title'], (string)$qrow['kind'], (int)$qrow['duration_ms']]);
    }
    $room = $pdo->query('SELECT * FROM sync_rooms WHERE id = ' . $roomId)->fetch();
    stat_bump('sync_room');
    respond(['ok' => true, 'room' => sync_state_for($room, $uid)]);
}

if ($path === '/api/sync/join' && $method === 'POST') {
    rate_limit('sync_join', 60, 600);
    $user = current_user();
    $uid = $user !== null ? (int)$user['id'] : 0;
    $in = body();
    $guestKey = $uid === 0 ? sync_guest_key($in) : '';
    if ($uid === 0 && $guestKey === '') {
        fail('unauthorized', 'برای پیوستن به اتاق یا وارد حساب شو یا از نسخهٔ جدید برنامه استفاده کن.', 401);
    }
    $code = preg_replace('/[^0-9]/', '', to_english_digits((string)($in['code'] ?? ''))) ?? '';
    if (strlen($code) !== 6) fail('invalid_code', 'کد شش رقمی اتاق را کامل وارد کن.');
    $room = sync_room_by_code($code);
    if ($room === null) fail('room_not_found', 'اتاقی با این کد باز نیست.');
    $pdo = db();
    if ($uid === 0) {
        $guestName = clean_text_field($in, 'name', 40);
        $name = $guestName !== '' ? $guestName : 'مهمان آوا';
    } else {
        $name = trim((string)($user['name'] ?? ''));
        if ($name === '') {
            $p = (string)$user['phone'];
            $name = strlen($p) >= 7 ? substr($p, 0, 4) . '***' . substr($p, -2) : 'کاربر آوا';
        }
    }
    $pdo->prepare(
        'INSERT INTO sync_members (room_id, user_id, guest_key, name, joined_at, last_seen_at)
         VALUES (?, ?, ?, ?, NOW(), NOW())
         ON DUPLICATE KEY UPDATE last_seen_at = NOW(), name = VALUES(name)'
    )->execute([$room['id'], $uid, $guestKey, mb_substr($name, 0, 60)]);
    respond(['ok' => true, 'room' => sync_state_for($room, $uid, $guestKey)]);
}

if ($path === '/api/sync/state' && $method === 'GET') {
    $user = current_user();
    $uid = $user !== null ? (int)$user['id'] : 0;
    $guestKey = $uid === 0 ? sync_guest_key($_GET) : '';
    if ($uid === 0 && $guestKey === '') fail('unauthorized', 'ابتدا وارد حساب شوید.', 401);
    $code = preg_replace('/[^0-9]/', '', to_english_digits((string)($_GET['code'] ?? ''))) ?? '';
    $since = (int)($_GET['since'] ?? 0);
    $wait = ($_GET['wait'] ?? '1') === '1';
    $room = sync_room_by_code($code);
    if ($room === null) {
        // Tell the member politely that the host closed the room.
        respond(['ok' => false, 'error' => 'room_closed', 'message' => 'اتاق بسته شد یا دیگر وجود ندارد.', 'room' => null], 200);
    }
    $pdo = db();
    if ($uid > 0) {
        $stmt = $pdo->prepare('SELECT user_id FROM sync_members WHERE room_id = ? AND user_id = ? AND guest_key = \'\' LIMIT 1');
        $stmt->execute([$room['id'], $uid]);
    } else {
        $stmt = $pdo->prepare('SELECT user_id FROM sync_members WHERE room_id = ? AND user_id = 0 AND guest_key = ? LIMIT 1');
        $stmt->execute([$room['id'], $guestKey]);
    }
    if (!$stmt->fetch()) fail('not_member', 'تو عضو این اتاق نیستی.', 403);
    if ($uid > 0) {
        $pdo->prepare('UPDATE sync_members SET last_seen_at = NOW() WHERE room_id = ? AND user_id = ? AND guest_key = \'\'')
            ->execute([$room['id'], $uid]);
    } else {
        $pdo->prepare('UPDATE sync_members SET last_seen_at = NOW() WHERE room_id = ? AND user_id = 0 AND guest_key = ?')
            ->execute([$room['id'], $guestKey]);
    }
    // Short poll: wait up to ~1.1s for a newer version to keep play/pause near instant.
    if ($wait && $since > 0) {
        $deadline = microtime(true) + 1.1;
        while (microtime(true) < $deadline) {
            usleep(180000);
            $st = $pdo->prepare('SELECT version FROM sync_state WHERE room_id = ? LIMIT 1');
            $st->execute([$room['id']]);
            if ((int)$st->fetchColumn() !== $since) break;
        }
    }
    respond(['ok' => true, 'room' => sync_state_for($room, $uid, $guestKey)]);
}

/** Room playlist: host can add songs, remove them and jump to one (multi-song rooms). */
if ($path === '/api/sync/queue' && $method === 'POST') {
    rate_limit('sync_update', 900, 600);
    $user = require_user();
    $uid = (int)$user['id'];
    $in = body();
    $code = preg_replace('/[^0-9]/', '', to_english_digits((string)($in['code'] ?? ''))) ?? '';
    $room = sync_room_by_code($code);
    if ($room === null) fail('room_not_found', 'اتاق بسته شده است.', 404);
    if ((int)$room['host_id'] !== $uid) fail('forbidden', 'فقط میزبان اتاق می‌تواند صف پخش را تغییر دهد.', 403);
    $action = (string)($in['action'] ?? 'add');
    $pdo = db();
    if ($action === 'add') {
        $mediaId = (int)($in['media_id'] ?? 0);
        $row = user_can_use_media($uid, $mediaId);
        if ($row === null) fail('not_found', 'رسانه پیدا نشد.', 404);
        if ((string)$row['kind'] === 'video') fail('invalid_type', 'در اتاق آهنگ، فقط آهنگ می‌شود به صف اضافه کرد.', 415);
        $cnt = $pdo->prepare('SELECT COUNT(*) FROM sync_queue WHERE room_id = ?');
        $cnt->execute([$room['id']]);
        if ((int)$cnt->fetchColumn() >= 50) fail('queue_full', 'صف اتاق پر است (حداکثر ۵۰ آهنگ).', 400);
        $pdo->prepare('INSERT INTO sync_queue (room_id, media_id, title, kind, duration_ms, added_at) VALUES (?, ?, ?, ?, ?, NOW())')
            ->execute([$room['id'], (int)$row['id'], (string)$row['title'], (string)$row['kind'], (int)$row['duration_ms']]);
    } elseif ($action === 'remove') {
        $pdo->prepare('DELETE FROM sync_queue WHERE id = ? AND room_id = ?')
            ->execute([(int)($in['id'] ?? 0), $room['id']]);
    } elseif ($action === 'play') {
        $stmt = $pdo->prepare('SELECT * FROM sync_queue WHERE id = ? AND room_id = ? LIMIT 1');
        $stmt->execute([(int)($in['id'] ?? 0), $room['id']]);
        $q = $stmt->fetch();
        if (!$q) fail('not_found', 'این آهنگ در صف اتاق نیست.', 404);
        $row = media_row((int)$q['media_id']);
        if ($row === null) fail('not_found', 'این رسانه دیگر در دسترس نیست.', 404);
        $nowMs = (int)(microtime(true) * 1000);
        $pdo->prepare(
            'UPDATE sync_state SET media_id = ?, title = ?, kind = ?, position_ms = 0, duration_ms = ?,
                    playing = 1, version = version + 1, updated_at_ms = ? WHERE room_id = ?'
        )->execute([(int)$row['id'], (string)$row['title'], (string)$row['kind'], (int)$row['duration_ms'], $nowMs, $room['id']]);
        $pdo->prepare('UPDATE sync_rooms SET media_id = ?, updated_at = NOW() WHERE id = ?')->execute([(int)$row['id'], $room['id']]);
    } elseif ($action === 'clear') {
        $pdo->prepare('DELETE FROM sync_queue WHERE room_id = ?')->execute([$room['id']]);
    }
    $room = $pdo->query('SELECT * FROM sync_rooms WHERE id = ' . (int)$room['id'])->fetch();
    respond(['ok' => true, 'room' => sync_state_for($room, $uid)]);
}

if ($path === '/api/sync/update' && $method === 'POST') {
    rate_limit('sync_update', 900, 600);
    $user = require_user();
    $uid = (int)$user['id'];
    $in = body();
    $code = preg_replace('/[^0-9]/', '', to_english_digits((string)($in['code'] ?? ''))) ?? '';
    $room = sync_room_by_code($code);
    if ($room === null) fail('room_not_found', 'اتاق بسته شده است.', 404);
    if ((int)$room['host_id'] !== $uid) fail('forbidden', 'فقط میزبان اتاق می‌تواند پخش را کنترل کند.', 403);
    $action = (string)($in['action'] ?? 'sync');
    $pdo = db();
    $stmt = $pdo->prepare('SELECT * FROM sync_state WHERE room_id = ? LIMIT 1');
    $stmt->execute([$room['id']]);
    $st = $stmt->fetch();
    if (!$st) fail('room_not_found', 'وضعیت اتاق پیدا نشد.', 404);
    $nowMs = (int)(microtime(true) * 1000);
    $pos = (int)$st['position_ms'];
    $playing = (int)$st['playing'];
    $duration = (int)$st['duration_ms'];
    $mediaId = (int)$st['media_id'];
    $title = (string)$st['title'];
    $kind = (string)$st['kind'];

    if ($playing === 1) {
        $pos += max(0, $nowMs - (int)$st['updated_at_ms']);
        if ($duration > 0) $pos = min($pos, $duration);
    }
    $reqPos = isset($in['position_ms']) ? max(0, (int)$in['position_ms']) : null;
    if ($action === 'play') {
        if ($reqPos !== null) $pos = $reqPos;
        $playing = 1;
    } elseif ($action === 'pause') {
        if ($reqPos !== null) $pos = $reqPos;
        $playing = 0;
    } elseif ($action === 'seek') {
        if ($reqPos !== null) $pos = $reqPos;
        $playing = isset($in['playing']) ? ((bool)$in['playing'] ? 1 : 0) : $playing;
    } elseif ($action === 'state') {
        // Host heartbeat: the real position and play/pause at the same moment.
        if ($reqPos !== null) $pos = $reqPos;
        if (isset($in['playing'])) $playing = ((bool)$in['playing']) ? 1 : 0;
    } elseif ($action === 'next' || $action === 'prev') {
        // Host skips to the next/previous song of the room playlist.
        $queue = sync_queue_for((int)$room['id']);
        if (!$queue) fail('queue_empty', 'صف اتاق خالی است؛ اول آهنگی به صف اضافه کن.', 400);
        $cur = -1;
        foreach ($queue as $qi => $q) {
            if ((int)$q['media_id'] === $mediaId) { $cur = $qi; break; }
        }
        $count = count($queue);
        $next = $action === 'next'
            ? ($cur < 0 ? 0 : ($cur + 1) % $count)
            : ($cur < 0 ? $count - 1 : ($cur - 1 + $count) % $count);
        $pick = $queue[$next];
        $row = media_row((int)$pick['media_id']);
        if ($row === null) fail('not_found', 'رسانه پیدا نشد.', 404);
        $mediaId = (int)$row['id'];
        $title = (string)$row['title'];
        $kind = (string)$row['kind'];
        $duration = (int)$row['duration_ms'];
        $pos = 0;
        $playing = isset($in['playing']) ? ((bool)$in['playing'] ? 1 : 0) : 1;
    } elseif ($action === 'track') {
        $newId = (int)($in['media_id'] ?? 0);
        $row = user_can_use_media($uid, $newId);
        if ($row === null) fail('not_found', 'رسانه پیدا نشد.', 404);
        $mediaId = (int)$row['id'];
        $title = (string)$row['title'];
        $kind = (string)$row['kind'];
        $duration = (int)$row['duration_ms'];
        $pos = 0;
        $playing = isset($in['playing']) ? ((bool)$in['playing'] ? 1 : 0) : 1;
    } elseif ($reqPos !== null) {
        // Periodic host heartbeat keeps members locked to the real position.
        $pos = $reqPos;
    }
    if ($duration > 0) $pos = min($pos, $duration);
    $pdo->prepare(
        'UPDATE sync_state SET media_id = ?, title = ?, kind = ?, position_ms = ?, duration_ms = ?,
                playing = ?, version = version + 1, updated_at_ms = ? WHERE room_id = ?'
    )->execute([$mediaId, $title, $kind, $pos, $duration, $playing, $nowMs, $room['id']]);
    $pdo->prepare('UPDATE sync_rooms SET media_id = ?, updated_at = NOW() WHERE id = ?')->execute([$mediaId, $room['id']]);
    $pdo->prepare('UPDATE sync_members SET last_seen_at = NOW() WHERE room_id = ? AND user_id = ? AND guest_key = \'\'')->execute([$room['id'], $uid]);
    $room = $pdo->query('SELECT * FROM sync_rooms WHERE id = ' . (int)$room['id'])->fetch();
    respond(['ok' => true, 'room' => sync_state_for($room, $uid)]);
}

if (($path === '/api/sync/leave' || $path === '/api/sync/close') && $method === 'POST') {
    $user = current_user();
    $uid = $user !== null ? (int)$user['id'] : 0;
    $in = body();
    $guestKey = $uid === 0 ? sync_guest_key($in) : '';
    $code = preg_replace('/[^0-9]/', '', to_english_digits((string)($in['code'] ?? ''))) ?? '';
    $room = sync_room_by_code($code);
    if ($room !== null) {
        $pdo = db();
        if ($uid > 0 && (int)$room['host_id'] === $uid) {
            $pdo->prepare('UPDATE sync_rooms SET closed_at = NOW() WHERE id = ?')->execute([$room['id']]);
        } elseif ($path !== '/api/sync/close') {
            if ($uid > 0) {
                $pdo->prepare('DELETE FROM sync_members WHERE room_id = ? AND user_id = ? AND guest_key = \'\'')
                    ->execute([$room['id'], $uid]);
            } elseif ($guestKey !== '') {
                $pdo->prepare('DELETE FROM sync_members WHERE room_id = ? AND user_id = 0 AND guest_key = ?')
                    ->execute([$room['id'], $guestKey]);
            }
        }
    }
    respond(['ok' => true]);
}


json_404();
