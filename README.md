# SecurePay Integrity Lab

**Secure Payment, Identity Protection, India DPDP Act 2023 & VAPT Demonstration Platform**

[![Java 21](https://img.shields.io/badge/Java-21%20LTS-007396?logo=openjdk&logoColor=white)](backend/pom.xml)
[![Spring Boot 3.4](https://img.shields.io/badge/Spring%20Boot-3.4.3-6DB33F?logo=springboot&logoColor=white)](backend/pom.xml)
[![React 18 + TS](https://img.shields.io/badge/React-18%20%2B%20TypeScript-61DAFB?logo=react&logoColor=black)](frontend/package.json)
[![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)](backend/src/main/resources/db/migration/V1__initial_schema.sql)
[![TLS 1.3 Strict](https://img.shields.io/badge/TLS-1.3%20Strict-0d766e)](docker/nginx/ssl-params.conf)
[![WCAG 2.2 AA](https://img.shields.io/badge/Accessibility-WCAG%202.2%20AA-1d4ed8)](documentation/testing/test-automation-execution-guide.md)

**SecurePay Integrity Lab** is an enterprise-grade, full-stack, Docker-deployable demonstration and security testing platform built to prove one core principle: **never trust data received from the browser**. It showcases real-world attacks executed via Chrome/Firefox DevTools, Postman, Swagger UI, Burp Suite, and automated security tools—and demonstrates how a hardened backend detects, blocks, and audits every manipulation attempt.

---

## Table of Contents
- [Architecture Overview](#architecture-overview)
- [Core Security & Compliance Capabilities](#core-security--compliance-capabilities)
- [Quick Start (Docker + HTTPS TLS 1.3)](#quick-start-docker--https-tls-13)
- [Dummy Users & Seeded Demo Data](#dummy-users--seeded-demo-data)
- [Dual-Environment Design (Secure vs. Isolated Vulnerable Lab)](#dual-environment-design-secure-vs-isolated-vulnerable-lab)
- [Interactive Security Attack & Defense Lab (8 Scenarios)](#interactive-security-attack--defense-lab-8-scenarios)
- [Visual Diagrams & Docs Hub (`Docs/`)](#visual-diagrams--docs-hub-docs)
- [Running Automated Tests, VAPT & Load Benchmarks](#running-automated-tests-vapt--load-benchmarks)
- [Project Directory Structure](#project-directory-structure)
- [Enterprise Documentation Index](#enterprise-documentation-index)

---

## Architecture Overview

![SecurePay Integrity Lab Architecture Overview](Docs/diagrams/svg/readme-architecture-1.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
flowchart TB
    Client["Browser / DevTools / Postman / Swagger / Burp / ZAP"]
    Nginx["Nginx Reverse Proxy<br/>Port 80 -> 301 HTTPS | Port 443 TLS 1.3 Strict"]

    subgraph Net["Internal Docker Network (securepay-internal)"]
        FE["React 18 + TypeScript + MUI<br/>Unprivileged Nginx (:8081)"]
        API["Spring Boot 3.4 API (Java 21 :8080)<br/>Auth | Users | Products | Orders | Payments | Lab | DPDP | Audit"]
        DB[("PostgreSQL 17 (:5432 Internal Only)<br/>19 Flyway-Managed Tables")]
        Mon["Prometheus (:9090) & Grafana (:3000)<br/>Optional Monitoring Profile"]
    end

    GW["Mock Payment Provider (Default) / Razorpay Sandbox (Optional)"]

    Client -->|"HTTPS (TLS 1.3)"| Nginx
    Nginx --> FE
    Nginx --> API
    API --> DB
    API --> GW
    Mon --> API
```

</details>

> Explore all **12+ architecture, sequence, state machine, ER, DPDP, and CI/CD diagrams** in **[Docs/README.md](Docs/README.md)**.

---

## Core Security & Compliance Capabilities

| Domain | Implemented Controls |
| :--- | :--- |
| **Transport Security** | Strict **TLS 1.3 only** at Nginx (`ssl_early_data off`), mandatory HTTP 80 -> HTTPS 443 `301` redirect, SSLv2/v3/TLS 1.0/1.1/1.2 disabled, HSTS, CSP, `X-Frame-Options: DENY`, `nosniff`. Optional TLS 1.2 compat profile documented. |
| **Authentication & Session** | Asymmetric **RS256** JWT (15m TTL, pinned `alg`, `iss`, `aud`, `exp`, `jti`), JTI logout revocation, SHA-256 **refresh token rotation** with full-family theft/reuse revocation, BCrypt (strength 12), 5-failure account lockout (`423`), rate limiting (`429`), `HttpOnly; Secure; SameSite=Strict` cookies + `X-XSRF-TOKEN` double-submit CSRF. |
| **Authorization & Anti-IDOR** | Deny-by-default Spring Security 6, RBAC (`ADMIN`, `CUSTOMER`), `@PreAuthorize`, strict BOLA resource ownership checks on customers/orders/payments/consents, DTO mass-assignment rejection. |
| **Payment Integrity** | Exact `BigDecimal` / `NUMERIC(12,2)` INR & GST math, immutable order snapshots, backend-authoritative gateway order creation, constant-time **HMAC-SHA256** payment & webhook verification, mandatory `Idempotency-Key` duplicate prevention, reconciliation & refund workflows. |
| **India DPDP Act 2023 Module** | Versioned consent grant/withdrawal ledger, personal data viewer & JSON export, data correction/erasure/grievance workflows, automatic **statutory retention hold** preventing erasure of GST orders/payments/audit trails. |
| **Audit & Observability** | Sanitized `audit_events` & `security_events` (zero passwords/JWTs stored), structured JSON logs with `X-Correlation-ID`, Spring Actuator probes, Prometheus custom security/payment metrics, Grafana dashboard. |
| **Accessibility** | WCAG 2.2 AA oriented Material UI interface, native `<dialog>` modals, skip links, keyboard-scrollable tables, verified via Vitest + `axe-core` and Playwright `@axe-core/playwright`. |

---

## Quick Start (Docker + HTTPS TLS 1.3)

### Prerequisites
- Docker Engine 24+ / Docker Desktop **or lightweight Colima on macOS** (`brew install colima docker docker-compose && colima start --cpu 4 --memory 4`) with Compose v2
- OpenSSL 3+ (optional `mkcert` recommended for locally-trusted TLS certificates)

### Start the Full Stack
```bash
# 1. Start in development mode (auto-creates .env and local TLS certs if absent)
./start.sh

# Optional: include Prometheus & Grafana monitoring stack
./start.sh monitoring

# Optional: start hardened production profile (Swagger & Vulnerable Lab disabled)
./start.sh prod

# 2. Independently verify HTTP->HTTPS redirect, TLS 1.3 handshake & TLS 1.2 rejection
./docker/scripts/verify-tls.sh
```

### Stop the Stack
```bash
# Stop containers (PRESERVES persistent PostgreSQL volumes)
./stop.sh

# Stop containers AND DELETE persistent database volumes (clean reset)
./stop.sh --purge-volumes
```

### Service Endpoints
| Service | URL | Notes |
| :--- | :--- | :--- |
| **React Security & Admin Console** | `https://localhost` | Served over TLS 1.3 via Nginx |
| **External Angular 19 UPPCL Portal** | `https://localhost/angular-portal/` | External Angular 19 SPA + Node BFF HMAC Signer & Callback Receiver |
| **External PHP 8.3 UPPCL Portal** | `https://localhost/php-portal/` | External PHP 8.3 Server-to-Server HMAC Signer & `webhook-receiver.php` |
| **Swagger UI (OpenAPI 3)** | `https://localhost/swagger-ui/index.html` | Bearer JWT Authorize button enabled in dev |
| **OpenAPI 3 JSON** | `https://localhost/v3/api-docs` | Machine-readable schema |
| **Health Probe** | `https://localhost/actuator/health` | Only `/actuator/health` exposed publicly |
| **Prometheus** *(monitoring)* | `http://127.0.0.1:9090` | Localhost-bound only |
| **Grafana** *(monitoring)* | `http://127.0.0.1:3000` | Auto-provisioned Security & Health dashboard |

---

## Dummy Users & Seeded Demo Data

Local development & test profiles automatically seed these synthetic BCrypt-hashed accounts (disabled in `prod`):

| Role | Email | Password | User ID | Primary Use |
| :--- | :--- | :--- | :--- | :--- |
| **ADMIN** | `admin@securepay.demo` | `Admin@12345` | `ADMIN-1001` | Admin dashboard, users, product pricing, reconciliation, refunds, audit, DPDP review |
| **CUSTOMER** | `customer@securepay.demo` | `Customer@12345` | `CUST-1001` | Customer portal, orders, payment tampering, Security Lab, DPDP self-service |
| **CUSTOMER** | `customer2@securepay.demo` | `Customer@12345` | `CUST-1002` | Cross-customer IDOR / BOLA & identity manipulation target |

**Seeded INR Services**: Basic Service (`₹500` -> `₹590` w/ 18% GST), Standard Service (`₹850` -> `₹1,003`), Premium Service (`₹1,500` -> `₹1,770`), Enterprise Service (`₹2,500` -> `₹2,950`).

> Full dummy user profiles, UUIDs, seeded DPDP consents, retention policies, vulnerable lab fixtures, and ready-to-run `curl` payloads are documented in **[Docs/dummy-users-and-test-data.md](Docs/dummy-users-and-test-data.md)**.

---

## Dual-Environment Design (Secure vs. Isolated Vulnerable Lab)

- **Environment A — Secure Application (`/api/v1/**`, Default)**: Enforces all cryptographic, authorization, monetary integrity, idempotency, and audit controls.
- **Environment B — Isolated Vulnerable Lab (`/api/lab-vulnerable/**`, Disabled by Default)**:
  - Opt-in ONLY via `LAB_VULNERABLE_MODE=true` in a non-production profile (`dev`).
  - Uses isolated synthetic in-memory data only—never touches PostgreSQL customer data or real payment gateway credentials.
  - **`VulnerableLabSafetyGuard` refuses to boot (`IllegalStateException`)** if `LAB_VULNERABLE_MODE=true` is ever combined with the `prod` profile (verified by automated unit tests).

---

## Interactive Security Attack & Defense Lab (8 Scenarios)

Navigate to **Security Attack & Defense Lab** (`/security-lab`) to run live attack simulations, compare against secure validation (and optionally `/api/lab-vulnerable/**`), inspect `SEC-*` audit events, and export JSON reports:

1. **Test 1 — Payment Amount Manipulation**: Tamper Premium Service `₹1,770` -> `₹1` -> backend enforces `₹1,770` & logs `PAYMENT_TAMPERING`.
2. **Test 2 — Customer Identity Manipulation**: Spoof `customerId: CUST-1002` -> rejected with `403` & `IDENTITY_MANIPULATION`.
3. **Test 3 — JWT Payload Manipulation**: Alter `roles` / `exp` -> RS256 verification fails with `401` & `JWT_INVALID`.
4. **Test 4 — Privilege Escalation**: Mass-assign `role: ADMIN` -> rejected with `403` & `PRIVILEGE_ESCALATION`.
5. **Test 5 — Payment Status Manipulation**: Inject `status: SUCCESS` without valid HMAC -> rejected with `422` & `STATUS_MANIPULATION`.
6. **Test 6 — API Parameter Manipulation (IDOR)**: Query another customer's order -> blocked with `403` & `IDOR_ATTEMPT`.
7. **Test 7 — Replay Attack**: Resubmit same `Idempotency-Key` -> returns original payment (`idempotentReplay: true`) with zero duplicate charge & `REPLAY_DETECTED`.
8. **Test 8 — Local Storage Manipulation**: Tamper `localStorage` role/ID/amount -> ignored completely by server-side JWT & DB checks.

---

## Visual Diagrams & Docs Hub (`Docs/`)

All diagrams and dummy test fixtures live in the dedicated **[Docs/](Docs/README.md)** directory:

| Document | Contents |
| :--- | :--- |
| [Docs/README.md](Docs/README.md) | Visual documentation hub & index |
| [Docs/dummy-users-and-test-data.md](Docs/dummy-users-and-test-data.md) | Complete dummy user table, product UUIDs, DPDP fixtures, vulnerable lab fixtures & `curl` commands |
| [Docs/diagrams/system-architecture.md](Docs/diagrams/system-architecture.md) | System architecture, TLS 1.3 security filter pipeline, Docker network isolation |
| [Docs/diagrams/authentication-and-jwt-flows.md](Docs/diagrams/authentication-and-jwt-flows.md) | RS256 login/lockout, refresh rotation & family reuse detection, logout revocation |
| [Docs/diagrams/payment-and-order-flows.md](Docs/diagrams/payment-and-order-flows.md) | Order/payment tamper-defense sequence, payment & refund state machines, webhook HMAC flow |
| [Docs/diagrams/security-attack-defense-flows.md](Docs/diagrams/security-attack-defense-flows.md) | All 8 attack/defense mappings & Environment A/B production safety guard |
| [Docs/diagrams/database-er-diagram.md](Docs/diagrams/database-er-diagram.md) | Full 19-table PostgreSQL 17 Mermaid ER diagram |
| [Docs/diagrams/dpdp-and-devsecops-flows.md](Docs/diagrams/dpdp-and-devsecops-flows.md) | DPDP statutory retention-hold erasure flow & GitHub Actions DevSecOps pipeline |

---

## Running Automated Tests, VAPT & Load Benchmarks

```bash
# Backend: JUnit 5 + Mockito + Spring Security MockMvc + REST Assured (18/18 tests)
cd backend && mvn -B test

# Frontend: TypeScript Check + Vitest/axe-core WCAG 2.2 AA + Production Vite Build
cd frontend && npm run typecheck && npm run test && npm run build

# API Security Suite: Postman 14-Folder Collection via Newman
./automation/postman/run-newman.sh https://localhost

# Browser E2E + Accessibility: Playwright & Python Selenium (Chrome / Firefox)
cd automation/playwright && npm install && ALLOW_LOCAL_SELF_SIGNED=true npm test
cd automation/selenium && pip install -r requirements.txt && ALLOW_LOCAL_SELF_SIGNED=true pytest test_securepay_e2e.py

# Performance Benchmark: k6 (50 -> 100 -> 200 Concurrent Users)
k6 run -e BASE_URL=https://localhost -e ALLOW_LOCAL_SELF_SIGNED=true automation/load-tests/k6-load-test.js

# VAPT & DevSecOps Scanners
./security-tests/zap/run-zap-baseline.sh
./security-tests/semgrep/run-semgrep.sh
./security-tests/dependency-check/run-dependency-check.sh
./security-tests/trivy/run-trivy.sh
```

---

## Project Directory Structure

```text
SecurePaymentGatewayDemo/
├── Docs/                        # Visual Mermaid diagrams hub & dummy user reference
│   ├── diagrams/                # System, Auth/JWT, Payment, Security Lab, ER, DPDP & CI/CD diagrams
│   ├── dummy-users-and-test-data.md
│   └── README.md
├── backend/                     # Java 21 / Spring Boot 3.4 modular monolith + JUnit/REST Assured
├── frontend/                    # React 18 / TypeScript / Vite / Material UI + Vitest/axe-core
├── database/migrations/         # Synced PostgreSQL 17 Flyway migrations (V1 & V2)
├── docker/                      # Nginx TLS 1.3 configs & cert/TLS/backup operational scripts
├── security-tests/              # OWASP ZAP, Semgrep rules, Dependency-Check & Trivy scripts
├── automation/                  # Playwright, Python Selenium, Newman runner & k6 load test
├── monitoring/                  # Prometheus scrape config & auto-provisioned Grafana dashboard
├── documentation/               # Full 20-document enterprise suite, Postman collection & Acceptance Report
├── .github/workflows/           # DevSecOps CI/CD pipeline (ci-devsecops.yml)
├── docker-compose*.yml          # Base, dev & hardened prod compose stacks
├── start.sh / stop.sh           # Single-command lifecycle scripts
└── README.md
```

---

## Enterprise Documentation Index

- **Architecture**: [SRS](documentation/architecture/software-requirements-specification.md) · [HLD](documentation/architecture/high-level-architecture.md) · [LLD](documentation/architecture/low-level-design.md) · [DB ER Diagram](documentation/architecture/database-er-diagram.md)
- **API & Testing**: [REST API Spec](documentation/api/rest-api-specification.md) · [Swagger Guide](documentation/api/swagger-usage-guide.md) · [Postman Guide](documentation/api/postman-testing-guide.md) · [Test Automation & VPAT](documentation/testing/test-automation-execution-guide.md) · [Performance Report Template](documentation/testing/performance-testing-report-template.md)
- **Security, DPDP & VAPT**: [Security Architecture & Threat Model](documentation/security/application-security-architecture.md) · [JWT Guide](documentation/security/jwt-authentication-guide.md) · [Payment Integrity Guide](documentation/security/payment-integrity-testing-guide.md) · [Security Lab Manual](documentation/security/security-lab-user-manual.md) · [DPDP Controls Mapping](documentation/dpdp/dpdp-technical-controls-mapping.md) · [VAPT Plan](documentation/security/vapt-test-plan.md) · [VAPT Template](documentation/security/vapt-findings-and-remediation-template.md)
- **Deployment & Verification**: [Docker Guide](documentation/deployment/docker-installation-guide.md) · [HTTPS/TLS 1.3 Guide](documentation/deployment/https-tls13-configuration-guide.md) · [Production Guide](documentation/deployment/production-deployment-guide.md) · [Backup & DR Guide](documentation/deployment/backup-and-disaster-recovery.md) · **[Final Acceptance Report](documentation/FINAL-ACCEPTANCE-REPORT.md)**
