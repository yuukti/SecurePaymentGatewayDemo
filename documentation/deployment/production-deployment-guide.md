# Production Deployment Guide
## SecurePay Integrity Lab

### 1. Mandatory Pre-Deployment Security Checklist
- [ ] Set `SPRING_PROFILES_ACTIVE=prod` (disables demo account seeding, disables Swagger UI, disables `/api/lab-vulnerable/**`).
- [ ] Confirm `LAB_VULNERABLE_MODE=false` (application hard-fails startup if `true` in `prod`).
- [ ] Replace local certificates in `docker/nginx/certs/` with CA-signed TLS certificates and `0600` private key permissions.
- [ ] Generate external 2048-bit (or 4096-bit) RSA PEM keypair and mount via Docker secrets (`JWT_PRIVATE_KEY_PATH`, `JWT_PUBLIC_KEY_PATH`):
  ```bash
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-private.pem
  openssl rsa -in jwt-private.pem -pubout -out jwt-public.pem
  ```
- [ ] Configure strong, unique secrets in `.env` / Vault for `POSTGRES_PASSWORD`, `MOCK_GATEWAY_WEBHOOK_SECRET`, and (if enabled) `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`.
- [ ] Restrict `CORS_ALLOWED_ORIGINS` strictly to production HTTPS origin(s).
- [ ] Verify PostgreSQL port `5432` is NOT published to any external interface.
- [ ] Force password change for any bootstrapped admin account immediately upon first login.

### 2. Deployment Command
```bash
./start.sh prod
./docker/scripts/verify-tls.sh <your-production-domain> 443 80
```

### 3. Monitoring & Alerting
Enable the internal monitoring stack (`--profile monitoring`) bound strictly to `127.0.0.1` or an internal VPN subnet. Configure Prometheus alert rules on `securepay_security_events_total`, `securepay_auth_failures_total`, and HTTP 5xx spikes.
