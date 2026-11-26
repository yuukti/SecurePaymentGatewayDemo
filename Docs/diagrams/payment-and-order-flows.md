# Order, Payment Integrity, Webhook & Refund Diagrams
## SecurePay Integrity Lab

### 1. Server-Authoritative Order & Payment Verification Flow (With Tamper Defense)

![Server-Authoritative Order & Payment Verification Flow](svg/payment-order-1.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
sequenceDiagram
    autonumber
    actor Cust as Customer (CUST-1001)
    participant OrderAPI as OrderService
    participant PayAPI as PaymentService
    participant DB as PostgreSQL 17
    participant GW as Mock / Razorpay Provider
    participant Audit as AuditService

    Note over Cust,OrderAPI: Phase 1 - Authoritative Order Creation
    Cust->>OrderAPI: POST /api/v1/orders (productId, qty=1, [optional tampered amount=1])
    OrderAPI->>DB: Fetch Product (Premium Service = INR 1500.00, GST 18%)
    OrderAPI->>OrderAPI: BigDecimal math: Base 1500 + GST 270 = 1770.00
    opt Client supplied tampered amount != 1770.00
        OrderAPI->>Audit: Record PAYMENT_TAMPERING (HIGH)
    end
    OrderAPI->>DB: Save immutable Order & OrderItem snapshot (INR 1770.00)
    OrderAPI-->>Cust: 201 Created (ORD-XXXXXXXX, totalAmount=1770.00)

    Note over Cust,GW: Phase 2 - Idempotent Payment Initiation
    Cust->>PayAPI: POST /api/v1/payments/initiate (Idempotency-Key, orderRef, [tampered amount=1])
    PayAPI->>DB: Check Idempotency-Key & verify order.customerId == principal.id
    opt Client tampered amount or status
        PayAPI->>Audit: Record PAYMENT_TAMPERING / STATUS_MANIPULATION (CRITICAL)
    end
    PayAPI->>GW: createGatewayOrder(orderRef, INR 1770.00 ONLY)
    GW-->>PayAPI: gatewayOrderId (mock_ord_...)
    PayAPI->>DB: Save Payment (PENDING, INR 1770.00) + IdempotencyRecord
    PayAPI-->>Cust: 201 Created (authoritativeAmount=1770.00, status=PENDING)

    Note over Cust,GW: Phase 3 - Cryptographic Verification
    Cust->>GW: Complete Checkout / Mock Authorize
    GW-->>Cust: gatewayPaymentId + HMAC-SHA256(gwOrderId|gwPayId|1770.00)
    Cust->>PayAPI: POST /api/v1/payments/verify (gwOrderId, gwPayId, signature)
    PayAPI->>GW: Constant-time HMAC-SHA256 verification against DB amount 1770.00
    alt Signature Valid
        PayAPI->>DB: Payment=SUCCESS, Order=PAID (Single @Transactional)
        PayAPI-->>Cust: 200 OK (status=SUCCESS)
    else Signature Missing / Invalid / Spoofed status=SUCCESS
        PayAPI->>Audit: Record STATUS_MANIPULATION (CRITICAL)
        PayAPI->>DB: Payment=FAILED
        PayAPI-->>Cust: 422 Unprocessable Entity (SEC Event ID)
    end
```

</details>

### 2. Payment State Machine

![Payment State Machine](svg/payment-order-2.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
stateDiagram-v2
    [*] --> CREATED: Order Ready
    CREATED --> PENDING: Gateway Order Created (Authoritative DB Amount)
    PENDING --> SUCCESS: Valid Provider HMAC Verification or Signed Webhook
    PENDING --> FAILED: Invalid HMAC / Gateway Decline
    SUCCESS --> SUCCESS: Idempotent Webhook or Admin Reconcile
    SUCCESS --> [*]: Receipt Issued
    FAILED --> [*]
```

</details>

### 3. Separate Refund Workflow State Machine

![Refund Workflow State Machine](svg/payment-order-3.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
stateDiagram-v2
    [*] --> REQUESTED: Admin Initiates Refund on SUCCESS Payment
    REQUESTED --> PROCESSING: Gateway Refund Call
    PROCESSING --> PROCESSED: Refund Settled & Order Marked REFUNDED
    PROCESSING --> FAILED: Gateway Refund Failure
    PROCESSED --> [*]
```

</details>

### 4. Authenticated Webhook Verification Sequence

![Authenticated Webhook Verification Sequence](svg/payment-order-4.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
sequenceDiagram
    autonumber
    participant Provider as Payment Provider (Mock / Razorpay)
    participant API as PaymentController / PaymentService
    participant Audit as AuditService
    participant DB as PostgreSQL 17

    Provider->>API: POST /api/v1/payments/webhook/{provider}<br/>Header: X-Webhook-Signature
    API->>API: Constant-time HMAC-SHA256(rawBody, webhookSecret)
    alt Invalid Signature
        API->>Audit: Record WEBHOOK_SIGNATURE_INVALID (CRITICAL)
        API-->>Provider: 401 Unauthorized
    else Valid Signature
        API->>DB: Lookup payment by gatewayOrderId
        alt Already SUCCESS
            API-->>Provider: 200 OK (Idempotent No-op)
        else PENDING
            API->>DB: Update Payment=SUCCESS, reconciled=true, Order=PAID
            API-->>Provider: 200 OK
        end
    end
```

</details>
