<?php
declare(strict_types=1);

const SECUREPAY_API_URL = 'http://backend:8080';
const PHP_CLIENT_ID = 'UPPCL-PHP-PORTAL';
const PHP_WEBHOOK_SECRET = 'DemoSecret_PhpPortal_HMAC_2026!';
const WEBHOOK_LOG_FILE = '/var/lib/php-webhooks/callbacks.json';

function h(?string $s): string {
    return htmlspecialchars((string)$s, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
}

function sp_hmac(string $timestamp, string $rawBody): string {
    $secret = getenv('WEBHOOK_CLIENT_SECRET') ?: PHP_WEBHOOK_SECRET;
    return hash_hmac('sha256', $timestamp . '.' . $rawBody, $secret);
}

function sp_get(string $path): array {
    $base = getenv('SECUREPAY_API_URL') ?: SECUREPAY_API_URL;
    $ch = curl_init($base . $path);
    curl_setopt_array($ch, [
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_TIMEOUT => 10,
        CURLOPT_HTTPHEADER => ['Accept: application/json'],
    ]);
    $body = curl_exec($ch);
    $status = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    return ['status' => $status, 'data' => json_decode($body ?: '{}', true) ?: []];
}

function sp_post_signed(string $path, array $payload, ?string $idempotencyKey = null): array {
    $base = getenv('SECUREPAY_API_URL') ?: SECUREPAY_API_URL;
    $clientId = getenv('WEBHOOK_CLIENT_ID') ?: PHP_CLIENT_ID;
    $rawBody = json_encode($payload, JSON_UNESCAPED_SLASHES);
    $ts = (string)time();
    $sig = sp_hmac($ts, $rawBody);

    $headers = [
        'Content-Type: application/json',
        'X-Client-Id: ' . $clientId,
        'X-Timestamp: ' . $ts,
        'X-Webhook-Signature: ' . $sig,
    ];
    if ($idempotencyKey !== null) {
        $headers[] = 'Idempotency-Key: ' . $idempotencyKey;
    }

    $ch = curl_init($base . $path);
    curl_setopt_array($ch, [
        CURLOPT_POST => true,
        CURLOPT_POSTFIELDS => $rawBody,
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_TIMEOUT => 12,
        CURLOPT_HTTPHEADER => $headers,
    ]);
    $body = curl_exec($ch);
    $status = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    return ['status' => $status, 'raw' => $body ?: '{}', 'data' => json_decode($body ?: '{}', true) ?: []];
}

function read_received_callbacks(): array {
    if (!file_exists(WEBHOOK_LOG_FILE)) return [];
    $json = file_get_contents(WEBHOOK_LOG_FILE);
    $arr = json_decode($json ?: '[]', true);
    return is_array($arr) ? $arr : [];
}
