# Security Attack & Defense Lab Diagrams
## SecurePay Integrity Lab

### 1. All 8 Attack Scenarios vs. Server-Side Defenses

![All 8 Attack Scenarios vs Server-Side Defenses](svg/security-lab-1.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
flowchart LR
    subgraph Attacks["Client-Side Tampering Attacks (DevTools / Burp / Postman)"]
        T1["Test 1: Payment Amount<br/>INR 1,770 -> INR 1"]
        T2["Test 2: Customer Identity<br/>CUST-1001 -> CUST-1002"]
        T3["Test 3: JWT Payload<br/>roles: [ADMIN], exp extended"]
        T4["Test 4: Privilege Escalation<br/>Mass-Assign role=ADMIN"]
        T5["Test 5: Payment Status<br/>Inject status=SUCCESS"]
        T6["Test 6: Order IDOR<br/>Swap orderReference to CUST-1002"]
        T7["Test 7: Replay Attack<br/>Resubmit Payment Request"]
        T8["Test 8: LocalStorage Edit<br/>Modify role/userCode/amount"]
    end

    subgraph Defenses["Authoritative Backend Defenses"]
        D1["DB BigDecimal Pricing<br/>Enforces INR 1,770<br/>Event: PAYMENT_TAMPERING"]
        D2["JWT Principal Binding<br/>Returns HTTP 403<br/>Event: IDENTITY_MANIPULATION"]
        D3["RS256 Public Key Verify<br/>Returns HTTP 401<br/>Event: JWT_INVALID"]
        D4["DTO Allowlist + RBAC<br/>Returns HTTP 403<br/>Event: PRIVILEGE_ESCALATION"]
        D5["HMAC-SHA256 Verification<br/>Returns HTTP 422<br/>Event: STATUS_MANIPULATION"]
        D6["BOLA Ownership Check<br/>Returns HTTP 403<br/>Event: IDOR_ATTEMPT"]
        D7["Idempotency-Key Ledger<br/>Returns Original Payment (200)<br/>Event: REPLAY_DETECTED"]
        D8["Zero Trust in Browser State<br/>Uses Signed JWT + DB Only<br/>Event: LOCAL_STORAGE_TAMPER"]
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

</details>

### 2. Dual-Environment Isolation & Production Safety Guard

![Dual-Environment Isolation & Production Safety Guard](svg/security-lab-2.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
flowchart TD
    Boot["Spring Boot Application Startup"] --> Guard{"VulnerableLabSafetyGuard<br/>LAB_VULNERABLE_MODE == true?"}
    Guard -->|"false (Default)"| EnvA["Environment A Only<br/>All /api/v1/** Hardened<br/>/api/lab-vulnerable/** returns 404"]
    Guard -->|"true"| ProfCheck{"Active Profile contains<br/>prod or production?"}
    ProfCheck -->|"YES"| Abort["FATAL: Throw IllegalStateException<br/>Refuse to Start Application"]
    ProfCheck -->|"NO (Local dev only)"| Dual["Environment A (/api/v1/**) + Isolated Environment B (/api/lab-vulnerable/**)"]
    Dual --> Synthetic["Synthetic In-Memory Store Only<br/>Zero Real DB / Zero Real Gateway Keys<br/>Warning Banner Displayed"]
```

</details>
