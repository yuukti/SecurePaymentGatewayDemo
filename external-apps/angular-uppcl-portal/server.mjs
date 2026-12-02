import express from 'express';
import crypto from 'node:crypto';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const app = express();
const PORT = Number(process.env.PORT || 4200);
const SECUREPAY_API_URL = process.env.SECUREPAY_API_URL || 'http://backend:8080';
const CLIENT_ID = process.env.WEBHOOK_CLIENT_ID || 'UPPCL-ANGULAR-PORTAL';
const WEBHOOK_SECRET = process.env.WEBHOOK_CLIENT_SECRET || 'DemoSecret_AngularPortal_HMAC_2026!';

const receivedCallbacks = [];

app.use(express.json({
  verify: (req, _res, buf) => {
    req.rawBody = buf.toString('utf8');
  }
}));

function sign(timestamp, rawBody) {
  return crypto.createHmac('sha256', WEBHOOK_SECRET).update(`${timestamp}.${rawBody}`).digest('hex');
}

app.get('/healthz', (_req, res) => res.status(200).send('ok'));

// Server-side BFF: signs inbound webhook to SecurePay (HMAC secret NEVER enters Angular browser JS)
app.post('/angular-portal/bff/create-order-payment', async (req, res) => {
  try {
    const rawBody = JSON.stringify(req.body || {});
    const ts = String(Math.floor(Date.now() / 1000));
    const sig = sign(ts, rawBody);
    const idemKey = `ang-${Date.now()}-${crypto.randomBytes(4).toString('hex')}`;
    const upstream = await fetch(`${SECUREPAY_API_URL}/api/v1/integrations/webhooks/create-order-payment`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-Client-Id': CLIENT_ID,
        'X-Timestamp': ts,
        'X-Webhook-Signature': sig,
        'Idempotency-Key': idemKey,
      },
      body: rawBody,
    });
    const text = await upstream.text();
    res.status(upstream.status).type('application/json').send(text);
  } catch (err) {
    res.status(502).json({ message: 'Failed to reach SecurePay backend', detail: String(err) });
  }
});

app.post('/angular-portal/bff/complete-payment', async (req, res) => {
  try {
    const rawBody = JSON.stringify(req.body || {});
    const ts = String(Math.floor(Date.now() / 1000));
    const sig = sign(ts, rawBody);
    const upstream = await fetch(`${SECUREPAY_API_URL}/api/v1/integrations/webhooks/complete-mock-payment`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-Client-Id': CLIENT_ID,
        'X-Timestamp': ts,
        'X-Webhook-Signature': sig,
      },
      body: rawBody,
    });
    const text = await upstream.text();
    res.status(upstream.status).type('application/json').send(text);
  } catch (err) {
    res.status(502).json({ message: 'Failed to complete payment via SecurePay', detail: String(err) });
  }
});

// Outbound Callback Webhook Receiver (pushed by SecurePay upon payment settlement)
app.post('/angular-portal/bff/callback', (req, res) => {
  const ts = req.header('X-SecurePay-Timestamp') || '';
  const sig = req.header('X-SecurePay-Signature') || '';
  const event = req.header('X-SecurePay-Event') || 'payment.succeeded';
  const expected = sign(ts, req.rawBody || '');
  const valid = sig.length === expected.length && crypto.timingSafeEqual(Buffer.from(sig), Buffer.from(expected));

  receivedCallbacks.unshift({
    receivedAt: new Date().toISOString(),
    event,
    deliveryId: req.header('X-Delivery-Id') || 'N/A',
    signatureValid: valid,
    payload: req.body,
  });
  if (receivedCallbacks.length > 30) receivedCallbacks.pop();

  if (!valid) {
    return res.status(401).json({ received: false, error: 'Invalid HMAC signature' });
  }
  return res.status(200).json({ received: true, verified: true });
});

app.get('/angular-portal/bff/callbacks', (_req, res) => {
  res.json(receivedCallbacks);
});

const distDir = path.join(__dirname, 'dist/angular-uppcl-portal/browser');
app.use('/angular-portal', express.static(distDir));
app.get('/angular-portal/*', (_req, res) => {
  res.sendFile(path.join(distDir, 'index.html'));
});

app.listen(PORT, '0.0.0.0', () => {
  console.log(`Angular UPPCL Portal + BFF listening on :${PORT}`);
});
