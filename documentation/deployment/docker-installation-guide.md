# Docker & Docker Compose Installation Guide
## SecurePay Integrity Lab

### 1. Prerequisites
- Docker Engine 24+ / Docker Desktop **or lightweight Colima** (`brew install colima docker docker-compose && colima start --cpu 4 --memory 4`) with Compose v2 (`docker compose version`)
- OpenSSL 3+ (and optionally `mkcert` for browser-trusted local TLS certificates)

### 2. One-Command Startup & Shutdown
```bash
# Quick start (generates .env and local TLS certs if missing, builds & boots stack)
./start.sh

# Start with Prometheus & Grafana monitoring profile
./start.sh monitoring

# Start hardened production profile (Swagger & Vulnerable Lab disabled)
./start.sh prod

# Stop containers (preserves PostgreSQL persistent volume)
./stop.sh

# Stop containers AND delete all persistent database volumes
./stop.sh --purge-volumes
```

### 3. Standard Docker Compose Reference Commands
```bash
# Build all multi-stage images
docker compose build

# Start stack in background
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d

# Inspect container status and health checks
docker compose ps

# Follow structured JSON application logs
docker compose logs -f backend nginx

# Stop and remove containers (KEEPS postgres_data volume intact)
docker compose down

# Stop and remove containers AND DELETE persistent volumes (IRREVERSIBLE DATA LOSS)
docker compose down -v
```

### 4. Stopping Containers vs. Deleting Volumes
- **`docker compose down`**: Stops and removes containers and internal networks, but **preserves** the named Docker volume `securepay_postgres_data`. Restarting brings back all users, orders, payments, consents, and audit logs.
- **`docker compose down -v`**: Permanently deletes `securepay_postgres_data` and monitoring volumes. Next startup re-runs Flyway migrations (`V1`, `V2`) on a fresh database. Never run `-v` in production.

### 5. Container Hardening Controls
- Multi-stage builds (`maven:3.9.9-eclipse-temurin-21-alpine` -> `eclipse-temurin:21.0.6_7-jre-alpine`, `node:22.14.0-alpine` -> `nginxinc/nginx-unprivileged:1.27.4-alpine`).
- Non-root runtime users (`appuser` UID 1001, `nginx` UID 101, `postgres`).
- Only `nginx` exposes host ports `80` and `443`; PostgreSQL `5432` is strictly internal.
- CPU/Memory resource limits, health checks, JSON log rotation, and `no-new-privileges` in `docker-compose.prod.yml`.
