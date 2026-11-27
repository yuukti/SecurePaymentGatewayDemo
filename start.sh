#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT_DIR"

echo "================================================================"
echo " Starting SecurePay Integrity Lab"
echo "================================================================"

if ! command -v docker >/dev/null 2>&1; then
  echo "[ERROR] Docker CLI not found. Please install Docker Desktop / Docker Engine." >&2
  exit 1
fi

if ! docker info >/dev/null 2>&1; then
  echo "[ERROR] Docker daemon is not running. Start Docker and try again." >&2
  exit 1
fi

if [[ ! -f .env ]]; then
  echo "[SETUP] .env not found; copying .env.example -> .env"
  cp .env.example .env
  echo "[SETUP] Please review .env secrets before production deployment."
fi

if [[ ! -f docker/nginx/certs/localhost.pem || ! -f docker/nginx/certs/localhost-key.pem ]]; then
  echo "[TLS] Local TLS certificates missing; generating..."
  ./docker/scripts/generate-certs.sh
fi

PROFILE_ARGS=()
COMPOSE_FILES=(-f docker-compose.yml)

MODE="${1:-dev}"
if [[ "$MODE" == "prod" ]]; then
  COMPOSE_FILES+=(-f docker-compose.prod.yml)
elif [[ "$MODE" == "monitoring" ]]; then
  COMPOSE_FILES+=(-f docker-compose.dev.yml)
  PROFILE_ARGS+=(--profile monitoring)
else
  COMPOSE_FILES+=(-f docker-compose.dev.yml)
fi

echo "[DOCKER] Building and starting containers (mode=${MODE})..."
docker compose "${COMPOSE_FILES[@]}" ${PROFILE_ARGS[@]+"${PROFILE_ARGS[@]}"} up -d --build

echo "[WAIT] Checking service health..."
docker compose "${COMPOSE_FILES[@]}" ps

echo ""
echo "SecurePay Integrity Lab is starting over HTTPS (TLS 1.3):"
echo "  Web Application : https://localhost"
echo "  Swagger UI      : https://localhost/swagger-ui/index.html"
echo "  OpenAPI JSON    : https://localhost/v3/api-docs"
echo "  Health Endpoint : https://localhost/actuator/health"
echo ""
echo "Run './docker/scripts/verify-tls.sh' to verify TLS 1.3 strict enforcement."
