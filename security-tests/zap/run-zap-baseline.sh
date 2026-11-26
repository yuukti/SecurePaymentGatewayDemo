#!/usr/bin/env bash
set -euo pipefail

TARGET_URL="${1:-https://host.docker.internal}"
REPORT_DIR="$(cd "$(dirname "$0")" && pwd)/reports"
mkdir -p "$REPORT_DIR"

echo "[ZAP] Running OWASP ZAP Baseline Scan against ${TARGET_URL}..."
echo "[ZAP] Note: Active scanning must ONLY be run against isolated local lab environments."

docker run --rm --add-host=host.docker.internal:host-gateway \
  -v "${REPORT_DIR}:/zap/wrk:rw" \
  ghcr.io/zaproxy/zaproxy:stable \
  zap-baseline.py -t "${TARGET_URL}" \
  -r zap-baseline-report.html \
  -J zap-baseline-report.json \
  -w zap-baseline-report.md \
  -I || true

echo "[ZAP] Reports generated in ${REPORT_DIR}:"
ls -la "$REPORT_DIR"
