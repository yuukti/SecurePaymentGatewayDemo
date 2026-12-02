# External Partner Webhooks (Angular, PHP, Mobile), UPPCL 5-DISCOMs & Configurable Multi-Tax Diagrams
## SecurePay Integrity Lab

### 1. External App Integration Architecture (Angular 19 BFF, PHP 8.3, Mobile App)

![External Partner Webhooks and UPPCL Architecture](svg/uppcl-webhooks-1.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
flowchart LR
    subgraph ExternalApps["External Partner Applications (Over TLS 1.3)"]
        ANG["Angular 19 SPA<br/>https://localhost/angular-portal/<br/>+ Node BFF HMAC Signer"]
        PHP["PHP 8.3 BillPay Portal<br/>https://localhost/php-portal/<br/>Server-Side HMAC + webhook-receiver.php"]
        MOB["Mobile App Backend<br/>(Android / iOS / Postman)<br/>Client: UPPCL-MOBILE-APP"]
    end

    NG["Nginx TLS 1.3 Reverse Proxy (:443)"]

    subgraph SecurePay["SecurePay Integrity Lab Backend"]
        WHIN["Signed Inbound Webhook API<br/>HMAC-SHA256 + Timestamp +/-300s + Idempotency-Key"]
        TAX["Configurable Multi-Tax Engine<br/>GST, UP Electricity Duty, Cess, Flat Fees (BigDecimal)"]
        PAY["Authoritative Order & Payment Engine<br/>Postpaid Bill Lookup / Prepaid Bounds Check"]
        WHOUT["Outbound Webhook Dispatcher<br/>Signed X-SecurePay-Signature Callback"]
        DB[("PostgreSQL 17<br/>125 UPPCL Consumers (5 DISCOMs)<br/>tax_configurations | webhook_deliveries")]
    end

    ANG -->|"HTTPS TLS 1.3"| NG
    PHP -->|"HTTPS TLS 1.3"| NG
    MOB -->|"HTTPS TLS 1.3"| NG
    NG --> WHIN
    WHIN --> TAX
    TAX --> PAY
    PAY --> DB
    PAY --> WHOUT
    WHOUT -->|"POST /webhook-receiver.php<br/>(hash_equals verified)"| PHP
    WHOUT -->|"POST /angular-portal/bff/callback<br/>(timingSafeEqual verified)"| ANG
```

</details>

### 2. End-to-End Signed Inbound & Outbound Webhook Sequence (Postpaid & Prepaid)

![Signed Inbound and Outbound Webhook Sequence](svg/uppcl-webhooks-2.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
sequenceDiagram
    autonumber
    participant Ext as Angular BFF / PHP Server / Mobile Backend
    participant SP as SecurePay Integration Webhook API
    participant Tax as Configurable Multi-Tax Engine
    participant DB as PostgreSQL 17 (UPPCL Consumers)
    participant Audit as AuditService

    Ext->>SP: POST /api/v1/integrations/webhooks/create-order-payment<br/>Headers: X-Client-Id, X-Timestamp, X-Webhook-Signature, Idempotency-Key
    SP->>SP: Verify Timestamp (+/-300s) & Constant-Time HMAC-SHA256
    alt Invalid Signature or Stale Timestamp
        SP->>Audit: Record WEBHOOK_SIGNATURE_INVALID / REPLAY_DETECTED
        SP-->>Ext: 401 Unauthorized
    else Signature Valid
        SP->>DB: Fetch UPPCL Consumer (DVVNL / MVVNL / PVVNL / PUVVNL / KESCO)
        SP->>Tax: Compute Active Percentage + Flat Taxes (BigDecimal)
        alt Postpaid Tampered Amount (e.g. INR 1)
            SP->>Audit: Record PAYMENT_TAMPERING (CRITICAL)
            SP->>DB: Create Order & Payment with AUTHORITATIVE UPPCL Bill + Taxes
        else Prepaid Valid Recharge (INR 100 - 50,000)
            SP->>DB: Create Order & Payment with Recharge + Active Taxes
        end
        SP-->>Ext: 201 Created (orderReference, paymentReference, authoritativeAmount, taxLines)
        Ext->>SP: POST /api/v1/integrations/webhooks/complete-mock-payment (Signed)
        SP->>DB: Mark Payment=SUCCESS, Postpaid=PAID or Prepaid Balance + 20-digit STS Token
        SP->>Ext: Outbound POST Callback (X-SecurePay-Signature, payment.succeeded)
        Ext-->>SP: 200 OK (HMAC Verified)
        SP->>DB: Persist OUTBOUND delivery record in webhook_deliveries
    end
```

</details>
