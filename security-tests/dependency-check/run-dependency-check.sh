#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/../.." && pwd)"
REPORT_DIR="$(cd "$(dirname "$0")" && pwd)/reports"
mkdir -p "$REPORT_DIR"

echo "[DEPENDENCY-CHECK] Running OWASP Dependency-Check on Maven backend..."
(cd "${ROOT_DIR}/backend" && mvn -B org.owasp:dependency-check-maven:check)

echo "[NPM AUDIT] Running npm audit on React frontend..."
(cd "${ROOT_DIR}/frontend" && npm audit --json > "${REPORT_DIR}/frontend-npm-audit.json" || true)

echo "[DEPENDENCY-CHECK] Reports written to ${REPORT_DIR}"
