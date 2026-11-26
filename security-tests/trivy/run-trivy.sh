#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/../.." && pwd)"
REPORT_DIR="$(cd "$(dirname "$0")" && pwd)/reports"
mkdir -p "$REPORT_DIR"

run_trivy() {
  if command -v trivy >/dev/null 2>&1; then
    trivy "$@"
  else
    docker run --rm -v /var/run/docker.sock:/var/run/docker.sock -v "${ROOT_DIR}:/workspace" aquasec/trivy:0.60.0 "$@"
  fi
}

echo "[TRIVY] Scanning filesystem dependencies..."
run_trivy fs --severity HIGH,CRITICAL --format json --output "${REPORT_DIR}/trivy-fs.json" "${ROOT_DIR}" || true

for IMG in "securepay-integrity-lab-backend:latest" "securepay-integrity-lab-frontend:latest" "nginx:1.27.4-alpine" "postgres:17.4-alpine"; do
  SAFE_NAME=$(echo "$IMG" | tr ':/' '__')
  echo "[TRIVY] Scanning image ${IMG}..."
  run_trivy image --severity HIGH,CRITICAL --format json --output "${REPORT_DIR}/trivy-${SAFE_NAME}.json" "$IMG" || true
done

echo "[TRIVY] Reports saved in ${REPORT_DIR}"
