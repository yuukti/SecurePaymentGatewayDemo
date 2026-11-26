# India DPDP Act 2023 & DevSecOps CI/CD Diagrams
## SecurePay Integrity Lab

### 1. DPDP Data Principal Erasure Workflow With Statutory Financial Retention Hold

```mermaid
flowchart TD
    Submit["Data Principal Submits Request\nPOST /api/v1/dpdp/requests (DATA_ERASURE)"] --> HasFinancial{"Customer has Financial\nOrders / GST Invoices?"}
    HasFinancial -->|"YES"| FlagHold["Set legal_retention_hold = true\nAttach Statutory Tax & CERT-In Notice"]
    HasFinancial -->|"NO"| Standard["Set legal_retention_hold = false"]
    FlagHold --> AdminReview["Admin Reviews Request\nPATCH /api/v1/dpdp/requests/{id}"]
    Standard --> AdminReview
    AdminReview --> Decision{"Hold Active &\nStatus == COMPLETED?"}
    Decision -->|"YES"| Partial["Status -> PARTIALLY_COMPLETED\nAnonymize phone & address PII\nPRESERVE Orders, Payments & Audit Logs"]
    Decision -->|"NO"| Complete["Status -> COMPLETED / REJECTED"]
    Partial --> AuditLog["Record DPDP_PRIVACY_REQUEST_REVIEWED Audit Event"]
    Complete --> AuditLog
```

### 2. DevSecOps CI/CD & VAPT Security Gate Pipeline

```mermaid
flowchart LR
    Push["Git Push / Pull Request"] --> BuildBackend["Java 21 Build\nJUnit 5 + Mockito + REST Assured"]
    Push --> BuildFrontend["Node 22 Build\nTypeScript + Vitest/axe-core + Vite"]
    BuildBackend --> SCA["OWASP Dependency-Check\n(Fail CVSS >= 7.0)"]
    BuildFrontend --> SAST["Semgrep SAST + Custom Rules\n& SonarQube Analysis"]
    SCA --> SAST
    SAST --> DockerBuild["Multi-Stage Docker Build\n(Backend, Frontend, Nginx)"]
    DockerBuild --> Trivy["Trivy Container Scan\n(Fail on CRITICAL / HIGH)"]
    Trivy --> ComposeTest["Docker Compose Integration\nverify-tls.sh (TLS 1.3) + Newman (14 Folders)"]
    ComposeTest --> Artifacts["Publish SARIF, Surefire &\nNewman Reports"]
```
