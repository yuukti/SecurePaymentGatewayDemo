<?php
declare(strict_types=1);
require_once __DIR__ . '/helpers.php';

$discom = strtoupper(trim((string)($_GET['discom'] ?? '')));
$meterType = strtoupper(trim((string)($_GET['meterType'] ?? '')));
$search = trim((string)($_GET['search'] ?? ''));
$selectedAccount = trim((string)($_GET['account'] ?? $_POST['accountNumber'] ?? ''));

$actionResult = null;
$actionBanner = null;
$lastPaymentRef = trim((string)($_POST['paymentReference'] ?? ''));

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $action = (string)($_POST['action'] ?? '');
    if ($action === 'initiate') {
        $payload = ['accountNumber' => $selectedAccount];
        $tamper = !empty($_POST['tamperAmount']);
        if ($tamper) {
            $payload['amount'] = 1.00;
        } elseif (!empty($_POST['rechargeAmount'])) {
            $payload['amount'] = (float)$_POST['rechargeAmount'];
        }
        $idemKey = 'php-' . time() . '-' . bin2hex(random_bytes(4));
        $resp = sp_post_signed('/api/v1/integrations/webhooks/create-order-payment', $payload, $idemKey);
        $actionResult = $resp;
        if ($resp['status'] >= 200 && $resp['status'] < 300) {
            $lastPaymentRef = (string)($resp['data']['paymentReference'] ?? '');
            $tampered = !empty($resp['data']['tamperingDetected']);
            $secId = $resp['data']['securityEventId'] ?? '';
            $actionBanner = [
                'kind' => $tampered ? 'warn' : 'success',
                'text' => ($resp['data']['message'] ?? 'Order & Payment created') . ($secId ? " | Security Event: $secId" : ''),
            ];
        } else {
            $actionBanner = [
                'kind' => 'error',
                'text' => 'Blocked by SecurePay (HTTP ' . $resp['status'] . '): ' . ($resp['data']['message'] ?? 'Rejected'),
            ];
        }
    } elseif ($action === 'complete' || $action === 'spoof') {
        $payload = [
            'paymentReference' => $lastPaymentRef,
            'mode' => $action === 'spoof' ? 'SPOOF_UNSIGNED' : 'TRUSTED_MOCK',
        ];
        $resp = sp_post_signed('/api/v1/integrations/webhooks/complete-mock-payment', $payload);
        $actionResult = $resp;
        if ($resp['status'] >= 200 && $resp['status'] < 300) {
            $tok = $resp['data']['stsToken'] ?? '';
            $actionBanner = [
                'kind' => 'success',
                'text' => 'Payment ' . $lastPaymentRef . ' SETTLED for INR ' . ($resp['data']['authoritativeAmount'] ?? '') . ($tok ? " | STS Token: $tok" : '') . ' (Outbound webhook fired to webhook-receiver.php!)',
            ];
        } else {
            $actionBanner = [
                'kind' => 'warn',
                'text' => 'Blocked as expected (HTTP ' . $resp['status'] . '): ' . ($resp['data']['message'] ?? 'Rejected'),
            ];
        }
    }
}

$qs = http_build_query(array_filter([
    'size' => 125,
    'discom' => $discom,
    'meterType' => $meterType,
    'search' => $search,
]));
$consumersResp = sp_get('/api/v1/integrations/uppcl/consumers?' . $qs);
$consumers = $consumersResp['data']['content'] ?? [];
$totalElements = (int)($consumersResp['data']['totalElements'] ?? 0);

$billDetail = null;
if ($selectedAccount !== '') {
    $bd = sp_get('/api/v1/integrations/uppcl/consumers/' . rawurlencode($selectedAccount));
    if ($bd['status'] === 200) {
        $billDetail = $bd['data'];
    }
}
$callbacks = read_received_callbacks();
$discoms = ['DVVNL', 'MVVNL', 'PVVNL', 'PUVVNL', 'KESCO'];
?>
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <title>UPPCL BillPay Portal — External PHP 8.3 App</title>
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <style>
    * { box-sizing: border-box; }
    body { margin: 0; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background: #f1f5f9; color: #0f172a; }
    header { background: linear-gradient(120deg, #312e81 0%, #4338ca 65%, #3730a3 100%); color: #fff; padding: 18px 28px; display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; }
    header h1 { margin: 0; font-size: 1.35rem; }
    header p { margin: 4px 0 0; font-size: 0.85rem; opacity: 0.9; }
    .container { max-width: 1280px; margin: 20px auto; padding: 0 20px 48px; }
    .card { background: #fff; border: 1px solid #cbd5e1; border-radius: 10px; padding: 18px; margin-bottom: 18px; }
    .tabs { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; }
    .tab { text-decoration: none; padding: 7px 13px; border-radius: 8px; border: 1px solid #cbd5e1; color: #1e293b; font-weight: 600; font-size: 0.85rem; background: #fff; }
    .tab.active { background: #4338ca; color: #fff; border-color: #4338ca; }
    table { width: 100%; border-collapse: collapse; font-size: 0.85rem; }
    th, td { padding: 8px 10px; border-bottom: 1px solid #e2e8f0; text-align: left; }
    th { background: #f8fafc; font-weight: 700; }
    .pill { padding: 2px 8px; border-radius: 999px; font-size: 0.72rem; font-weight: 700; }
    .pill-post { background: #dbeafe; color: #1e40af; }
    .pill-pre { background: #dcfce7; color: #166534; }
    .pill-paid { background: #dcfce7; color: #166534; }
    .pill-unpaid { background: #fef3c7; color: #92400e; }
    .btn { padding: 8px 14px; border-radius: 6px; border: none; cursor: pointer; font-weight: 600; font-size: 0.85rem; text-decoration: none; display: inline-block; }
    .btn-primary { background: #4338ca; color: #fff; }
    .btn-success { background: #15803d; color: #fff; }
    .btn-danger { background: #b91c1c; color: #fff; }
    .grid-2 { display: grid; grid-template-columns: repeat(auto-fit, minmax(340px, 1fr)); gap: 16px; }
    .alert { padding: 12px 14px; border-radius: 8px; margin-bottom: 12px; font-size: 0.88rem; }
    .alert-info { background: #eff6ff; border: 1px solid #93c5fd; color: #1e3a8a; }
    .alert-warn { background: #fef3c7; border: 1px solid #fcd34d; color: #78350f; }
    .alert-success { background: #dcfce7; border: 1px solid #86efac; color: #14532d; }
    .alert-error { background: #fee2e2; border: 1px solid #fca5a5; color: #7f1d1d; }
    pre { background: #0f172a; color: #e2e8f0; padding: 12px; border-radius: 8px; overflow-x: auto; font-size: 0.78rem; }
  </style>
</head>
<body>
<header>
  <div>
    <h1>UPPCL Consumer BillPay &amp; Webhook Receiver — External PHP 8.3 App</h1>
    <p>Server-to-Server PHP <code>hash_hmac('sha256')</code> integration with SecurePay Integrity Lab (Client ID: UPPCL-PHP-PORTAL)</p>
  </div>
  <div>
    <a href="/" style="color:#fff;font-weight:600;font-size:0.85rem;">SecurePay Console</a>
    <a href="/angular-portal/" style="color:#fde68a;margin-left:14px;font-weight:600;font-size:0.85rem;">Switch to Angular Portal</a>
  </div>
</header>

<main class="container">
  <div class="alert alert-info">
    <strong>Server-to-Server PHP Security Pattern:</strong> PHP holds <code>WEBHOOK_CLIENT_SECRET</code> strictly on the server, signs inbound requests to SecurePay via <code>hash_hmac('sha256')</code>, and verifies outbound SecurePay callbacks at <code>/php-portal/webhook-receiver.php</code> using constant-time <code>hash_equals()</code>.
  </div>

  <div class="card">
    <div class="tabs">
      <a class="tab <?= $discom === '' ? 'active' : '' ?>" href="?meterType=<?= urlencode($meterType) ?>&search=<?= urlencode($search) ?>">All 5 DISCOMs (125)</a>
      <?php foreach ($discoms as $d): ?>
        <a class="tab <?= $discom === $d ? 'active' : '' ?>" href="?discom=<?= $d ?>&meterType=<?= urlencode($meterType) ?>&search=<?= urlencode($search) ?>"><?= $d ?> (25)</a>
      <?php endforeach; ?>
    </div>

    <form method="get" style="display:flex;gap:10px;flex-wrap:wrap;margin-bottom:14px;align-items:center;">
      <input type="hidden" name="discom" value="<?= h($discom) ?>">
      <select name="meterType" style="padding:8px;border:1px solid #cbd5e1;border-radius:6px;">
        <option value="">All Meters (Postpaid &amp; Prepaid)</option>
        <option value="POSTPAID" <?= $meterType === 'POSTPAID' ? 'selected' : '' ?>>Postpaid Only (10 / DISCOM)</option>
        <option value="PREPAID" <?= $meterType === 'PREPAID' ? 'selected' : '' ?>>Prepaid Only (15 / DISCOM)</option>
      </select>
      <input type="text" name="search" value="<?= h($search) ?>" placeholder="Search account no, consumer, division..." style="padding:8px;min-width:250px;border:1px solid #cbd5e1;border-radius:6px;">
      <button type="submit" class="btn btn-primary">Filter</button>
      <span style="margin-left:auto;font-size:0.85rem;font-weight:600;">Showing <?= count($consumers) ?> of <?= $totalElements ?> consumers</span>
    </form>

    <div style="overflow-x:auto;max-height:340px;">
      <table>
        <thead>
          <tr>
            <th>Account No</th>
            <th>DISCOM / Division</th>
            <th>Consumer</th>
            <th>Meter Type</th>
            <th>Due / Balance</th>
            <th>Status / Token</th>
            <th>Select</th>
          </tr>
        </thead>
        <tbody>
          <?php foreach ($consumers as $c): ?>
            <tr>
              <td><strong><?= h($c['accountNumber']) ?></strong></td>
              <td><strong><?= h($c['discomCode']) ?></strong><br><small><?= h($c['divisionName']) ?></small></td>
              <td><?= h($c['consumerName']) ?><br><small><?= h($c['tariffCategory']) ?> (<?= h((string)$c['sanctionedLoadKw']) ?> kW)</small></td>
              <td><span class="pill <?= $c['meterType'] === 'POSTPAID' ? 'pill-post' : 'pill-pre' ?>"><?= h($c['meterType']) ?></span></td>
              <td>
                <?php if ($c['meterType'] === 'POSTPAID'): ?>
                  Bill: <strong>₹<?= number_format((float)($c['billAmount'] ?? 0) + (float)($c['latePaymentSurcharge'] ?? 0), 2) ?></strong>
                <?php else: ?>
                  Bal: <strong>₹<?= number_format((float)($c['currentBalance'] ?? 0), 2) ?></strong>
                <?php endif; ?>
              </td>
              <td>
                <?php if ($c['meterType'] === 'POSTPAID'): ?>
                  <span class="pill <?= ($c['billStatus'] ?? '') === 'PAID' ? 'pill-paid' : 'pill-unpaid' ?>"><?= h($c['billStatus'] ?? '') ?></span>
                <?php else: ?>
                  <small><?= h($c['lastStsToken'] ?? 'Ready') ?></small>
                <?php endif; ?>
              </td>
              <td>
                <a class="btn btn-primary" href="?discom=<?= urlencode($discom) ?>&meterType=<?= urlencode($meterType) ?>&account=<?= urlencode($c['accountNumber']) ?>#checkout">Pay / Test</a>
              </td>
            </tr>
          <?php endforeach; ?>
        </tbody>
      </table>
    </div>
  </div>

  <div class="grid-2" id="checkout">
    <div class="card">
      <h2 style="margin-top:0;font-size:1.1rem;">PHP Server-Signed Webhook Checkout</h2>
      <?php if ($actionBanner): ?>
        <div class="alert alert-<?= h($actionBanner['kind']) ?>"><?= h($actionBanner['text']) ?></div>
      <?php endif; ?>

      <?php if (!$billDetail): ?>
        <div class="alert alert-info">Click <strong>Pay / Test</strong> on any UPPCL consumer above to initiate a server-signed webhook payment from PHP 8.3.</div>
      <?php else: $sc = $billDetail['consumer']; ?>
        <p><strong><?= h($sc['consumerName']) ?></strong> — A/C <code><?= h($sc['accountNumber']) ?></code> (<?= h($sc['discomCode']) ?> / <?= h($sc['divisionName']) ?>)</p>
        <p>Meter: <strong><?= h($sc['meterType']) ?></strong> (<?= h($sc['meterNumber']) ?>)</p>

        <?php if (!empty($billDetail['taxCalculation'])): $tc = $billDetail['taxCalculation']; ?>
          <div class="alert alert-info">
            <strong>Authoritative Server Breakdown:</strong><br>
            Principal: ₹<?= number_format((float)$tc['principalAmount'], 2) ?> | Configured Taxes: ₹<?= number_format((float)$tc['totalTaxAmount'], 2) ?> |
            <strong>Grand Total: ₹<?= number_format((float)$tc['grandTotal'], 2) ?></strong>
          </div>
        <?php endif; ?>

        <form method="post" action="?discom=<?= urlencode($discom) ?>&meterType=<?= urlencode($meterType) ?>&account=<?= urlencode($sc['accountNumber']) ?>#checkout">
          <input type="hidden" name="accountNumber" value="<?= h($sc['accountNumber']) ?>">
          <input type="hidden" name="action" value="initiate">
          <?php if ($sc['meterType'] === 'PREPAID'): ?>
            <div style="margin-bottom:10px;">
              <label style="font-weight:600;display:block;margin-bottom:4px;">Prepaid Recharge Amount (₹100 – ₹50,000):</label>
              <input type="number" name="rechargeAmount" value="500" min="1" step="50" style="padding:8px;width:200px;border:1px solid #cbd5e1;border-radius:6px;">
            </div>
          <?php endif; ?>
          <label style="display:flex;align-items:center;gap:8px;margin-bottom:12px;font-weight:600;color:#991b1b;">
            <input type="checkbox" name="tamperAmount" value="1">
            Simulate Hidden-Field Amount Tampering (send ₹1.00)
          </label>
          <button type="submit" class="btn btn-primary">1. Create Order &amp; Payment (Signed PHP Webhook)</button>
        </form>

        <?php if ($lastPaymentRef !== ''): ?>
          <div style="display:flex;gap:10px;margin-top:12px;flex-wrap:wrap;">
            <form method="post" action="?discom=<?= urlencode($discom) ?>&meterType=<?= urlencode($meterType) ?>&account=<?= urlencode($sc['accountNumber']) ?>#checkout">
              <input type="hidden" name="accountNumber" value="<?= h($sc['accountNumber']) ?>">
              <input type="hidden" name="paymentReference" value="<?= h($lastPaymentRef) ?>">
              <input type="hidden" name="action" value="complete">
              <button type="submit" class="btn btn-success">2. Authorize &amp; Settle (<?= h($lastPaymentRef) ?>)</button>
            </form>
            <form method="post" action="?discom=<?= urlencode($discom) ?>&meterType=<?= urlencode($meterType) ?>&account=<?= urlencode($sc['accountNumber']) ?>#checkout">
              <input type="hidden" name="accountNumber" value="<?= h($sc['accountNumber']) ?>">
              <input type="hidden" name="paymentReference" value="<?= h($lastPaymentRef) ?>">
              <input type="hidden" name="action" value="spoof">
              <button type="submit" class="btn btn-danger">Test: Spoof Unsigned SUCCESS</button>
            </form>
          </div>
        <?php endif; ?>

        <?php if ($actionResult): ?>
          <h3 style="font-size:0.9rem;margin-top:14px;">SecurePay Webhook Response (HTTP <?= (int)$actionResult['status'] ?>)</h3>
          <pre><?= h(json_encode($actionResult['data'], JSON_PRETTY_PRINT)) ?></pre>
        <?php endif; ?>
      <?php endif; ?>
    </div>

    <div class="card">
      <h2 style="margin-top:0;font-size:1.1rem;">Received Outbound Webhooks (<code>webhook-receiver.php</code>)</h2>
      <p style="font-size:0.82rem;color:#475569;margin-top:0;">
        Live callbacks pushed by SecurePay upon payment settlement and verified with <code>hash_equals()</code>.
      </p>
      <?php if (empty($callbacks)): ?>
        <div class="alert alert-info">No outbound callbacks received yet. Complete a payment to observe live HMAC-verified delivery.</div>
      <?php else: ?>
        <?php foreach ($callbacks as $cb): $p = $cb['payload'] ?? []; ?>
          <div style="border:1px solid #cbd5e1;border-radius:8px;padding:10px;margin-bottom:10px;background:#f8fafc;">
            <div style="display:flex;justify-content:space-between;font-size:0.8rem;margin-bottom:4px;">
              <strong><?= h($cb['event'] ?? '') ?> — <?= h($p['paymentReference'] ?? '') ?></strong>
              <span class="pill <?= !empty($cb['signatureValid']) ? 'pill-paid' : 'pill-unpaid' ?>">
                <?= !empty($cb['signatureValid']) ? 'HMAC VALID' : 'INVALID SIG' ?>
              </span>
            </div>
            <div style="font-size:0.82rem;">
              A/C: <code><?= h($p['accountNumber'] ?? '') ?></code> (<?= h($p['discomCode'] ?? '') ?>) |
              Paid: <strong>₹<?= h((string)($p['authoritativeAmount'] ?? '')) ?></strong>
              <?php if (!empty($p['stsToken'])): ?> | STS Token: <code><?= h($p['stsToken']) ?></code><?php endif; ?>
            </div>
          </div>
        <?php endforeach; ?>
      <?php endif; ?>
    </div>
  </div>
</main>
</body>
</html>
