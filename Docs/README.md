# SecurePay Integrity Lab — Docs Hub (`Docs/`)

Welcome to the central visual architecture, diagrams, and dummy test data reference for **SecurePay Integrity Lab**.

## Diagrams Catalog (`Docs/diagrams/`)
> All diagrams are pre-rendered as crisp SVGs (`Docs/diagrams/svg/*.svg`) and embedded directly in each Markdown document so they render immediately in VS Code / IDE Markdown Preview with **zero plugins required**. You can also open **[diagrams-viewer.html](diagrams-viewer.html)** in any browser to view all 15 diagrams on one interactive page.

1. **[System, Network & Docker Deployment Diagrams](diagrams/system-architecture.md)**
   - High-Level System & Modular Monolith Architecture
   - TLS 1.3 Termination & Request Security Filter Pipeline
   - Container Exposure & Private Network Isolation Boundary
2. **[Authentication, RS256 JWT & Session Security Diagrams](diagrams/authentication-and-jwt-flows.md)**
   - Login, BCrypt Verification, Rate Limiting & Account Lockout Sequence
   - Refresh Token Rotation & Family Reuse-Detection Sequence
   - Logout & Immediate JTI Revocation Sequence
3. **[Order, Payment Integrity, Webhook & Refund Diagrams](diagrams/payment-and-order-flows.md)**
   - End-to-End Authoritative Order, GST, Tamper Defense & HMAC Verification Sequence
   - Payment Lifecycle State Machine (`CREATED -> PENDING -> SUCCESS / FAILED`)
   - Refund Workflow State Machine
   - Authenticated Webhook HMAC Verification Sequence
4. **[Security Attack & Defense Lab Diagrams](diagrams/security-attack-defense-flows.md)**
   - All 8 Attack Scenarios vs. Authoritative Backend Defenses
   - Environment A vs. Isolated Environment B (`/api/lab-vulnerable/**`) & Production Safety Guard
5. **[PostgreSQL 17 Database ER Diagram](diagrams/database-er-diagram.md)**
   - Complete 19-table Entity-Relationship Diagram with keys, constraints & relationships
6. **[DPDP Privacy & DevSecOps CI/CD Diagrams](diagrams/dpdp-and-devsecops-flows.md)**
   - India DPDP Act 2023 Data Erasure Workflow with Statutory Financial Retention Hold
   - GitHub Actions DevSecOps & VAPT Security Gate Pipeline
7. **[External Partner Webhooks (Angular, PHP, Mobile), UPPCL 5-DISCOMs & Multi-Tax Diagrams](diagrams/uppcl-webhooks-and-tax-flows.md)**
   - External Angular 19 BFF, PHP 8.3 Server & Mobile App Integration Architecture
   - Signed Inbound Order/Payment Webhook & Outbound HMAC Callback Sequence

## Dummy Users & Synthetic Test Data
- **[Dummy Users, Seeded Products & Synthetic Test Data Reference](dummy-users-and-test-data.md)**
  - Admin (`ADMIN-1001`) and Customer (`CUST-1001`, `CUST-1002`) credentials
  - Seeded INR products & exact GST breakdown
  - DPDP retention policies & isolated vulnerable lab fixtures
  - Ready-to-run `curl` attack & verification commands

## Extended Enterprise Documentation (`documentation/`)
For full SRS, LLD, Threat Model, Swagger/Postman guides, VAPT templates, Docker/TLS/Production/DR guides, and the Final Acceptance Report, see the [documentation/](../documentation/) directory and [FINAL-ACCEPTANCE-REPORT.md](../documentation/FINAL-ACCEPTANCE-REPORT.md).
