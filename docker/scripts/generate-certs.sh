#!/usr/bin/env bash
set -euo pipefail

CERT_DIR="$(cd "$(dirname "$0")/../nginx/certs" && pwd)"
CERT_FILE="$CERT_DIR/localhost.pem"
KEY_FILE="$CERT_DIR/localhost-key.pem"

mkdir -p "$CERT_DIR"

if command -v mkcert >/dev/null 2>&1; then
  echo "[TLS] Generating locally-trusted development certificate using mkcert..."
  mkcert -install || true
  mkcert -cert-file "$CERT_FILE" -key-file "$KEY_FILE" localhost 127.0.0.1 ::1
else
  echo "[TLS] mkcert not found; generating OpenSSL 3 SAN self-signed development certificate..."
  echo "[TLS] Tip: Install mkcert (https://github.com/FiloSottile/mkcert) for browser-trusted local TLS."
  openssl req -x509 -newkey rsa:4096 -sha256 -days 365 -nodes \
    -keyout "$KEY_FILE" \
    -out "$CERT_FILE" \
    -subj "/CN=localhost/O=SecurePay Integrity Lab/C=IN" \
    -addext "subjectAltName=DNS:localhost,IP:127.0.0.1,IP:::1" \
    -addext "keyUsage=digitalSignature,keyEncipherment" \
    -addext "extendedKeyUsage=serverAuth"
fi

chmod 600 "$KEY_FILE"
chmod 644 "$CERT_FILE"

echo "[TLS] Certificate created:"
openssl x509 -in "$CERT_FILE" -noout -subject -issuer -dates
echo "[TLS] NEVER commit $KEY_FILE to version control."
