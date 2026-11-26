# Application Security Architecture & Threat Model
## SecurePay Integrity Lab

### 1. Security Design Philosophy
SecurePay Integrity Lab implements **Defense-in-Depth** aligned with **OWASP Top 10 (2021)**, **OWASP API Security Top 10 (2023)**, **NIST SP 800-52 Rev. 2 (TLS 1.3)**, and **India DPDP Act 2023** technical safeguards.

### 2. STRIDE Threat Model

| Threat Category | Concrete Attack Scenario | Affected Assets | Implemented Countermeasure | Detection & Evidence |
| :--- | :--- | :--- | :--- | :--- |
| **Spoofing** | Attacker forges JWT payload (`sub`, `roles`, `exp`) or uses `alg: none` / HS256 confusion | Auth Service, APIs | Asymmetric **RS256** verification pinned strictly to RSA public key; explicit algorithm allowlist; issuer (`securepay-integrity-lab`), audience (`securepay-api`), `exp`, and JTI revocation check | HTTP `401`, `JWT_INVALID` security event + Prometheus counter `securepay_auth_failures_total` |
| **Spoofing** | Attacker changes `localStorage` user/role or injects `customerId=CUST-1002` in request body | Identity, Orders, Payments | Backend ignores client identity fields and derives `AuthenticatedUser` exclusively from verified `SecurityContext` | HTTP `403`, `IDOR_ATTEMPT` / `IDENTITY_MANIPULATION` security event |
| **Tampering** | Attacker intercepts `POST /payments/initiate` in DevTools/Burp and changes `₹1,770` to `₹1` | Payments, Revenue | Backend computes price & GST from PostgreSQL `products` into immutable `orders`; payment creation reads exclusively from `order.totalAmount`; rejects/flags mismatched `clientAmount` | `PAYMENT_TAMPERING` security event; gateway order always created for `₹1,770` |
| **Tampering** | Attacker submits `status: "SUCCESS"` to verify endpoint or crafts fake webhook | Payment Finality | `verify` validates gateway order ID, payment ID, amount, currency, and constant-time HMAC-SHA256 signature against provider secret; client-supplied status ignored and logged | HTTP `422`/`400`, `STATUS_MANIPULATION` security event |
| **Repudiation** | Attacker denies tampering, price edits, or unauthorized access | Audit Trail | Immutable `audit_events`, `security_events`, `payment_events`, `pricing_history`, `login_attempts` with UTC timestamps and `X-Correlation-ID`; zero secrets/tokens persisted | Admin Audit Log UI & Prometheus metrics |
| **Information Disclosure** | IDOR on `/api/v1/orders/{ref}`, `/api/v1/payments/{ref}`, `/api/v1/customers/{code}` | Customer PII, Financial Records | Resource ownership checks (`entity.customerId == principal.id` or `ADMIN`); DTO projection prevents entity leakage; sanitized error handler suppresses stack traces | HTTP `403`, `IDOR_ATTEMPT` security event |
| **Information Disclosure** | TLS downgrade (TLS 1.0/1.1/1.2) or plaintext HTTP sniffing | Credentials, Session Cookies, PII | Nginx enforces HTTP->HTTPS 301 redirect, **TLS 1.3 only**, `ssl_early_data off`, HSTS, `HttpOnly; Secure; SameSite=Strict` cookies | `docker/scripts/verify-tls.sh` |
| **Denial of Service** | Brute-force login or payment replay spam | Auth, Payments | Bucket4j / sliding-window rate limiter on login & sensitive endpoints; progressive account lockout (5 failures -> 15 min lock); unique `Idempotency-Key` enforcement on payments | HTTP `429`/`423`, `ACCOUNT_LOCKED` & `REPLAY_DETECTED` events |
| **Elevation of Privilege** | Customer calls `/api/v1/admin/**` or sends `{"role":"ADMIN"}` in profile update | Admin Functions, User Roles | Method security `@PreAuthorize("hasRole('ADMIN')")`, deny-by-default `SecurityFilterChain`, strict DTO allowlisting with `FAIL_ON_UNKNOWN_PROPERTIES` / explicit forbidden-field detector | HTTP `403`, `PRIVILEGE_ESCALATION` security event |

### 3. OWASP API Security Top 10 (2023) Mapping
- **API1:2023 Broken Object Level Authorization (BOLA)**: Every order, payment, consent, privacy request, and customer lookup verifies `ownerId.equals(authenticatedUser.getId()) || isAdmin`.
- **API2:2023 Broken Authentication**: BCrypt (strength 12), RS256 asymmetric JWT (15-min access token), SHA-256 hashed rotating refresh tokens with reuse-detection family revocation, JTI revocation on logout, lockout & rate limiting.
- **API3:2023 Broken Object Property Level Authorization (BOPLA / Mass Assignment)**: Separate Request/Response Java records (DTOs); JPA entities are never deserialized from HTTP bodies; sensitive fields (`role`, `roles`, `userCode`, `status`, `amount`) rejected and logged if tampered.
- **API4:2023 Unrestricted Resource Consumption**: Request size limit (`2MB`), pagination caps (`maxSize = 100`), HikariCP pooling, per-IP/per-user rate limiting.
- **API5:2023 Broken Function Level Authorization (BFLA)**: URL-level + `@PreAuthorize` role enforcement; default-deny catch-all `.anyRequest().authenticated()`.
- **API6:2023 Unrestricted Access to Sensitive Business Flows**: Mandatory `Idempotency-Key` on payment initiation; database unique constraint prevents double-charge races.
- **API7:2023 SSRF**: Outbound gateway calls use configured allowlisted base URLs only (never user-supplied URLs).
- **API8:2023 Security Misconfiguration**: Security headers (CSP, X-Frame-Options: DENY, X-Content-Type-Options: nosniff, Referrer-Policy, Permissions-Policy, HSTS), strict CORS allowlist, Actuator restricted, vulnerable lab disabled by default and blocked in `prod`.
- **API9:2023 Improper Inventory Management**: Versioned `/api/v1/**` paths documented via OpenAPI 3; `/api/lab-vulnerable/**` isolated behind explicit opt-in guard.
- **API10:2023 Unsafe Consumption of APIs**: Webhook HMAC-SHA256 verification using `MessageDigest.isEqual` (constant-time) + strict JSON schema validation.

### 4. Vulnerable Lab Containment Guardrails
The `/api/lab-vulnerable/**` module is strictly guarded by:
1. `@ConditionalOnProperty(name = "securepay.lab.vulnerable-mode", havingValue = "true", matchIfMissing = false)`
2. Startup `ApplicationRunner` check (`VulnerableLabSafetyGuard`) that **aborts application startup with `IllegalStateException`** if `securepay.lab.vulnerable-mode=true` while active Spring profiles include `prod` or `production`.
3. Dedicated in-memory synthetic store (`LabVulnerableStore`) completely decoupled from PostgreSQL customer/payment tables and real gateway credentials.
4. Automated JUnit/SpringBootTest assertion verifying `/api/lab-vulnerable/**` returns 404/403 when disabled or under `prod` profile.
