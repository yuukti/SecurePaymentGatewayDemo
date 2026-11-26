# Swagger & OpenAPI 3 Usage Guide
## SecurePay Integrity Lab

### 1. Access Endpoints (Over HTTPS / TLS 1.3)
- **Swagger UI**: `https://localhost/swagger-ui/index.html`
- **OpenAPI 3 JSON**: `https://localhost/v3/api-docs`
- **Production Guard**: Disabled automatically when `SPRING_PROFILES_ACTIVE=prod` (`SWAGGER_ENABLED=false`).

### 2. Step-by-Step Interactive Security Testing in Swagger
1. **Login**: Expand `Authentication` -> `POST /api/v1/auth/login`. Execute with:
   ```json
   { "email": "customer@securepay.demo", "password": "Customer@12345" }
   ```
2. **Copy JWT**: Copy the `accessToken` string from the HTTP 200 response.
3. **Authorize Swagger**: Click the green **Authorize** button at the top right, paste the token into `BearerAuth`, and click **Authorize**.
4. **Execute Customer APIs**:
   - `GET /api/v1/auth/me` -> returns `CUST-1001`, role `CUSTOMER`.
   - `GET /api/v1/products` -> returns 4 seeded services.
   - `POST /api/v1/orders` with Premium Service UUID (`22222222-2222-2222-2222-222222222203`) -> returns ₹1,770.00 (₹1,500 + 18% GST ₹270).
5. **Test Role-Based Access Control (BFLA)**:
   - Execute `GET /api/v1/admin/dashboard` with the Customer token.
   - Observe **HTTP 403 Forbidden** with `securityEventId: "SEC-..."`.
6. **Test Payment Amount Manipulation**:
   - Execute `POST /api/v1/payments/initiate` with header `Idempotency-Key: swag-001` and body `{"orderReference":"ORD-...","amount":1.00}`.
   - Observe `payment.authoritativeAmount: 1770.00`, `tamperingDetected: true`, and `securityEventId`.
7. **Test Invalid / Tampered JWT**:
   - Click **Authorize** -> **Logout**, paste a modified JWT (alter any character in the middle payload segment), and call `GET /api/v1/auth/me`.
   - Observe **HTTP 401 Unauthorized** (`code: "JWT_INVALID"`).
8. **Execute Admin APIs**:
   - Login as `admin@securepay.demo` / `Admin@12345`, re-authorize, and inspect `GET /api/v1/audit/security-events` to see all captured attack events.
