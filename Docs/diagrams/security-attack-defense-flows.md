# Security Attack & Defense Lab Diagrams
## SecurePay Integrity Lab

### 1. All 8 Attack Scenarios vs. Server-Side Defenses

```mermaid
flowchart LR
    subgraph Attacks["Client-Side Tampering Attacks (DevTools / Burp / Postman)"]
        T1["Test 1: Payment Amount\nINR 1,770 -> INR 1"]
        T2["Test 2: Customer Identity\nCUST-1001 -> CUST-1002"]
        T3["Test 3: JWT Payload\nroles: [ADMIN], exp extended"]
        T4["Test 4: Privilege Escalation\nMass-Assign role=ADMIN"]
        T5["Test 5: Payment Status\nInject status=SUCCESS"]
        T6["Test 6: Order IDOR\nSwap orderReference to CUST-1002"]
        T7["Test 7: Replay Attack\nResubmit Payment Request"]
        T8["Test 8: LocalStorage Edit\nModify role/userCode/amount"]
    end

    subgraph Defenses["Authoritative Backend Defenses"]
        D1["DB BigDecimal Pricing\nEnforces INR 1,770\nEvent: PAYMENT_TAMPERING"]
        D2["JWT Principal Binding\nReturns HTTP 403\nEvent: IDENTITY_MANIPULATION"]
        D3["RS256 Public Key Verify\nReturns HTTP 401\nEvent: JWT_INVALID"]
        D4["DTO Allowlist + RBAC\nReturns HTTP 403\nEvent: PRIVILEGE_ESCALATION"]
        D5["HMAC-SHA256 Verification\nReturns HTTP 422\nEvent: STATUS_MANIPULATION"]
        D6["BOLA Ownership Check\nReturns HTTP 403\nEvent: IDOR_ATTEMPT"]
        D7["Idempotency-Key Ledger\nReturns Original Payment (200)\nEvent: REPLAY_DETECTED"]
        D8["Zero Trust in Browser State\nUses Signed JWT + DB Only\nEvent: LOCAL_STORAGE_TAMPER"]
    end

    T1 --> D1
    T2 --> D2
    T3 --> D3
    T4 --> D4
    T5 --> D5
    T6 --> D6
    T7 --> D7
    T8 --> D8
```

### 2. Dual-Environment Isolation & Production Safety Guard

```mermaid
flowchart TD
    Boot["Spring Boot Application Startup"] --> Guard{"VulnerableLabSafetyGuard\nLAB_VULNERABLE_MODE == true?"}
    Guard -->|"false (Default)"| EnvA["Environment A Only\nAll /api/v1/** Hardened\n/api/lab-vulnerable/** returns 404"]
    Guard -->|"true"| ProfCheck{"Active Profile contains\nprod or production?"}
    ProfCheck -->|"YES"| Abort["FATAL: Throw IllegalStateException\nRefuse to Start Application"]
    ProfCheck -->|"NO (Local dev only)"| Dual["Environment A (/api/v1/**) + Isolated Environment B (/api/lab-vulnerable/**)"]
    Dual --> Synthetic["Synthetic In-Memory Store Only\nZero Real DB / Zero Real Gateway Keys\nWarning Banner Displayed"]
```
