# Payment Integrity Testing Guide
## SecurePay Integrity Lab

### 1. Authoritative Monetary Pipeline
1. **Product Catalog**: Prices (`base_price`) and GST (`gst_percentage`) live in PostgreSQL as `NUMERIC(12,2)` and are computed in Java with `BigDecimal` (`RoundingMode.HALF_UP`). Example: Premium Service = ₹1,500.00 + 18% GST (₹270.00) = **₹1,770.00**.
2. **Immutable Order Snapshot**: `POST /api/v1/orders` writes `unit_price_snapshot` and `gst_percentage_snapshot` into `order_items`. Editing product prices later never alters existing orders.
3. **Authoritative Payment Initiation**: `POST /api/v1/payments/initiate` reads `order.totalAmount` from PostgreSQL and ignores any client-supplied `amount` or `status`. If a mismatch is supplied (e.g., `amount: 1.00`), the backend records a `CRITICAL` `PAYMENT_TAMPERING` security event and still creates the gateway order for ₹1,770.00.
4. **Cryptographic Payment Verification**: `POST /api/v1/payments/verify` rejects client-supplied `status: "SUCCESS"` with HTTP `422` (`STATUS_MANIPULATION`) unless accompanied by a valid constant-time `HMAC-SHA256` signature bound to `gatewayOrderId|gatewayPaymentId|authoritativeAmount`.
5. **Authenticated Webhooks**: `POST /api/v1/payments/webhook/{provider}` verifies `X-Webhook-Signature` using `MessageDigest.isEqual` before idempotently transitioning payment state.
6. **Idempotency & Replay Prevention**: Mandatory `Idempotency-Key` header backed by unique constraint on `payments(idempotency_key)` and `idempotency_records`. Replays return the original payment record without creating duplicate charges.

### 2. Manual Browser DevTools Verification Procedure
1. Sign in as `customer@securepay.demo` / `Customer@12345`.
2. Create an order for **Premium Service** (₹1,770.00).
3. Open **Chrome/Firefox DevTools** -> **Network** tab (or **Application -> Local Storage**).
4. In the **Payments** screen, toggle **Simulate Client Amount Tampering** (`₹1.00`) OR replay the fetch request via DevTools "Copy as fetch" modifying `"amount": 1.00` and `"status": "SUCCESS"`.
5. Inspect the JSON response: `payment.authoritativeAmount` is `1770.00`, `payment.status` is `PENDING`, `tamperingDetected: true`, and `securityEventId` references the logged `PAYMENT_TAMPERING` event.
6. Click **Spoof SUCCESS** on the pending payment -> observe HTTP `422` rejection.
7. Click **Authorize & Verify** -> provider signs HMAC-SHA256 for ₹1,770.00 -> backend verifies -> payment becomes `SUCCESS` and receipt is unlocked.
