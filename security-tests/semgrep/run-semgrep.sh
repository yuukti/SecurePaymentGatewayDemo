#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/../.." && pwd)"
REPORT_DIR="$(cd "$(dirname "$0")" && pwd)/reports"
mkdir -p "$REPORT_DIR"

echo "[SEMGREP] Running SAST with OWASP Java/TypeScript + custom SecurePay rules..."
if command -v semgrep >/dev/null 2>&1; then
  semgrep scan --config p/java --config p/typescript --config p/owasp-top-ten \
    --config "${ROOT_DIR}/security-tests/semgrep/securepay-rules.yml" \
    --json --output "${REPORT_DIR}/semgrep-report.json" \
    "${ROOT_DIR}/backend/src/main" "${ROOT_DIR}/frontend/src"
else
  docker run --rm -v "${ROOT_DIR}:/src" returntocorp/semgrep \
    semgrep scan --config p/java --config p/typescript --config p/owasp-top-ten \
    --config /src/security-tests/semgrep/securepay-rules.yml \
    --json --output /src/security-tests/semgrep/reports/semgrep-report.json \
    /src/backend/src/main /src/frontend/src
fi
echo "[SEMGREP] Report saved to ${REPORT_DIR}/semgrep-report.json"
