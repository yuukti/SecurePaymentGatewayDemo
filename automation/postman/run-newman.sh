#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/../.." && pwd)"
REPORT_DIR="$(cd "$(dirname "$0")" && pwd)/reports"
mkdir -p "$REPORT_DIR"

BASE_URL="${1:-https://localhost}"

echo "[NEWMAN] Executing SecurePay Integrity Lab 14-folder Postman Suite against ${BASE_URL}..."
npx -y newman run "${ROOT_DIR}/documentation/postman/SecurePay-Integrity-Lab.postman_collection.json" \
  -e "${ROOT_DIR}/documentation/postman/SecurePay-Local.postman_environment.json" \
  --env-var "baseUrl=${BASE_URL}" \
  --insecure \
  --reporters cli,json \
  --reporter-json-export "${REPORT_DIR}/newman-results.json"

echo "[NEWMAN] JSON report written to ${REPORT_DIR}/newman-results.json"
