<?php
// Shared helpers for the AVA Player API and admin panel.
declare(strict_types=1);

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

function stat_bump(string $metric, int $n = 1): void {
    try {
        db()->prepare(
            'INSERT INTO stats_daily (day, metric, count) VALUES (CURDATE(), ?, ?)
             ON DUPLICATE KEY UPDATE count = count + VALUES(count)'
        )->execute([$metric, $n]);
    } catch (Throwable $e) {
        error_log('ava stat: ' . $e->getMessage());
    }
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

/* ---------------- SMS (ippanel Edge API) ---------------- */

function sms_sender_e164(): string {
    $raw = trim(setting('sms_sender'));
    $digits = preg_replace('/[^0-9]/', '', to_english_digits($raw)) ?? '';
    if ($digits === '') return '';
    if (str_starts_with($digits, '0098')) $digits = substr($digits, 4);
    elseif (str_starts_with($digits, '98')) $digits = substr($digits, 2);
    elseif (str_starts_with($digits, '0')) $digits = substr($digits, 1);
    return '+98' . $digits;
}

function sms_credentials_ready(): bool {
    return trim(setting('sms_api_key')) !== ''
        && trim(setting('sms_otp_pattern')) !== ''
        && sms_sender_e164() !== '';
}

/** Effective state used both by /api/config and request-code. */
function sms_enabled(): bool {
    return sms_credentials_ready() && setting('sms_disabled') !== '1';
}

/**
 * Sends one pattern SMS via IPPanel Edge API and logs the result.
 * Returns [ok, http_code, detail].
 */
function send_pattern_sms(string $phone, string $pattern, array $params, string $purpose): array {
    $key = trim(setting('sms_api_key'));
    $sender = sms_sender_e164();
    if ($key === '' || $pattern === '' || $sender === '') {
        return [false, 0, 'credentials incomplete'];
    }
    $cleanParams = [];
    foreach ($params as $k => $v) {
        if (is_int($v) || (is_string($v) && ctype_digit($v))) $cleanParams[(string)$k] = (int)$v;
        else $cleanParams[(string)$k] = (string)$v;
    }
    $payload = json_encode([
        'sending_type' => 'pattern',
        'from_number' => $sender,
        'code' => $pattern,
        'recipients' => ['+98' . substr($phone, 1)],
        'params' => $cleanParams ?: new stdClass(),
    ], JSON_UNESCAPED_UNICODE);
    $url = 'https://edge.ippanel.com/v1/api/send';
    $result = false;
    $status = 0;
    $err = '';
    if (function_exists('curl_init')) {
        $ch = curl_init($url);
        curl_setopt_array($ch, [
            CURLOPT_POST => true,
            CURLOPT_POSTFIELDS => $payload,
            CURLOPT_HTTPHEADER => ['Content-Type: application/json', 'Authorization: ' . $key],
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_CONNECTTIMEOUT => 8,
            CURLOPT_TIMEOUT => 15,
        ]);
        $result = curl_exec($ch);
        $status = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
        if ($result === false) $err = (string)curl_error($ch);
        curl_close($ch);
    } else {
        $ctx = stream_context_create([
            'http' => [
                'method' => 'POST',
                'header' => "Content-Type: application/json\r\nAuthorization: " . $key . "\r\n",
                'content' => $payload,
                'timeout' => 15,
                'ignore_errors' => true,
            ],
        ]);
        $result = @file_get_contents($url, false, $ctx);
        if (isset($http_response_header[0]) && preg_match('/\s(\d{3})\s/', $http_response_header[0], $m)) {
            $status = (int)$m[1];
        }
    }
    $ok = false;
    $detail = $err;
    if (is_string($result) && $result !== '') {
        $json = json_decode($result, true);
        $meta = is_array($json) ? ($json['meta'] ?? null) : null;
        if (is_array($meta)) {
            $ok = ($status >= 200 && $status < 300) && ($meta['status'] ?? false) === true;
            $detail = (string)($meta['message'] ?? '');
        } else {
            $ok = $status >= 200 && $status < 300;
            $detail = substr($result, 0, 200);
        }
    }
    try {
        db()->prepare(
            'INSERT INTO sms_log (phone, purpose, pattern_code, status, http_code, detail, created_at)
             VALUES (?, ?, ?, ?, ?, ?, NOW())'
        )->execute([$phone, $purpose, $pattern, $ok ? 'ok' : 'fail', $status, mb_substr($detail, 0, 250)]);
    } catch (Throwable $e) {
        error_log('ava sms log: ' . $e->getMessage());
    }
    return [$ok, $status, $detail];
}

function send_otp_sms(string $phone, string $code): bool {
    $pattern = trim(setting('sms_otp_pattern'));
    $param = trim(setting('sms_otp_param', 'code')) ?: 'code';
    [$ok] = send_pattern_sms($phone, $pattern, [$param => $code], 'otp');
    return $ok;
}

/** Fetches a pattern from IPPanel to verify it and discover its variable names. */
function ippanel_get_pattern(string $code): array {
    $key = trim(setting('sms_api_key'));
    if ($key === '' || $code === '') return ['ok' => false, 'error' => 'کلید API یا کد الگو خالی است.'];
    $url = 'https://edge.ippanel.com/v1/api/patterns/' . rawurlencode($code);
    $result = false;
    $status = 0;
    if (function_exists('curl_init')) {
        $ch = curl_init($url);
        curl_setopt_array($ch, [
            CURLOPT_HTTPHEADER => ['Content-Type: application/json', 'Authorization: ' . $key],
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_CONNECTTIMEOUT => 8,
            CURLOPT_TIMEOUT => 15,
        ]);
        $result = curl_exec($ch);
        $status = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
        curl_close($ch);
    } else {
        $ctx = stream_context_create(['http' => [
            'header' => "Content-Type: application/json\r\nAuthorization: " . $key . "\r\n",
            'timeout' => 15, 'ignore_errors' => true,
        ]]);
        $result = @file_get_contents($url, false, $ctx);
    }
    if (!is_string($result) || $result === '') return ['ok' => false, 'error' => 'ارتباط با آیپنل برقرار نشد.'];
    $json = json_decode($result, true);
    if (!is_array($json) || ($json['meta']['status'] ?? false) !== true) {
        $msg = (string)($json['meta']['message'] ?? 'پاسخ نامعتبر از آیپنل');
        return ['ok' => false, 'error' => $msg . ' (کد ' . $status . ')'];
    }
    $data = $json['data'] ?? [];
    $vars = [];
    foreach (($data['variable'] ?? []) as $v) {
        if (is_array($v) && isset($v['name'])) $vars[] = (string)$v['name'];
    }
    return [
        'ok' => true,
        'status' => (string)($data['pattern_status_fa'] ?? $data['pattern_status'] ?? ''),
        'message' => (string)($data['pattern_message'] ?? ''),
        'variables' => $vars,
    ];
}

/* ================= plans (custom, stored in DB) ================= */

function default_plan_rows(): array {
    return [
        ['week', 'یک هفته', 7, 0, '', '', '', 1],
        ['month', 'یک ماه', 30, 0, '', '', '', 2],
        ['3month', 'سه ماه', 90, 0, '', '', '', 3],
        ['6month', 'شش ماه', 180, 0, '', '', '', 4],
        ['year', 'یک سال', 365, 0, '', '', '', 5],
    ];
}

function plan_table_exists(): bool {
    static $exists = null;
    if ($exists === null) {
        try {
            db()->query('SELECT 1 FROM plans LIMIT 1');
            $exists = true;
        } catch (Throwable $e) {
            $exists = false;
        }
    }
    return $exists;
}

/** Creates the plans table and seeds the five classic plans on first use. */
function ensure_plans(): void {
    if (!plan_table_exists()) {
        try {
            db()->exec(
                'CREATE TABLE IF NOT EXISTS plans (
                  id VARCHAR(24) NOT NULL, title VARCHAR(80) NOT NULL, days INT UNSIGNED NOT NULL DEFAULT 30,
                  price INT UNSIGNED NOT NULL DEFAULT 0, description VARCHAR(255) NOT NULL DEFAULT "",
                  badge VARCHAR(40) NOT NULL DEFAULT "", features TEXT NULL,
                  product_myket VARCHAR(120) NOT NULL DEFAULT "", product_bazaar VARCHAR(120) NOT NULL DEFAULT "",
                  sort_order INT NOT NULL DEFAULT 0, active TINYINT(1) NOT NULL DEFAULT 1,
                  gift_eligible TINYINT(1) NOT NULL DEFAULT 1,
                  max_upload_mb INT UNSIGNED NOT NULL DEFAULT 0, monthly_upload_mb INT UNSIGNED NOT NULL DEFAULT 0,
                  max_devices INT UNSIGNED NOT NULL DEFAULT 0, ai_quota INT UNSIGNED NOT NULL DEFAULT 0,
                  created_at DATETIME NOT NULL, updated_at DATETIME NULL, PRIMARY KEY (id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci'
            );
        } catch (Throwable $e) {
            error_log('ava plans table: ' . $e->getMessage());
            return;
        }
    }
    try {
        $count = (int)db()->query('SELECT COUNT(*) FROM plans')->fetchColumn();
        if ($count === 0) {
            $fields = ['week' => 'plan_week', 'month' => 'plan_month', '3month' => 'plan_3month', '6month' => 'plan_6month', 'year' => 'plan_year'];
            $s = settings();
            $stmt = db()->prepare(
                'INSERT IGNORE INTO plans (id, title, days, price, sort_order, created_at) VALUES (?, ?, ?, ?, ?, NOW())'
            );
            foreach (default_plan_rows() as [$id, $title, $days, , , , , $order]) {
                $raw = (string)($s[$fields[$id] ?? ''] ?? '');
                $price = (int)preg_replace('/[^0-9]/', '', to_english_digits($raw));
                $stmt->execute([$id, $title, $days, $price, $order]);
            }
        }
    } catch (Throwable $e) {
        error_log('ava plans seed: ' . $e->getMessage());
    }
}

function plan_features_list(string $raw): array {
    $out = [];
    foreach (preg_split('/\r\n|\r|\n/', $raw) ?: [] as $line) {
        $line = trim($line);
        if ($line !== '') $out[] = mb_substr($line, 0, 120);
    }
    return array_slice($out, 0, 12);
}

function format_price_text(int $price): string {
    if ($price <= 0) return 'رایگان';
    return number_format($price) . ' تومان';
}

function plan_norm(array $row): array {
    $price = (int)$row['price'];
    $myket = trim((string)($row['product_myket'] ?? ''));
    if ($myket === '') $myket = setting('myket_product_id', 'avapro');
    $bazaar = trim((string)($row['product_bazaar'] ?? ''));
    if ($bazaar === '') {
        $bp = json_decode(setting('bazaar_products_json', '{}'), true);
        $b = is_array($bp) ? ($bp[$row['id']] ?? '') : '';
        if (is_array($b)) $b = $b['product_id'] ?? '';
        $bazaar = (string)$b;
    }
    return [
        'id' => (string)$row['id'],
        'title' => (string)$row['title'],
        'days' => (int)$row['days'],
        'price' => $price,
        'price_text' => format_price_text($price),
        'description' => (string)($row['description'] ?? ''),
        'badge' => (string)($row['badge'] ?? ''),
        'features' => plan_features_list((string)($row['features'] ?? '')),
        'product_myket' => $myket,
        'product_bazaar' => $bazaar,
        'active' => (int)($row['active'] ?? 1) === 1,
        'gift_eligible' => (int)($row['gift_eligible'] ?? 1) === 1,
        'max_upload_mb' => (int)($row['max_upload_mb'] ?? 0),
        'monthly_upload_mb' => (int)($row['monthly_upload_mb'] ?? 0),
        'max_devices' => (int)($row['max_devices'] ?? 0),
        'ai_quota' => (int)($row['ai_quota'] ?? 0),
        'sort_order' => (int)($row['sort_order'] ?? 0),
    ];
}

/** All plans ordered for display; $activeOnly hides disabled ones for the app. */
function all_plans(bool $activeOnly = false): array {
    ensure_plans();
    try {
        $sql = 'SELECT * FROM plans ' . ($activeOnly ? 'WHERE active = 1 ' : '') . 'ORDER BY sort_order ASC, created_at ASC';
        $rows = db()->query($sql)->fetchAll();
    } catch (Throwable $e) {
        return [];
    }
    return array_map('plan_norm', $rows);
}

function plan_by_id(string $id): ?array {
    foreach (all_plans(false) as $plan) {
        if ($plan['id'] === $id) return $plan;
    }
    return null;
}

/** Effective limits for a user, falling back to the panel's default values. */
function limit_defaults(): array {
    return [
        'max_upload_mb' => max(0, (int)setting('default_max_upload_mb', '100')),
        'monthly_upload_mb' => max(0, (int)setting('default_monthly_upload_mb', '500')),
        'max_devices' => max(0, (int)setting('default_max_devices', '2')),
        'ai_quota' => max(0, (int)setting('default_ai_quota', '0')),
    ];
}

function limits_for_plan(?array $plan): array {
    $d = limit_defaults();
    if ($plan === null) return $d;
    foreach ($d as $k => $v) {
        if ((int)($plan[$k] ?? 0) > 0) $d[$k] = (int)$plan[$k];
    }
    return $d;
}

/* ================= welcome gift ================= */

function gift_config(): array {
    $amount = max(1, min(3660, (int)setting('gift_amount', '24')));
    $unit = setting('gift_unit', 'hours') === 'days' ? 'days' : 'hours';
    $elig = setting('gift_eligibility', 'no_sub');
    if (!in_array($elig, ['new', 'no_sub', 'all'], true)) $elig = 'no_sub';
    $hours = $unit === 'days' ? $amount * 24 : $amount;
    return [
        'enabled' => setting('gift_enabled', '1') === '1',
        'amount' => $amount,
        'unit' => $unit,
        'hours' => max(1, min(87840, $hours)),
        'eligibility' => $elig,
        'popup_enabled' => setting('gift_popup_enabled', '1') === '1',
        'popup_title' => setting('gift_popup_title', 'تبریک می‌گیم!'),
        'popup_text' => setting('gift_popup_text'),
        'popup_link' => setting('gift_popup_link'),
        'popup_link_label' => setting('gift_popup_link_label', 'بیشتر بدانید'),
        'popup_image' => setting('gift_popup_image'),
    ];
}

function gift_amount_text(int $amount, string $unit): string {
    if ($unit === 'days') {
        return $amount . ' روز';
    }
    return $amount . ' ساعت';
}

function gift_default_text(array $cfg): string {
    $amount = gift_amount_text($cfg['amount'], $cfg['unit']);
    return 'تبریک می‌گیم! ' . $amount . ' هدیهٔ اشتراک آوا گرفتی؛ از همین حالا فعال است.';
}

/** Public (non-secret) gift description for /api/config. */
function gift_public(): array {
    $g = gift_config();
    return [
        'enabled' => $g['enabled'],
        'amount' => $g['amount'],
        'unit' => $g['unit'],
        'popup_enabled' => $g['popup_enabled'],
        'popup_title' => $g['popup_title'],
        'popup_text' => $g['popup_text'] !== '' ? $g['popup_text'] : gift_default_text($g),
        'popup_link' => $g['popup_link'],
        'popup_link_label' => $g['popup_link_label'],
        'popup_image' => $g['popup_image'],
    ];
}

/** State of the user's gift + whether the celebration popup is still pending. */
function gift_state(int $userId): array {
    $g = gift_config();
    $row = null;
    try {
        $stmt = db()->prepare('SELECT amount, unit, popup_seen, created_at FROM user_gifts WHERE user_id = ? LIMIT 1');
        $stmt->execute([$userId]);
        $row = $stmt->fetch() ?: null;
    } catch (Throwable $e) {
        error_log('ava gift state: ' . $e->getMessage());
    }
    $has = $row !== null;
    $pending = $has && $g['popup_enabled'] && (int)$row['popup_seen'] === 0 && !empty($g['popup_title'] . $g['popup_text']);
    return [
        'received' => $has,
        'amount' => $has ? (int)$row['amount'] : 0,
        'unit' => $has ? (string)$row['unit'] : 'hours',
        'received_at' => $has ? (string)$row['created_at'] : '',
        'popup_pending' => $pending,
        'popup_title' => $pending ? $g['popup_title'] : '',
        'popup_text' => $pending ? ($g['popup_text'] !== '' ? $g['popup_text'] : gift_default_text($g)) : '',
        'popup_link' => $pending ? $g['popup_link'] : '',
        'popup_link_label' => $pending ? $g['popup_link_label'] : '',
        'popup_image' => $pending ? $g['popup_image'] : '',
    ];
}

/**
 * Decides whether a user should get the welcome gift right now.
 * Returns [$hours, $amount, $unit] or null.
 */
function gift_entitlement(array $user, bool $justCreated): ?array {
    $g = gift_config();
    if (!$g['enabled']) return null;
    $uid = (int)$user['id'];
    try {
        $stmt = db()->prepare('SELECT id FROM user_gifts WHERE user_id = ? LIMIT 1');
        $stmt->execute([$uid]);
        if ($stmt->fetch()) return null;
        if ($g['eligibility'] === 'new' && !$justCreated) return null;
        if ($g['eligibility'] === 'no_sub') {
            $stmt = db()->prepare('SELECT COUNT(*) FROM subscriptions WHERE user_id = ? AND expires_at > NOW()');
            $stmt->execute([$uid]);
            if ((int)$stmt->fetchColumn() > 0) return null;
        }
    } catch (Throwable $e) {
        error_log('ava gift check: ' . $e->getMessage());
        return null;
    }
    return [$g['hours'], $g['amount'], $g['unit']];
}

/* ================= media helpers ================= */

function media_public_base(): string {
    $base = rtrim(trim(setting('media_public_url', 'https://ava.signalmajazi.ir/media')), '/');
    return $base !== '' ? $base : 'https://ava.signalmajazi.ir/media';
}

function media_public(array $row): array {
    $storedUrl = trim((string)($row['public_url'] ?? ''));
    if ($storedUrl !== '') {
        $url = $storedUrl;
    } else {
        $url = media_public_base() . '/' . $row['token'];
        $url .= '.' . pathinfo((string)($row['file_name'] ?? ''), PATHINFO_EXTENSION);
    }
    return [
        'id' => (int)$row['id'],
        'title' => (string)$row['title'],
        'artist' => (string)($row['artist'] ?? ''),
        'kind' => (string)$row['kind'],
        'mime' => (string)$row['mime'],
        'size_bytes' => (int)$row['size_bytes'],
        'size_text' => format_bytes((int)$row['size_bytes']),
        'duration_ms' => (int)($row['duration_ms'] ?? 0),
        'url' => $url,
        'created_at' => (string)$row['created_at'],
    ];
}

function format_bytes(int $bytes): string {
    if ($bytes >= 1073741824) return round($bytes / 1073741824, 1) . ' گیگابایت';
    if ($bytes >= 1048576) return round($bytes / 1048576, 1) . ' مگابایت';
    if ($bytes >= 1024) return round($bytes / 1024) . ' کیلوبایت';
    return $bytes . ' بایت';
}

/** Random unique 6-digit code for the given table (share codes or sync rooms). */
function unique_code6(string $table): string {
    $column = $table === 'sync_rooms' ? 'code' : 'code';
    for ($i = 0; $i < 25; $i++) {
        $code = (string)random_int(100000, 999999);
        if ($table === 'sync_rooms') {
            $stmt = db()->prepare('SELECT id FROM sync_rooms WHERE code = ? AND closed_at IS NULL LIMIT 1');
        } else {
            $stmt = db()->prepare("SELECT id FROM $table WHERE $column = ? AND (used_at IS NULL) AND expires_at > NOW() LIMIT 1");
        }
        $stmt->execute([$code]);
        if (!$stmt->fetch()) return $code;
    }
    // Extremely unlikely: fall back to a longer scan.
    return str_pad((string)random_int(0, 999999), 6, '0', STR_PAD_LEFT);
}

function media_quota_used(int $userId): int {
    try {
        $stmt = db()->prepare('SELECT used_bytes FROM media_quota WHERE user_id = ? AND month = ?');
        $stmt->execute([$userId, date('Y-m')]);
        return (int)$stmt->fetchColumn();
    } catch (Throwable $e) {
        return 0;
    }
}

function media_quota_add(int $userId, int $bytes): void {
    db()->prepare(
        'INSERT INTO media_quota (user_id, month, used_bytes) VALUES (?, ?, ?)
         ON DUPLICATE KEY UPDATE used_bytes = used_bytes + VALUES(used_bytes)'
    )->execute([$userId, date('Y-m'), $bytes]);
}

/* ---------------- Download host (FTP) ---------------- */

/** Reads the FTP settings that the admin panel saves. */
function ftp_config(): array {
    $port = (int)preg_replace('/[^0-9]/', '', to_english_digits(setting('ftp_port', '21')));
    if ($port < 1 || $port > 65535) $port = 21;
    $path = '/' . trim(setting('ftp_base_path', '/www/ava'), '/');
    if ($path === '/') $path = '/www/ava';
    $public = rtrim(trim(setting('dl_public_url')), '/');
    // The FTP path starts with /www, but a public download link never contains www:
    // strip a leading www. from the host and a /www segment from the path.
    $public = preg_replace('~^(https?://)www\.~i', '$1', $public) ?? $public;
    $public = preg_replace('~^(https?://[^/]+)/www(?=/|$)~i', '$1', $public) ?? $public;
    $public = preg_replace('~^(https?://[^/]+)/www(?=/|$)~i', '$1', $public) ?? $public;
    return [
        'enabled' => setting('ftp_enabled') === '1',
        'host' => trim(setting('ftp_host', 'hostdl.co')),
        'port' => $port,
        'user' => trim(setting('ftp_user')),
        'pass' => (string)setting('ftp_pass'),
        'path' => $path,
        'public' => $public,
    ];
}

/** Returns a human-readable problem with the saved FTP settings, or null when ready. */
function ftp_problem(array $c): ?string {
    if ($c['host'] === '') return 'هاست FTP خالی است.';
    if ($c['user'] === '') return 'نام کاربری FTP خالی است.';
    if ($c['pass'] === '') return 'رمز FTP خالی است.';
    if (!function_exists('ftp_connect')) return 'افزونهٔ FTP روی سرور PHP فعال نیست.';
    return null;
}

/**
 * Connects, logs in and enters the base path (creating it if needed).
 * Returns [$connection, error]; on failure the first item is null.
 */
function ftp_open(array $c) {
    $problem = ftp_problem($c);
    if ($problem !== null) return [null, $problem];
    $conn = @ftp_connect($c['host'], $c['port'], 8);
    if (!$conn) {
        return [null, 'اتصال به ' . $c['host'] . ':' . $c['port'] . ' برقرار نشد (هاست، پورت یا DNS را بررسی کن).'];
    }
    if (!@ftp_login($conn, $c['user'], $c['pass'])) {
        @ftp_close($conn);
        return [null, 'نام کاربری یا رمز FTP پذیرفته نشد.'];
    }
    @ftp_set_option($conn, FTP_TIMEOUT_SEC, 20);
    @ftp_pasv($conn, true);
    if (!@ftp_chdir($conn, $c['path'])) {
        $parts = array_values(array_filter(explode('/', trim($c['path'], '/')), static fn($p) => $p !== ''));
        @ftp_chdir($conn, '/');
        $made = '';
        foreach ($parts as $part) {
            if (@ftp_chdir($conn, $part)) {
                $made .= '/' . $part;
                continue;
            }
            if (@ftp_mkdir($conn, $part)) {
                @ftp_chdir($conn, $part);
                $made .= '/' . $part;
                continue;
            }
            @ftp_close($conn);
            return [null, 'مسیر «' . $c['path'] . '» روی هاست پیدا نشد و ساخته هم نشد (تا «' . ($made ?: '/') . '»).'];
        }
    }
    return [$conn, ''];
}

/**
 * Tests the FTP connection and one real upload, then verifies the file over HTTP.
 * Returns ['ok' => bool, 'at' => string, 'steps' => [['title','ok','detail'], ...]].
 */
function ftp_test(array $c, bool $upload, bool $publicCheck): array {
    $steps = [];
    $at = date('Y-m-d H:i:s');
    [$conn, $err] = ftp_open($c);
    if (!$conn) {
        return ['ok' => false, 'at' => $at, 'steps' => [
            ['title' => 'اتصال و ورود', 'ok' => false, 'detail' => $err],
        ]];
    }
    $steps[] = ['title' => 'اتصال و ورود', 'ok' => true, 'detail' => $c['host'] . ':' . $c['port'] . ' — مسیر ' . $c['path']];
    if (!$upload) {
        @ftp_close($conn);
        $ok = true;
        foreach ($steps as $st) $ok = $ok && $st['ok'];
        return ['ok' => $ok, 'at' => $at, 'steps' => $steps];
    }

    // Fixed name: if the host does not allow deleting over FTP, each run just
    // overwrites the same test file instead of piling up leftovers.
    $name = 'ava-connection-test.txt';
    $tmp = @tempnam(sys_get_temp_dir(), 'avaftp');
    if ($tmp === false) {
        @ftp_close($conn);
        $steps[] = ['title' => 'ساخت فایل آزمایشی', 'ok' => false, 'detail' => 'فایل موقت روی سرور ساخته نشد.'];
        return ['ok' => false, 'at' => $at, 'steps' => $steps];
    }
    // ~512 KB so the measured speed is meaningful.
    $payload = str_repeat("AVA Player download-host upload test " . date('c') . "\n", 12000);
    @file_put_contents($tmp, $payload);
    $bytes = (int)strlen($payload);
    $t0 = microtime(true);
    $put = @ftp_put($conn, $name, $tmp, FTP_BINARY);
    $ms = max(1, (int)round((microtime(true) - $t0) * 1000));
    if (!$put) {
        @unlink($tmp);
        @ftp_close($conn);
        $steps[] = ['title' => 'آپلود آزمایشی', 'ok' => false, 'detail' => 'ارسال فایل به هاست انجام نشد (دسترسی نوشتن پوشه را بررسی کن).'];
        return ['ok' => false, 'at' => $at, 'steps' => $steps];
    }
    $size = (int)@ftp_size($conn, $name);
    // Some hosts report -1 for size on an existing overwritten file; only fail
    // when the reported size is a real mismatch.
    $sizeOk = $size < 0 || $size === $bytes;
    $speed = (int)round($bytes / 1024 / ($ms / 1000));
    $steps[] = [
        'title' => 'آپلود آزمایشی',
        'ok' => $sizeOk,
        'detail' => $sizeOk
            ? 'فایل ' . format_bytes($bytes) . ' در ' . $ms . ' میلی‌ثانیه (' . number_format($speed) . ' کیلوبایت بر ثانیه)'
            : 'حجم فایل روی هاست با فایل اصلی یکسان نیست (' . $size . ' از ' . $bytes . ' بایت).',
    ];
    $uploadOk = $sizeOk;
    @unlink($tmp);

    $publicOk = null;
    if ($publicCheck && $c['public'] !== '') {
        $url = $c['public'] . '/' . $name;
        $code = 0;
        $body = false;
        if (function_exists('curl_init')) {
            $ch = curl_init($url);
            curl_setopt_array($ch, [
                CURLOPT_RETURNTRANSFER => true,
                CURLOPT_CONNECTTIMEOUT => 8,
                CURLOPT_TIMEOUT => 15,
                CURLOPT_FOLLOWLOCATION => true,
                CURLOPT_MAXREDIRS => 3,
                CURLOPT_SSL_VERIFYPEER => false,
            ]);
            $body = curl_exec($ch);
            $code = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
            curl_close($ch);
        } else {
            $ctx = stream_context_create(['http' => ['timeout' => 15, 'ignore_errors' => true]]);
            $body = @file_get_contents($url, false, $ctx);
            if (isset($http_response_header[0]) && preg_match('/\s(\d{3})\s/', $http_response_header[0], $m)) {
                $code = (int)$m[1];
            }
        }
        $served = $code >= 200 && $code < 300 && is_string($body) && str_contains($body, 'AVA Player download-host');
        $publicOk = $served;
        $steps[] = [
            'title' => 'دسترسی عمومی لینک دانلود',
            'ok' => $served,
            'detail' => $served
                ? 'لینک «' . $url . '» فایل آزمایشی را درست برگرداند (کد ' . $code . ').'
                : 'لینک «' . $url . '» قابل دسترسی نیست (کد ' . $code . '). اتصال و آپلود FTP سالم است ولی این آدرس به پوشهٔ ' . $c['path'] . ' وصل نیست؛ آدرس عمومی/دامنه یا ساب‌دامین را در پنل هاست بررسی کن.',
        ];
    } elseif ($publicCheck) {
        $publicOk = false;
        $steps[] = ['title' => 'دسترسی عمومی لینک دانلود', 'ok' => false, 'detail' => 'آدرس عمومی دانلود خالی است.'];
    }

    // Hosts that allow upload but not delete over FTP are common; overwriting
    // the fixed test file is enough, so cleanup never fails the whole test.
    $deleted = (bool)@ftp_delete($conn, $name);
    if (!$deleted) {
        $raw = @ftp_raw($conn, 'DELE ' . $name);
        $deleted = is_array($raw) && isset($raw[0]) && str_starts_with((string)$raw[0], '250');
    }
    $steps[] = [
        'title' => 'پاک‌سازی فایل آزمایشی',
        'ok' => true,
        'detail' => $deleted
            ? 'فایل آزمایشی از هاست حذف شد.'
            : 'هاست اجازهٔ حذف از طریق FTP نداد؛ در پنل هاست (جزئیات سرویس «هاست دانلود») دسترسی Delete را باز کن، یا فایل‌های آزمایشی با نام ثابت هر بار بازنویسی می‌شوند.',
    ];
    @ftp_close($conn);
    // Connection + real upload decide the main status; the public link is
    // reported separately as a warning when it is not served.
    $coreOk = $uploadOk;
    $warning = ($publicOk === false) ? 'اتصال و آپلود FTP سالم است، ولی لینک عمومی دانلود در دسترس نیست.' : '';
    return ['ok' => $coreOk, 'public_ok' => $publicOk, 'warning' => $warning, 'at' => $at, 'steps' => $steps];
}

function ftp_last_result(): ?array {
    $raw = setting('ftp_last_result');
    if ($raw === '') return null;
    $j = json_decode($raw, true);
    return is_array($j) ? $j : null;
}

function ftp_save_result(array $res): void {
    db()->prepare('INSERT INTO settings (name, value) VALUES (?, ?) ON DUPLICATE KEY UPDATE value = VALUES(value)')
        ->execute(['ftp_last_result', json_encode($res, JSON_UNESCAPED_UNICODE)]);
}

/**
 * True only when the download host is enabled AND the last real test showed the
 * public link actually serves the uploaded file. Media is moved to the download
 * host only in that case; otherwise it stays on our own /media/ host.
 */
function ftp_public_ready(): bool {
    $c = ftp_config();
    if (!$c['enabled'] || $c['public'] === '') return false;
    $last = ftp_last_result();
    return $last !== null && !empty($last['ok']) && (($last['public_ok'] ?? null) === true);
}

/**
 * Uploads a stored media file to the download host over FTP and returns its
 * public URL, or null when FTP is not ready / the upload failed.
 */
function media_ftp_store(string $localPath, string $storedName): ?string {
    if (!is_file($localPath) || !ftp_public_ready()) return null;
    $c = ftp_config();
    [$conn, $err] = ftp_open($c);
    if (!$conn) return null;
    $ok = (bool)@ftp_put($conn, $storedName, $localPath, FTP_BINARY);
    if ($ok) {
        $remoteSize = (int)@ftp_size($conn, $storedName);
        $localSize = (int)@filesize($localPath);
        if ($remoteSize >= 0 && $remoteSize !== $localSize) $ok = false;
    }
    @ftp_close($conn);
    if (!$ok) return null;
    return rtrim($c['public'], '/') . '/' . rawurlencode($storedName);
}
