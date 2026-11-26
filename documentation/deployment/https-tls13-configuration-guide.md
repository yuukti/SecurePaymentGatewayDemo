# HTTPS & TLS 1.3 Configuration Guide
## SecurePay Integrity Lab

### 1. TLS Architecture (Strict TLS 1.3 Default)
SecurePay Integrity Lab terminates **HTTPS using TLS 1.3** at the Nginx reverse proxy (`docker/nginx/default.conf`, `docker/nginx/ssl-params.conf`). Note: SSL (SSLv2/SSLv3) is obsolete and completely disabled; all encrypted transport uses **TLS**.

- **Port 80**: Immediately returns `HTTP 301 Moved Permanently` to `https://$host$request_uri`.
- **Port 443**: Enforces `ssl_protocols TLSv1.3;` only — SSLv2, SSLv3, TLS 1.0, TLS 1.1, and TLS 1.2 are all disabled in strict mode.
- **0-RTT Early Data**: Explicitly disabled (`ssl_early_data off;`) to eliminate TLS 1.3 early-data replay risk on payment APIs.
- **Security Headers**: HSTS (`max-age=63072000; includeSubDomains`), `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Permissions-Policy`, and strict CSP.

### 2. Local Certificate Generation (`mkcert` / OpenSSL 3)
```bash
# Install mkcert (macOS example)
brew install mkcert && mkcert -install

# Generate local development certificates into docker/nginx/certs/ (git-ignored)
./docker/scripts/generate-certs.sh
```
> **Security Rule**: Private keys (`docker/nginx/certs/*.pem`, `*.key`) are git-ignored and must NEVER be committed to Git.

### 3. Independent TLS Verification
```bash
./docker/scripts/verify-tls.sh localhost 443 80
```
This script verifies:
1. HTTP port 80 returns `301` redirecting to HTTPS.
2. `openssl s_client -tls1_3` succeeds and negotiates a TLS 1.3 cipher suite.
3. `openssl s_client -tls1_2` is rejected with a TLS protocol alert.
4. Security headers (HSTS, CSP, X-Frame-Options, X-Content-Type-Options) are present.
5. Certificate validity and expiry (`-checkend 86400`).

### 4. Optional TLS 1.2 + TLS 1.3 Compatibility Profile
If a legacy enterprise client strictly requires TLS 1.2, mount `docker/nginx/ssl-params-compat.conf` in place of `docker/nginx/ssl-params.conf` in `docker-compose.yml`. Even in compatibility mode, SSLv2, SSLv3, TLS 1.0, and TLS 1.1 remain disabled and AEAD-only ECDHE ciphers are enforced.

### 5. Production Certificate Replacement
1. Obtain a certificate chain and private key from a trusted Certificate Authority (e.g., Let's Encrypt ACME / enterprise PKI).
2. Mount the fullchain PEM as `/etc/nginx/certs/localhost.pem` (or update `ssl_certificate` / `ssl_certificate_key` paths in `default.conf`) with `0600` permissions on the private key.
3. Reload Nginx without downtime: `docker compose exec nginx nginx -s reload`.
