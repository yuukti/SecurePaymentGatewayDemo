# Postman & Newman API Security Testing Guide
## SecurePay Integrity Lab

### 1. Import Artifacts
- **Collection (14 Folders)**: `documentation/postman/SecurePay-Integrity-Lab.postman_collection.json`
- **Local Environment**: `documentation/postman/SecurePay-Local.postman_environment.json`

### 2. Automated Environment Variables
| Variable | Purpose |
| :--- | :--- |
| `baseUrl` | Target HTTPS base URL (`https://localhost`) |
| `accessToken` | Auto-extracted RS256 access JWT for `CUST-1001` |
| `adminToken` | Auto-extracted RS256 access JWT for `ADMIN-1001` |
| `customer2Token` | Auto-extracted RS256 access JWT for `CUST-1002` (IDOR testing) |
| `refreshToken` | Refresh token for rotation tests |
| `customerId`, `productId`, `orderId`, `paymentId`, `gatewayOrderId`, `gatewayPaymentId`, `gatewaySignature`, `idempotencyKey` | Chained dynamically across test folders |

### 3. Executing All 14 Folders with Newman CLI
```bash
./automation/postman/run-newman.sh https://localhost
```
Reports are exported to `automation/postman/reports/newman-results.json`.

### 4. Negative Test Assertion Strategy
Folders `07` through `11` validate **expected rejections** (HTTP 401 on JWT tampering, HTTP 403 on RBAC/IDOR/role escalation, HTTP 422 on unsigned `status=SUCCESS`, HTTP 200 idempotent replay without duplicate charge) so a blocked attack counts as a **PASS**.

### 5. Security Hygiene
- Never add production credentials, live Razorpay keys, or customer PII to Postman collections or exported environments.
