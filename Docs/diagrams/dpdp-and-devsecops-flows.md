# India DPDP Act 2023 & DevSecOps CI/CD Diagrams
## SecurePay Integrity Lab

### 1. DPDP Data Principal Erasure Workflow With Statutory Financial Retention Hold

![DPDP Data Principal Erasure Workflow With Statutory Financial Retention Hold](svg/dpdp-devsecops-1.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
flowchart TD
    Submit["Data Principal Submits Request<br/>POST /api/v1/dpdp/requests (DATA_ERASURE)"] --> HasFinancial{"Customer has Financial<br/>Orders / GST Invoices?"}
    HasFinancial -->|"YES"| FlagHold["Set legal_retention_hold = true<br/>Attach Statutory Tax & CERT-In Notice"]
    HasFinancial -->|"NO"| Standard["Set legal_retention_hold = false"]
    FlagHold --> AdminReview["Admin Reviews Request<br/>PATCH /api/v1/dpdp/requests/{id}"]
    Standard --> AdminReview
    AdminReview --> Decision{"Hold Active &<br/>Status == COMPLETED?"}
    Decision -->|"YES"| Partial["Status -> PARTIALLY_COMPLETED<br/>Anonymize phone & address PII<br/>PRESERVE Orders, Payments & Audit Logs"]
    Decision -->|"NO"| Complete["Status -> COMPLETED / REJECTED"]
    Partial --> AuditLog["Record DPDP_PRIVACY_REQUEST_REVIEWED Audit Event"]
    Complete --> AuditLog
```

</details>

### 2. DevSecOps CI/CD & VAPT Security Gate Pipeline

![DevSecOps CI/CD & VAPT Security Gate Pipeline](svg/dpdp-devsecops-2.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
flowchart LR
    Push["Git Push / Pull Request"] --> BuildBackend["Java 21 Build<br/>JUnit 5 + Mockito + REST Assured"]
    Push --> BuildFrontend["Node 22 Build<br/>TypeScript + Vitest/axe-core + Vite"]
    BuildBackend --> SCA["OWASP Dependency-Check<br/>(Fail CVSS >= 7.0)"]
    BuildFrontend --> SAST["Semgrep SAST + Custom Rules<br/>& SonarQube Analysis"]
    SCA --> SAST
    SAST --> DockerBuild["Multi-Stage Docker Build<br/>(Backend, Frontend, Nginx)"]
    DockerBuild --> Trivy["Trivy Container Scan<br/>(Fail on CRITICAL / HIGH)"]
    Trivy --> ComposeTest["Docker Compose Integration<br/>verify-tls.sh (TLS 1.3) + Newman (14 Folders)"]
    ComposeTest --> Artifacts["Publish SARIF, Surefire &<br/>Newman Reports"]
```

</details>
