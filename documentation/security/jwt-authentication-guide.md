# RS256 JWT Authentication & Session Security Guide
## SecurePay Integrity Lab

### 1. Cryptographic Design
- **Algorithm**: Asymmetric **RS256** (RSA 2048-bit + SHA-256) using JJWT `0.12.6`.
- **Key Management**: Production loads RSA PEM private/public keys via `JWT_PRIVATE_KEY_PATH` / `JWT_PUBLIC_KEY_PATH` (mounted secrets). Local development generates an ephemeral 2048-bit RSA keypair at boot — zero hardcoded signing secrets exist in source code.
- **Claims Verified on Every Request**:
  - Cryptographic RSA signature verified strictly against the server's RSA public key
  - Header algorithm pinned exclusively to `RS256` (rejects `alg: none` and HS256 key-confusion attacks)
  - `iss` == `securepay-integrity-lab`
  - `aud` == `securepay-api`
  - `exp` (15-minute short-lived access token)
  - `jti` checked against `TokenBlacklistService` (immediate logout revocation)
  - `sub`, `userCode`, `email`, `roles`

### 2. Refresh Token Rotation & Reuse Detection
- Raw refresh tokens are 256-bit cryptographically random URL-safe strings.
- PostgreSQL stores ONLY `SHA-256(refreshToken)` in `refresh_tokens` along with `token_family_id`.
- Every `/api/v1/auth/refresh` call marks the consumed token `revoked=true` and issues a fresh access + refresh token pair in the same family.
- **Theft / Reuse Detection**: If an already-rotated/revoked refresh token is replayed, `AuthService` immediately revokes the **entire token family**, records a `CRITICAL` `REFRESH_TOKEN_REUSE` security event, and returns HTTP `401`.

### 3. Cookie & CSRF Hardening
- Login sets `sp_access` and `sp_refresh` cookies with `HttpOnly; Secure; SameSite=Strict` plus a readable `XSRF-TOKEN` cookie.
- State-changing requests authenticated via cookie MUST supply a matching `X-XSRF-TOKEN` header; otherwise `JwtAuthenticationFilter` blocks with `403` and records `CSRF_VIOLATION`.
- API clients (Swagger, Postman, REST Assured) using `Authorization: Bearer <token>` operate statelessly without CSRF exposure.

### 4. Brute-Force Protection
- Per-IP login rate limiting (`RateLimitingFilter`, HTTP 429).
- Account lockout after 5 consecutive failed logins for 15 minutes (`HTTP 423 Locked`, `ACCOUNT_LOCKED` security event); admins can unlock via `/api/v1/admin/users/{id}/unlock`.
