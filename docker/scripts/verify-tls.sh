#!/usr/bin/env bash
set -euo pipefail

HOST="${1:-localhost}"
HTTPS_PORT="${2:-443}"
HTTP_PORT="${3:-80}"

echo "================================================================"
echo " SecurePay Integrity Lab - TLS 1.3 & HTTPS Verification Script"
echo " Target: https://${HOST}:${HTTPS_PORT}"
echo "================================================================"

echo "[1/5] Testing HTTP -> HTTPS 301 Redirect..."
HTTP_STATUS=$(curl -s -o /dev/null -w "%{http_code}" "http://${HOST}:${HTTP_PORT}/")
LOCATION=$(curl -sI "http://${HOST}:${HTTP_PORT}/" | grep -i "^location:" | tr -d '\r')
echo "  HTTP Status: ${HTTP_STATUS} | ${LOCATION}"
if [[ "$HTTP_STATUS" != "301" ]]; then
  echo "  FAIL: Expected 301 redirect from HTTP to HTTPS" >&2
  exit 1
fi

echo "[2/5] Testing TLS 1.3 Handshake (MUST SUCCEED)..."
TLS13_OUT=$(echo | openssl s_client -connect "${HOST}:${HTTPS_PORT}" -tls1_3 -servername "${HOST}" 2>&1 || true)
if echo "$TLS13_OUT" | grep -q "TLSv1.3"; then
  echo "  PASS: TLS 1.3 handshake succeeded"
else
  echo "  FAIL: TLS 1.3 handshake failed" >&2
  exit 1
fi

echo "[3/5] Testing TLS 1.2 Rejection in Strict Mode (MUST FAIL)..."
TLS12_OUT=$(echo | openssl s_client -connect "${HOST}:${HTTPS_PORT}" -tls1_2 -servername "${HOST}" 2>&1 || true)
if echo "$TLS12_OUT" | grep -Eq "alert protocol version|no protocols available|handshake failure|Cipher is \(NONE\)|wrong version number"; then
  echo "  PASS: TLS 1.2 was rejected as expected in strict mode (SSL alert protocol version)"
else
  echo "  FAIL: TLS 1.2 unexpectedly succeeded in strict mode" >&2
  exit 1
fi

echo "[4/5] Verifying Security Headers (HSTS, CSP, X-Frame-Options)..."
HEADERS=$(curl -skI "https://${HOST}:${HTTPS_PORT}/")
for HDR in "strict-transport-security" "x-frame-options" "x-content-type-options" "content-security-policy"; do
  if echo "$HEADERS" | grep -iq "^${HDR}:"; then
    echo "  PASS: Found header ${HDR}"
  else
    echo "  FAIL: Missing header ${HDR}" >&2
    exit 1
  fi
done

echo "[5/5] Checking Certificate Validity & Expiry..."
echo | openssl s_client -connect "${HOST}:${HTTPS_PORT}" -tls1_3 -servername "${HOST}" 2>/dev/null \
  | openssl x509 -noout -subject -issuer -dates -checkend 86400
echo "  PASS: Certificate is valid for at least 24 hours."
echo "================================================================"
echo " ALL TLS 1.3 CHECKS PASSED"
echo "================================================================"
