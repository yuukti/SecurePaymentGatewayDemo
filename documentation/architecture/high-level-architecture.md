# High-Level Architecture & Docker Deployment Design
## SecurePay Integrity Lab

### 1. Executive Summary
**SecurePay Integrity Lab** is an enterprise-grade, modular monolith demonstration and security verification platform built with **Java 21 / Spring Boot 3.x**, **React 18 / TypeScript / Material UI**, **PostgreSQL 17**, and **Nginx (TLS 1.3 strict)**. It demonstrates why security-critical invariants—payment amounts, customer identity, authorization, payment finality, and personal data protection—must be enforced strictly on the server rather than trusted from the browser.

### 2. System Architecture Diagram

![High-Level System Architecture](../../Docs/diagrams/svg/system-architecture-1.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
flowchart TB
    Client["Browser / Postman / Swagger / ZAP / Selenium / Playwright"]
    Nginx["Nginx Reverse Proxy<br/>Ports 80 (301->443) & 443 (TLS 1.3 Strict)"]

    subgraph InternalNet["Docker Internal Bridge Network (securepay-net)"]
        FE["ReactJS + TypeScript + MUI<br/>(Vite Static Bundle on Internal Nginx :8081)"]
        API["Spring Boot 3.x Modular Monolith<br/>(Java 21 LTS :8080)"]

        subgraph Modules["Backend Domain Modules"]
            Auth["Auth & Identity<br/>RS256 JWT + Refresh Rotation + Lockout"]
            Catalog["Products & Pricing<br/>BigDecimal + Pricing Audit"]
            Orders["Order Engine<br/>Immutable Snapshots + GST"]
            Payments["Payment Engine<br/>Idempotency + HMAC Verification + Refunds"]
            Lab["Security Attack & Defense Lab<br/>+ Gated /api/lab-vulnerable/**"]
            DPDP["DPDP Privacy & Consent<br/>Consent + Erasure + Export + Retention"]
            Audit["Audit & Security Events<br/>Structured JSON + Correlation IDs"]
        end

        DB[("PostgreSQL 17<br/>Internal Only :5432<br/>Flyway Managed")]
        Prom["Prometheus (:9090)<br/>Scrapes /actuator/prometheus"]
        Graf["Grafana (:3000)<br/>Security & Health Dashboards"]
    end

    MockGW["Mock Payment Provider<br/>(Deterministic Signed HMAC)"]
    Razorpay["Razorpay Sandbox<br/>(Optional Real Gateway)"]

    Client -->|"HTTPS (TLS 1.3 Only)"| Nginx
    Nginx -->|"Static / SPA"| FE
    Nginx -->|"/api/*, /swagger-ui/*, /v3/api-docs"| API
    API --> Modules
    Modules --> DB
    Payments --> MockGW
    Payments -.->|"Optional Sandbox"| Razorpay
    Prom -->|"Internal Scrape"| API
    Graf --> Prom
```

</details>

### 3. Architectural Principles
1. **Modular Monolith**: Clean package-by-feature boundaries (`auth`, `user`, `product`, `order`, `payment`, `lab`, `dpdp`, `audit`, `security`, `vulnerable`) without unnecessary microservices or Kafka overhead.
2. **Zero Trust Towards Browser Input**:
   - Monetary amounts and GST are computed exclusively on the server using `BigDecimal` (`NUMERIC(12,2)` in PostgreSQL).
   - Customer identity is always extracted from the verified RS256 JWT `SecurityContext`, never from request payloads, query params, or browser storage.
   - Payment status transitions to `SUCCESS` only after cryptographic signature and order-amount reconciliation against the payment provider.
3. **Dual-Environment Separation**:
   - **Environment A (Secure Application)**: Default mode; enforces RS256 JWT, RBAC, BOLA/ownership checks, idempotency, DTO allowlisting, and security event auditing across all `/api/**` routes.
   - **Environment B (Isolated Vulnerable Lab)**: Mounted strictly under `/api/lab-vulnerable/**`, disabled by default, requires both `LAB_VULNERABLE_MODE=true` and non-production Spring profile (`!prod`), and fails fast on startup if misconfigured in production.
4. **Network & TLS Isolation**:
   - Only `nginx` binds host ports `80` and `443`.
   - `backend`, `frontend`, and `postgres` communicate exclusively over an internal Docker bridge network (`securepay-internal`).
   - PostgreSQL port `5432` is never published in production (`docker-compose.yml` / `docker-compose.prod.yml`).
   - Default TLS profile enforces **TLS 1.3 only** (`ssl_protocols TLSv1.3;`, `ssl_early_data off;`); an optional documented compatibility override enables TLS 1.2 + TLS 1.3 for legacy integrations.

### 4. Docker Deployment Topology

| Service | Base Image (Pinned) | Exposure | Health Check | Non-Root | Persistent Volume |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `nginx` | `nginx:1.27.4-alpine` | Host `80`, `443` | `wget --no-check-certificate -qO- https://127.0.0.1/healthz` | Worker user `nginx` | `./docker/nginx/certs` (ro) |
| `frontend` | `node:22.14.0-alpine` -> `nginxinc/nginx-unprivileged:1.27.4-alpine` | Internal `8081` | `wget -qO- http://127.0.0.1:8081/healthz` | `nginx` (UID 101) | None |
| `backend` | `maven:3.9.9-eclipse-temurin-21-alpine` -> `eclipse-temurin:21.0.6_7-jre-alpine` | Internal `8080` | `wget -qO- http://127.0.0.1:8080/actuator/health` | `appuser` (UID 1001) | `backend-logs` |
| `postgres` | `postgres:17.4-alpine` | Internal `5432` only | `pg_isready -U ${POSTGRES_USER} -d ${POSTGRES_DB}` | `postgres` | `postgres-data` |
| `prometheus` | `prom/prometheus:v3.2.1` | Optional profile (`monitoring`) | `wget -qO- http://127.0.0.1:9090/-/healthy` | `nobody` | `prometheus-data` |
| `grafana` | `grafana/grafana:11.5.2` | Optional profile (`monitoring`) | `wget -qO- http://127.0.0.1:3000/api/health` | `grafana` | `grafana-data` |

### 5. Configuration Profiles
- **`dev` (`docker-compose.dev.yml`)**: Enables Swagger UI, verbose structured logs, optional `LAB_VULNERABLE_MODE=true` for local attack comparison, and local mkcert TLS certificates.
- **`prod` (`docker-compose.prod.yml`)**: Disables Swagger UI by default, disables `/api/lab-vulnerable/**` (startup hard-fail if enabled), enforces strict HSTS (`max-age=63072000; includeSubDomains`), restricts Actuator endpoints to internal network, enforces resource limits (`mem_limit`, `cpus`), and removes all host port mappings except Nginx `80`/`443`.
