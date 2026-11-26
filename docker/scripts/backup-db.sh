#!/usr/bin/env bash
set -euo pipefail

BACKUP_DIR="./backups"
mkdir -p "$BACKUP_DIR"

if [[ -f .env ]]; then
  set -a
  source .env
  set +a
fi

DB_NAME="${POSTGRES_DB:-securepay_lab}"
DB_USER="${POSTGRES_USER:-securepay_app}"
TS="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="${BACKUP_DIR}/securepay_${TS}.dump"

echo "[BACKUP] Dumping PostgreSQL database '${DB_NAME}' from container securepay-postgres..."
docker compose exec -T postgres pg_dump -U "$DB_USER" -d "$DB_NAME" -Fc > "$OUT_FILE"

if [[ ! -s "$OUT_FILE" ]]; then
  echo "[BACKUP] ERROR: Backup file is empty!" >&2
  exit 1
fi

shasum -a 256 "$OUT_FILE" > "${OUT_FILE}.sha256"
echo "[BACKUP] Success: $OUT_FILE ($(du -h "$OUT_FILE" | cut -f1))"
echo "[BACKUP] Checksum: $(cat "${OUT_FILE}.sha256")"
