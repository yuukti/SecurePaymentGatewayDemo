<?php
declare(strict_types=1);
require_once __DIR__ . '/helpers.php';

header('Content-Type: application/json');

$rawBody = file_get_contents('php://input') ?: '';
$ts = $_SERVER['HTTP_X_SECUREPAY_TIMESTAMP'] ?? '';
$sig = $_SERVER['HTTP_X_SECUREPAY_SIGNATURE'] ?? '';
$event = $_SERVER['HTTP_X_SECUREPAY_EVENT'] ?? 'payment.succeeded';
$deliveryId = $_SERVER['HTTP_X_DELIVERY_ID'] ?? 'N/A';

$expected = sp_hmac($ts, $rawBody);
$valid = ($sig !== '' && hash_equals($expected, $sig));

$entry = [
    'receivedAtUtc' => gmdate('c'),
    'event' => $event,
    'deliveryId' => $deliveryId,
    'signatureValid' => $valid,
    'payload' => json_decode($rawBody, true) ?: [],
];

$existing = read_received_callbacks();
array_unshift($existing, $entry);
$existing = array_slice($existing, 0, 30);
file_put_contents(WEBHOOK_LOG_FILE, json_encode($existing, JSON_PRETTY_PRINT), LOCK_EX);

if (!$valid) {
    http_response_code(401);
    echo json_encode(['received' => false, 'error' => 'Invalid X-SecurePay-Signature HMAC']);
    exit;
}

http_response_code(200);
echo json_encode(['received' => true, 'verified' => true, 'deliveryId' => $deliveryId]);
