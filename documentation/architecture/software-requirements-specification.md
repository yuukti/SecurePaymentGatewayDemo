# Software Requirements Specification & Sprint Plan
## SecurePay Integrity Lab

### 1. Purpose & Scope
SecurePay Integrity Lab is a production-grade security education, API validation, DPDP privacy workflow, and VAPT testing platform demonstrating server-side enforcement of payment integrity, identity protection, JWT cryptographic validation, RBAC, idempotency, and auditability.

### 2. Functional Requirements Summary
- **FR-01 Identity & Auth**: Seeded demo Admin (`admin@securepay.demo` / `ADMIN-1001`) and Customer (`customer@securepay.demo` / `CUST-1001`), BCrypt hashing, `mustChangePassword` flag, RS256 JWT (15m), refresh token rotation & reuse detection, logout revocation, lockout after 5 failed attempts, forgot/change password, admin user management.
- **FR-02 Admin Dashboard**: KPIs for customers, products, orders, payments (success/failed/pending), security events, login attempts, tampering & unauthorized attempts; filterable tables and Recharts visualizations.
- **FR-03 Products & Pricing**: Admin CRUD, enable/disable, `BigDecimal` base price & GST %, immutable `pricing_history`, seeded services (Basic ₹500, Standard ₹850, Premium ₹1,500, Enterprise ₹2,500).
- **FR-04 Customer Dashboard**: Own profile, active products, orders, payment history, receipts, security notifications. Strict self-only visibility.
- **FR-05 Order Management**: Product + quantity selection, backend calculation of base/GST/total (e.g., Premium ₹1,500 + 18% GST ₹270 = ₹1,770), immutable order item snapshots.
- **FR-06 Payment Management**: Mock Gateway (default) & optional Razorpay sandbox, lifecycle `CREATED -> PENDING -> SUCCESS / FAILED`, HMAC verification, webhook endpoint, `Idempotency-Key` duplicate prevention, reconciliation, separate Refund workflow, downloadable receipts.
- **FR-07 Security Attack & Defense Lab**: All 8 interactive attack scenarios (Amount, Customer ID, JWT Payload, Privilege Escalation, Payment Status, IDOR Order Param, Replay Attack, Local Storage) with Run Attack Simulation, Run Secure Validation, Compare Results, View Audit Log, Export Report, plus isolated `/api/lab-vulnerable/**` local-only module.
- **FR-08 DPDP Compliance Module**: Consent grant/version/purpose/channel/withdrawal/history, personal data view/export, data correction & erasure workflows with statutory financial retention hold, retention policy config, privacy dashboard.
- **FR-09 Audit, Monitoring & Observability**: Sanitized `audit_events` & `security_events`, structured JSON logs with correlation IDs, Spring Actuator health checks, Prometheus metrics, Grafana dashboards.
- **FR-10 DevSecOps, Testing & Docs**: TLS 1.3 Nginx proxy, Docker Compose (dev/prod/monitoring), Swagger UI over HTTPS, 14-folder Postman collection + Newman, JUnit 5, REST Assured, Playwright + axe-core, Python Selenium, k6 load tests (50/100/200 VUs), OWASP ZAP, Semgrep, OWASP Dependency-Check, Trivy, GitHub Actions CI/CD, 20 documentation deliverables.

### 3. Non-Functional Requirements
- **Security**: Zero trust in browser input; TLS 1.3 strict; no plaintext secrets; OWASP Top 10 & API Top 10 compliant.
- **Accessibility**: WCAG 2.2 AA oriented MUI UI (contrast >= 4.5:1, semantic landmarks, keyboard navigation, ARIA labels, axe-core verification).
- **Performance**: Designed for 200 concurrent users with HikariCP pooling, DB indexes, pagination, and k6 benchmarks (thresholds: P95 < 500ms, error rate < 1%).

### 4. Incremental Sprint Plan
1. **Sprint 1 – Foundation**: Project structure, Docker Compose, Nginx TLS 1.3, PostgreSQL 17 Flyway migrations, Spring Boot 3 + Java 21 + React Vite MUI base.
2. **Sprint 2 – Identity & Access**: Users, Roles, RS256 JWT, Refresh rotation/revocation, CSRF/Cookies, Rate limiting & lockout, Login/Profile/Admin User Mgmt.
3. **Sprint 3 – Products, Orders & Payments**: Products + Pricing History, Immutable Orders + GST, Mock & Razorpay payment providers, HMAC verification, webhooks, idempotency, refunds.
4. **Sprint 4 – Security Lab & Audit**: All 8 attack/defense simulations, Audit & Security Events API/UI, isolated `/api/lab-vulnerable/**` guard.
5. **Sprint 5 – Swagger, Postman & DPDP**: OpenAPI 3 Bearer config, 14-folder Postman collection & Newman runner, DPDP Privacy & Consent Management.
6. **Sprint 6 – Automated Tests, VAPT & Monitoring**: JUnit 5 + Mockito + Spring Security Test, REST Assured, React unit/accessibility tests, Playwright, Selenium, k6, ZAP, Semgrep, Dependency-Check, Trivy, Prometheus/Grafana, CI/CD.
7. **Sprint 7 – Final Documentation & Acceptance**: All 20 docs, README.md, and honest Acceptance Verification Report.
