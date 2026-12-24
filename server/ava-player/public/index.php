<?php
// AVA Player public API — https://ava.signalmajazi.ir
declare(strict_types=1);

require __DIR__ . '/../config.php';

header('Content-Type: application/json; charset=utf-8');
header('Access-Control-Allow-Origin: *');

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

$path = parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH) ?: '/';
$method = $_SERVER['REQUEST_METHOD'] ?? 'GET';

if ($path === '/api/config' && $method === 'GET') {
    $s = settings();
    $on = fn(string $k): bool => ($s[$k] ?? '0') === '1';
    echo json_encode([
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
                'products' => json_decode($s['bazaar_products_json'] ?? '{}', true) ?: new stdClass(),
            ],
        ],
        'support' => [
            'email' => $s['support_email'] ?? '',
            'bale' => $s['support_bale'] ?? '',
        ],
    ], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

if ($path === '/api/health') {
    echo json_encode(['ok' => true, 'time' => date('c')]);
    exit;
}

http_response_code(404);
echo json_encode(['ok' => false, 'error' => 'not_found']);
