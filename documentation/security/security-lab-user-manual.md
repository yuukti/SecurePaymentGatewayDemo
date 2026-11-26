# Security Attack & Defense Lab User Manual
## SecurePay Integrity Lab

### 1. Overview
Navigate to **Security Attack & Defense Lab** (`/security-lab`) to interactively reproduce and verify all 8 client-side manipulation attack classes against real server-side controls using synthetic data.

### 2. Covered Attack & Defense Scenarios
| Test ID | Attack Scenario | Backend Control Verified | Expected HTTP & Event |
| :--- | :--- | :--- | :--- |
| Test 1 | Payment Amount Manipulation (₹1,770 -> ₹1) | DB-authoritative `BigDecimal` pricing | 201 (enforces ₹1,770) + `PAYMENT_TAMPERING` |
| Test 2 | Customer Identity Manipulation (`CUST-1001` -> `CUST-1002`) | JWT principal binding | 403 + `IDENTITY_MANIPULATION` |
| Test 3 | JWT Payload Manipulation (`roles: ["ADMIN"]`) | RS256 public-key signature check | 401 + `JWT_INVALID` |
| Test 4 | Privilege Escalation (`CUSTOMER` -> `ADMIN`) | DTO mass-assignment rejection & RBAC | 403 + `PRIVILEGE_ESCALATION` |
| Test 5 | Payment Status Manipulation (`status: "SUCCESS"`) | Provider HMAC-SHA256 signature verification | 422 + `STATUS_MANIPULATION` |
| Test 6 | API Parameter Manipulation (IDOR Order Ref) | BOLA ownership enforcement | 403 + `IDOR_ATTEMPT` |
| Test 7 | Replay Attack (Duplicate Payment Submission) | `Idempotency-Key` ledger & DB unique constraint | 200 (`idempotentReplay: true`) + `REPLAY_DETECTED` |
| Test 8 | Browser Local Storage Manipulation | Zero trust in browser storage | 403 + `LOCAL_STORAGE_TAMPER_SIMULATION` |

### 3. Using the Lab Controls
- **Run Attack Simulation**: Submits the tampered payload to the secure backend and displays Original Request, Modified Request, Actual HTTP Status, Response JSON, Security Event ID, and PASS/FAIL badge.
- **Run Secure Validation**: Executes the legitimate baseline request for contrast.
- **Compare Results**: Compares Environment A (Secure Application) side-by-side with Environment B (`/api/lab-vulnerable/**`, only active when explicitly started with `LAB_VULNERABLE_MODE=true` in local dev).
- **View Audit Log**: Opens `/audit` to inspect persisted security telemetry.
- **Export Test Report**: Downloads machine-readable JSON evidence of recent executions.

### 4. Burp Suite Proxy Interception Instructions
1. Launch Burp Suite Community/Pro and ensure proxy listener is active on `127.0.0.1:8080`.
2. Configure Firefox/Chrome (or Postman Proxy Settings) to route HTTPS traffic through `127.0.0.1:8080` and import Burp's CA certificate into the browser trust store.
3. Enable **Intercept is on** in Burp Proxy.
4. Perform these live demonstrations:
   - **Amount Manipulation**: Intercept `POST /api/v1/payments/initiate`, add `"amount": 1`, forward -> observe server enforces ₹1,770.
   - **Customer ID Manipulation**: Intercept `POST /api/v1/orders`, inject `"customerId": "CUST-1002"`, forward -> observe HTTP `403`.
   - **Role Manipulation**: Intercept `PUT /api/v1/customers/me`, inject `"role": "ADMIN"`, forward -> observe HTTP `403`.
   - **JWT Tampering**: Send any authenticated request to Burp Repeater, decode the JWT middle segment in Inspector, change `CUSTOMER` to `ADMIN`, forward -> observe HTTP `401`.
