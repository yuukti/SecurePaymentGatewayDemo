# REST API Specification
## SecurePay Integrity Lab

Base URL (via Nginx TLS 1.3): `https://localhost/api/v1`
OpenAPI 3 JSON: `https://localhost/v3/api-docs`
Swagger UI: `https://localhost/swagger-ui/index.html`

All protected endpoints require a valid RS256 signed JWT Bearer token (`Authorization: Bearer <accessToken>`) or the paired `HttpOnly` secure cookie (with `X-XSRF-TOKEN` header for state-changing requests when using cookies). All responses carry `X-Correlation-ID`.

---

### 1. Authentication & Session (`/api/v1/auth`)
| Method | Endpoint | Auth / Role | Description | Success / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| POST | `/api/v1/auth/login` | Public (Rate-limited) | Authenticates user, checks lockout, issues RS256 access token + rotates refresh token (`HttpOnly` cookie + optional body for API clients) | 200, 400, 401, 423, 429 |
| POST | `/api/v1/auth/refresh` | Public (Refresh Token) | Rotates refresh token; detects reuse of revoked token family and revokes family | 200, 401 |
| POST | `/api/v1/auth/logout` | Authenticated | Revokes refresh token, blacklists current JWT JTI until expiry, clears auth cookies | 200, 401 |
| GET | `/api/v1/auth/me` | Authenticated | Returns authenticated user principal, roles, `mustChangePassword`, session expiry | 200, 401 |
| POST | `/api/v1/auth/change-password` | Authenticated | Verifies current password, enforces strong password policy, hashes with BCrypt, revokes old refresh tokens | 200, 400, 401 |
| POST | `/api/v1/auth/forgot-password` | Public (Rate-limited) | Initiates safe password reset workflow (returns generic response to prevent account enumeration; logs synthetic demo reset reference in audit) | 200, 400, 429 |

### 2. Customer Profile & Self-Service (`/api/v1/customers`)
| Method | Endpoint | Auth / Role | Description | Success / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| GET | `/api/v1/customers/me` | CUSTOMER / ADMIN | Returns authenticated user's own profile | 200, 401 |
| PUT | `/api/v1/customers/me` | CUSTOMER / ADMIN | Updates allowed profile fields (`fullName`, `phone`, `address`). Rejects attempts to inject `role`, `userCode`, `id`, `active` (logs `PRIVILEGE_ESCALATION` / mass assignment) | 200, 400, 403 |
| GET | `/api/v1/customers/{userCode}` | CUSTOMER (self only) / ADMIN | Returns customer record; if CUSTOMER queries another `userCode`, denies with **403** and records `IDOR_ATTEMPT` security event | 200, 403, 404 |
| GET | `/api/v1/customers/me/dashboard` | CUSTOMER / ADMIN | Aggregates customer orders, payment summary, notifications | 200, 401 |

### 3. Administrator User Management & Dashboard (`/api/v1/admin`)
| Method | Endpoint | Auth / Role | Description | Success / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| GET | `/api/v1/admin/dashboard` | ADMIN | System metrics: customers, products, orders, payments (success/failed/pending), security events, login attempts, tampering & unauthorized counts | 200, 401, 403 |
| GET | `/api/v1/admin/users` | ADMIN | Paginated list of users with search/role filter | 200, 403 |
| POST | `/api/v1/admin/users` | ADMIN | Creates new customer or admin user with BCrypt password | 201, 400, 403, 409 |
| PATCH | `/api/v1/admin/users/{id}/status` | ADMIN | Activates or deactivates a user account | 200, 403, 404 |
| POST | `/api/v1/admin/users/{id}/unlock` | ADMIN | Unlocks a locked user account | 200, 403, 404 |

### 4. Products & Pricing (`/api/v1/products`)
| Method | Endpoint | Auth / Role | Description | Success / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| GET | `/api/v1/products` | Authenticated | Lists active products (admins can pass `includeInactive=true`) | 200, 401 |
| GET | `/api/v1/products/{id}` | Authenticated | Retrieves product details | 200, 404 |
| POST | `/api/v1/products` | ADMIN | Creates product with `BigDecimal` basePrice and gstPercentage | 201, 400, 403, 409 |
| PUT | `/api/v1/products/{id}` | ADMIN | Updates product details/pricing; writes immutable `pricing_history` record and audit event | 200, 400, 403, 404 |
| PATCH | `/api/v1/products/{id}/status` | ADMIN | Enables or disables product | 200, 403, 404 |
| GET | `/api/v1/products/{id}/pricing-history` | ADMIN | Returns audited price/GST change history | 200, 403, 404 |

### 5. Order Management (`/api/v1/orders`)
| Method | Endpoint | Auth / Role | Description | Success / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| POST | `/api/v1/orders` | CUSTOMER / ADMIN | Creates order from `productId` + `quantity`. Backend fetches DB price & GST, computes immutable snapshot. Rejects/flags tampered `clientAmount` or spoofed `customerId` | 201, 400, 403, 404 |
| GET | `/api/v1/orders` | CUSTOMER (own) / ADMIN (all) | Paginated orders; customer always scoped to authenticated principal | 200, 401 |
| GET | `/api/v1/orders/{orderReference}` | Owner / ADMIN | Retrieves order; cross-customer lookup returns **403** + logs `IDOR_ATTEMPT` | 200, 403, 404 |

### 6. Payment Processing, Webhooks & Refunds (`/api/v1/payments`)
| Method | Endpoint | Auth / Role | Description | Success / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| POST | `/api/v1/payments/initiate` | CUSTOMER (owner) / ADMIN | Requires `Idempotency-Key` header. Ignores/flags any client-supplied amount/status/customerId; creates payment order using DB `order.totalAmount`. Replay with same key returns original payment idempotently and logs replay event | 200/201, 400, 403, 409 |
| POST | `/api/v1/payments/verify` | CUSTOMER (owner) / ADMIN | Verifies gateway order ID, payment ID, HMAC-SHA256 signature, and exact amount against backend order. Rejects client-supplied `status=SUCCESS` without valid provider signature | 200, 400, 403, 422 |
| POST | `/api/v1/payments/webhook/{provider}` | Public (HMAC Signed) | Authenticated webhook verification (`X-Webhook-Signature` HMAC-SHA256) for `mock` or `razorpay`; idempotently updates payment state | 200, 401 |
| GET | `/api/v1/payments` | CUSTOMER (own) / ADMIN (all) | Paginated payment history | 200, 401 |
| GET | `/api/v1/payments/{paymentReference}` | Owner / ADMIN | Payment detail & events; enforces ownership | 200, 403, 404 |
| GET | `/api/v1/payments/{paymentReference}/receipt` | Owner / ADMIN | Downloadable JSON/HTML receipt for `SUCCESS` payments | 200, 403, 404 |
| POST | `/api/v1/payments/{paymentReference}/reconcile` | ADMIN | Reconciles payment against gateway provider | 200, 403, 404 |
| POST | `/api/v1/payments/{paymentReference}/refund` | ADMIN | Initiates refund workflow (`REQUESTED -> PROCESSED`) on `SUCCESS` payment | 201, 400, 403, 404 |

### 7. Security Attack & Defense Lab (`/api/v1/lab`)
| Method | Endpoint | Auth / Role | Description | Success / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| GET | `/api/v1/lab/scenarios` | Authenticated | Lists all 8 interactive attack/defense scenarios & whether vulnerable lab mode is active | 200, 401 |
| POST | `/api/v1/lab/execute` | Authenticated | Executes a structured simulation (`TEST_1`..`TEST_8`) in `ATTACK_SIMULATION` or `SECURE_VALIDATION` mode, persists `lab_test_executions`, links `security_events` | 200, 400, 401 |
| GET | `/api/v1/lab/executions` | Authenticated (own) / ADMIN (all) | History of lab test executions | 200, 401 |
| GET | `/api/v1/lab/report` | Authenticated | Exports JSON test report of lab executions | 200, 401 |

### 8. Isolated Vulnerable Lab (`/api/lab-vulnerable/**` — Local Demo Only)
Mounted ONLY when `LAB_VULNERABLE_MODE=true` and active profile != `prod`:
- `POST /api/lab-vulnerable/payments/pay` — Deliberately accepts client-supplied amount & `status=SUCCESS` (synthetic mock data only).
- `GET /api/lab-vulnerable/orders/{orderRef}` — Deliberately lacks ownership check (IDOR demo on synthetic lab orders).
- `PUT /api/lab-vulnerable/profile` — Deliberately allows `role` field overwrite on synthetic lab user.

### 9. DPDP Data Privacy & Consent Management (`/api/v1/dpdp`)
| Method | Endpoint | Auth / Role | Description | Success / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| GET | `/api/v1/dpdp/dashboard` | ADMIN (full) / CUSTOMER (self) | Privacy & consent metrics, pending requests, retention policies | 200, 401 |
| GET | `/api/v1/dpdp/consents` | CUSTOMER (own) / ADMIN (all) | Consent history & active status | 200, 401 |
| POST | `/api/v1/dpdp/consents` | Authenticated | Registers new consent with version, purpose, channel, UTC timestamp | 201, 400 |
| POST | `/api/v1/dpdp/consents/{id}/withdraw` | Owner / ADMIN | Withdraws active consent with timestamp & audit event | 200, 403, 404 |
| GET | `/api/v1/dpdp/personal-data` | Authenticated | Views customer's stored personal data + logs data access audit | 200, 401 |
| GET | `/api/v1/dpdp/personal-data/export` | Authenticated | Generates structured JSON personal data export | 200, 401 |
| GET | `/api/v1/dpdp/requests` | CUSTOMER (own) / ADMIN (all) | Lists correction/erasure/export/grievance requests | 200, 401 |
| POST | `/api/v1/dpdp/requests` | Authenticated | Submits `DATA_CORRECTION`, `DATA_ERASURE`, `DATA_EXPORT`, or `GRIEVANCE` | 201, 400 |
| PATCH | `/api/v1/dpdp/requests/{id}` | ADMIN | Reviews/completes/rejects request; enforces legal retention hold on financial/audit records during erasure | 200, 403, 404 |
| GET / PUT | `/api/v1/dpdp/retention-policies` | Authenticated (GET) / ADMIN (PUT) | Views/updates configurable retention policies & processing purpose register | 200, 403 |

### 10. Audit & Security Events (`/api/v1/audit`)
| Method | Endpoint | Auth / Role | Description | Success / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| GET | `/api/v1/audit/security-events` | ADMIN (all) / CUSTOMER (own notifications) | Filterable by date, user, eventType, severity, remediationStatus | 200, 401 |
| GET | `/api/v1/audit/events` | ADMIN | Paginated system audit log (sanitized — zero secrets/tokens/passwords) | 200, 403 |
| GET | `/api/v1/audit/login-attempts` | ADMIN | Recent login attempts with success/failure filter | 200, 403 |
| PATCH | `/api/v1/audit/security-events/{id}/remediation` | ADMIN | Updates remediation status (`MITIGATED`, `REVIEWED`) | 200, 403, 404 |
