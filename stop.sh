#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT_DIR"

if [[ "${1:-}" == "--purge-volumes" || "${1:-}" == "-v" ]]; then
  echo "[STOP] Stopping containers and REMOVING persistent volumes (PostgreSQL data will be erased)..."
  docker compose -f docker-compose.yml -f docker-compose.dev.yml --profile monitoring down -v
else
  echo "[STOP] Stopping containers (preserving persistent PostgreSQL volumes)..."
  docker compose -f docker-compose.yml -f docker-compose.dev.yml --profile monitoring down
  echo "[INFO] Use './stop.sh --purge-volumes' to delete database volumes as well."
fi
