# Low-Level Design (LLD)
## SecurePay Integrity Lab

### 1. Backend Package Architecture (`com.securepay.lab`)
- `config/`: `SecurityConfig`, `JwtProperties`, `CorsConfig`, `OpenApiConfig`, `RateLimitingFilter`, `CorrelationIdFilter`, `JacksonConfig`, `MetricsConfig`.
- `security/`: `RsaKeyProvider` (loads PEM keys from env/files or generates ephemeral 2048-bit RSA keypair in dev/test — never hardcoded), `JwtService` (RS256 sign/verify checking `iss`, `aud`, `exp`, `alg`, `jti`), `TokenBlacklistService`, `JwtAuthenticationFilter`, `CustomUserDetails`, `SecurityAuditHelper`.
- `auth/`: `AuthController`, `AuthService`, `RefreshToken`, `RefreshTokenRepository`, `LoginAttempt`, `LoginAttemptRepository`, auth DTOs.
- `user/`: `User`, `Role`, `UserRepository`, `RoleRepository`, `UserController`, `AdminUserController`, `UserService`.
- `product/`: `Product`, `PricingHistory`, `ProductRepository`, `PricingHistoryRepository`, `ProductController`, `ProductService`.
- `order/`: `Order`, `OrderItem`, `OrderRepository`, `OrderController`, `OrderService`.
- `payment/`: `Payment`, `PaymentEvent`, `Refund`, `IdempotencyRecord`, repositories, `PaymentGatewayProvider` interface, `MockPaymentGatewayProvider`, `RazorpayPaymentGatewayProvider`, `PaymentService`, `PaymentController`.
- `lab/`: `LabTestExecution`, `LabTestExecutionRepository`, `SecurityLabService`, `SecurityLabController`.
- `vulnerable/`: `VulnerableLabSafetyGuard`, `LabVulnerableStore`, `VulnerableLabController` (strictly conditional on `securepay.lab.vulnerable-mode=true` and `!prod`).
- `dpdp/`: `ConsentRecord`, `PrivacyRequest`, `RetentionPolicy`, repositories, `DpdpService`, `DpdpController`.
- `audit/`: `AuditEvent`, `SecurityEvent`, repositories, `AuditService`, `AuditController`.
- `common/`: `ApiErrorResponse`, `GlobalExceptionHandler`, `PageResponse`, `MoneyUtils` (`BigDecimal` scale 2, `HALF_UP`).

### 2. RS256 JWT & Refresh Token Rotation Flow
1. On `/api/v1/auth/login`:
   - Check rate limit & account `lockedUntil`.
   - Authenticate via `PasswordEncoder.matches(raw, bcryptHash)`.
   - Failure: increment `failedLoginAttempts`, record `login_attempts(success=false)`, emit `LOGIN_FAILURE` security event; lock account for 15 minutes on 5th consecutive failure (`ACCOUNT_LOCKED`).
   - Success: reset `failedLoginAttempts`, generate RS256 access JWT (`sub=userId`, `userCode`, `email`, `roles`, `iss`, `aud`, `iat`, `exp=+15m`, `jti`), generate cryptographically random 32-byte refresh token, store `SHA-256(refreshToken)` in `refresh_tokens` with a new `token_family_id`, set `HttpOnly; Secure; SameSite=Strict` cookies (`sp_access`, `sp_refresh`) plus return token response for API/Swagger/Postman testing.
2. On `/api/v1/auth/refresh`:
   - Hash incoming token and look up in `refresh_tokens`.
   - If `revoked == true`, **token reuse attack detected**: immediately revoke ALL tokens sharing `token_family_id`, emit `REFRESH_TOKEN_REUSE` HIGH security event, return `401`.
   - Otherwise mark current token `revoked=true` (`replaced_by_at=now`), issue new access JWT + new refresh token in the same family.

### 3. Payment Integrity & Idempotency Flow
1. **Order Creation (`POST /api/v1/orders`)**:
   - Reads `productId` and `quantity`.
   - If request contains unexpected tampering fields (e.g., `clientAmount`, `overridePrice`, `customerId` != authenticated principal), detects and logs `PAYMENT_TAMPERING` / `IDENTITY_MANIPULATION` and rejects or ignores per security rule (for order creation: rejects spoofed `customerId` with `403` and ignores/flags tampered amount while computing strictly from DB).
   - Calculates: `lineSubtotal = basePrice * qty`, `lineGst = (lineSubtotal * gstPercentage) / 100` (`HALF_UP`), `lineTotal = lineSubtotal + lineGst`.
   - Persists immutable `Order` and `OrderItem` snapshots.
2. **Payment Initiation (`POST /api/v1/payments/initiate`)**:
   - Validates mandatory `Idempotency-Key` header.
   - Checks `idempotency_records` for `(idempotencyKey, userId)`: if present, logs `REPLAY_DETECTED` security event and returns original `PaymentResponse` with `idempotentReplay=true` without creating a duplicate financial record.
   - Loads `Order` and verifies `order.customerId.equals(authenticatedUser.id)` (else `403` + `IDOR_ATTEMPT`).
   - Checks if request attempted to supply `tamperedAmount` (`!= order.totalAmount`) or `tamperedStatus` or `tamperedCustomerId`: records `PAYMENT_TAMPERING` / `STATUS_MANIPULATION` / `IDENTITY_MANIPULATION` security event.
   - Calls `PaymentGatewayProvider.createGatewayOrder(order.orderReference, order.totalAmount, "INR")` — **authoritative DB amount ONLY**.
   - Persists `Payment` in `PENDING` state with gateway order ID and mock signature challenge metadata (for demo verification).
3. **Payment Verification (`POST /api/v1/payments/verify`)**:
   - Verifies ownership of `Payment`.
   - Never accepts `clientStatus = "SUCCESS"` as proof; if supplied without valid signature, rejects with `422` and logs `STATUS_MANIPULATION`.
   - Recomputes `HMAC-SHA256(gatewayOrderId + "|" + gatewayPaymentId + "|" + authoritativeAmount, providerSecret)` and validates via constant-time `MessageDigest.isEqual`.
   - Transitions `Payment.status = SUCCESS` and `Order.status = PAID` inside a single `@Transactional` boundary.

### 4. Frontend Architecture (`frontend/src`)
- **Theme**: Enterprise MUI light/dark-ready palette with WCAG 2.2 AA contrast ratios (`>= 4.5:1`), clear status chips, keyboard focus rings, skip-to-content link.
- **State**: TanStack Query (`@tanstack/react-query`) for server cache + React Context (`AuthContext`) for in-memory session state; Axios instance with request/response interceptors for `Authorization` header, `X-Correlation-ID`, automatic token refresh on 401, and structured error handling.
- **Forms**: React Hook Form + Zod schema validation on every form (Login, Change Password, Product CRUD, Order creation, DPDP requests).
- **Navigation**: Role-aware responsive sidebar drawer with distinct Admin and Customer views.
