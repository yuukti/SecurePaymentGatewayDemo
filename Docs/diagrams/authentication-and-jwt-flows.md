# Authentication, RS256 JWT & Session Security Diagrams
## SecurePay Integrity Lab

### 1. Login, Lockout & RS256 Token Issuance Sequence

![Login, Lockout & RS256 Token Issuance Sequence](svg/auth-jwt-1.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
sequenceDiagram
    autonumber
    actor User as Browser / API Client
    participant Rate as RateLimitingFilter
    participant Auth as AuthController / AuthService
    participant DB as PostgreSQL 17
    participant JWT as JwtService (RS256)
    participant Audit as AuditService

    User->>Rate: POST /api/v1/auth/login (email, password)
    Rate->>Auth: Pass (within 20 req/min/IP)
    Auth->>DB: Load user by email & check locked_until
    alt Account Locked
        Auth->>Audit: Record ACCOUNT_LOCKED (HIGH)
        Auth-->>User: 423 Locked
    else Password Mismatch (BCrypt strength 12)
        Auth->>DB: Increment failed_login_attempts (lock 15m on 5th)
        Auth->>DB: Insert login_attempts (success=false)
        Auth->>Audit: Record LOGIN_FAILURE / ACCOUNT_LOCKED
        Auth-->>User: 401 Unauthorized
    else Credentials Valid
        Auth->>DB: Reset failed_login_attempts & log login_attempts (success=true)
        Auth->>JWT: Sign RS256 Access Token (15m, iss, aud, jti, roles)
        Auth->>DB: Store SHA-256(refreshToken) + token_family_id
        Auth->>Audit: Record USER_LOGIN audit event
        Auth-->>User: 200 OK + Set-Cookie (HttpOnly sp_access, sp_refresh, XSRF-TOKEN) + JSON tokens
    end
```

</details>

### 2. Refresh Token Rotation & Theft Reuse-Detection Sequence

![Refresh Token Rotation & Theft Reuse-Detection Sequence](svg/auth-jwt-2.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
sequenceDiagram
    autonumber
    actor Client as Client / Attacker
    participant Auth as AuthService
    participant DB as refresh_tokens (PostgreSQL)
    participant Audit as AuditService

    Client->>Auth: POST /api/v1/auth/refresh (rawRefreshToken)
    Auth->>DB: Find by SHA-256(rawRefreshToken)
    alt Token Already Revoked (REUSE ATTACK DETECTED)
        Auth->>DB: Revoke ENTIRE token_family_id
        Auth->>Audit: Record REFRESH_TOKEN_REUSE (CRITICAL)
        Auth-->>Client: 401 Unauthorized (Session Family Revoked)
    else Token Active & Unexpired
        Auth->>DB: Mark old token revoked=true (ROTATED)
        Auth->>DB: Insert new SHA-256(newRefreshToken) in same token_family_id
        Auth-->>Client: 200 OK (Fresh RS256 accessToken + rotated refreshToken)
    end
```

</details>

### 3. Logout & Immediate JWT Revocation Flow

![Logout & Immediate JWT Revocation Flow](svg/auth-jwt-3.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
sequenceDiagram
    autonumber
    actor User as Authenticated User
    participant Filter as JwtAuthenticationFilter
    participant Auth as AuthService
    participant Blacklist as TokenBlacklistService
    participant DB as refresh_tokens

    User->>Filter: POST /api/v1/auth/logout (Bearer JWT)
    Filter->>Auth: AuthenticatedUser (id, jti, expiresAt)
    Auth->>Blacklist: Revoke JTI until expiresAt
    Auth->>DB: Revoke all active refresh tokens for user
    Auth-->>User: 200 OK + Clear Auth Cookies
    User->>Filter: Subsequent GET /api/v1/auth/me with old JWT
    Filter->>Blacklist: isRevoked(jti) == true
    Filter-->>User: 401 Unauthorized (JWT_INVALID + SEC Event)
```

</details>
