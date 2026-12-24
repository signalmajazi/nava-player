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
