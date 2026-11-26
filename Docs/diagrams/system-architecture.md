# System, Network & Deployment Diagrams
## SecurePay Integrity Lab

### 1. High-Level System & Docker Network Architecture

![High-Level System & Docker Network Architecture](svg/system-architecture-1.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
flowchart TB
    Client["Client Layer: Browser / Chrome DevTools / Postman / Swagger / Burp / ZAP"]
    Nginx["Nginx Reverse Proxy<br/>Ports 80 (301 Redirect) & 443 (TLS 1.3 Strict)"]

    subgraph DockerNet["Internal Docker Bridge Network (securepay-internal)"]
        FE["React 18 + TypeScript + MUI<br/>Static SPA on Unprivileged Nginx (:8081)"]
        API["Spring Boot 3.4 Modular Monolith<br/>Java 21 LTS (:8080)"]

        subgraph DomainModules["Backend Domain Modules"]
            Auth["Auth & RS256 JWT<br/>Rotation, Revocation, Lockout"]
            Users["User & Customer Mgmt<br/>RBAC & Mass-Assignment Guard"]
            Catalog["Products & Pricing<br/>BigDecimal + Pricing History"]
            Orders["Order Engine<br/>Immutable GST Snapshots"]
            Payments["Payment Engine<br/>Idempotency, HMAC, Webhooks, Refunds"]
            Lab["Security Attack & Defense Lab<br/>8 Scenarios + Gated Vulnerable Lab"]
            DPDP["DPDP Privacy & Consent<br/>Consent, Export, Erasure Hold"]
            Audit["Audit & Security Telemetry<br/>Sanitized Logs + Correlation IDs"]
        end

        DB[("PostgreSQL 17<br/>Internal Port :5432 Only<br/>Flyway Managed (19 Tables)")]
        Prom["Prometheus (:9090)<br/>Optional Monitoring Profile"]
        Graf["Grafana (:3000)<br/>Security & Health Dashboards"]
    end

    MockGW["Mock Payment Provider<br/>(Deterministic HMAC-SHA256)"]
    Razorpay["Razorpay Sandbox<br/>(Optional Real Gateway)"]

    Client -->|"HTTPS (TLS 1.3 Only)"| Nginx
    Nginx -->|"Static Assets & SPA Routes"| FE
    Nginx -->|"/api/*, /swagger-ui/*, /v3/api-docs"| API
    API --> DomainModules
    DomainModules --> DB
    Payments --> MockGW
    Payments -.->|"Optional Sandbox"| Razorpay
    Prom -->|"Scrape /actuator/prometheus"| API
    Graf -->|"PromQL"| Prom
```

</details>

### 2. TLS 1.3 Termination & Request Security Pipeline

![TLS 1.3 Termination & Request Security Pipeline](svg/system-architecture-2.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
flowchart LR
    Req["Incoming Request"] --> PortCheck{"Port 80 or 443?"}
    PortCheck -->|"Port 80 (HTTP)"| Redirect["301 Permanent Redirect to HTTPS"]
    PortCheck -->|"Port 443 (HTTPS)"| TlsCheck{"TLS Version Check"}
    TlsCheck -->|"SSLv2 / SSLv3 / TLS 1.0 / 1.1 / 1.2"| RejectTls["Handshake Rejected (Strict Mode)"]
    TlsCheck -->|"TLS 1.3 (0-RTT Early Data OFF)"| SecHeaders["Inject HSTS, CSP, X-Frame-Options, nosniff"]
    SecHeaders --> CorrFilter["CorrelationIdFilter (X-Correlation-ID)"]
    CorrFilter --> RateFilter["RateLimitingFilter (429 on Flood)"]
    RateFilter --> JwtFilter["JwtAuthenticationFilter<br/>RS256 Verify + JTI Blacklist + CSRF Check"]
    JwtFilter -->|"Invalid / Tampered / Revoked"| Unauth["401 Unauthorized + SEC Event"]
    JwtFilter -->|"Valid Principal"| Rbac["Spring Security RBAC & Method Security"]
    Rbac -->|"Insufficient Role / IDOR"| Forbidden["403 Forbidden + SEC Event"]
    Rbac -->|"Authorized"| Controller["Domain Controller & Transactional Service"]
```

</details>

### 3. Container Exposure & Isolation Boundary

![Container Exposure & Isolation Boundary](svg/system-architecture-3.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
flowchart LR
    subgraph Host["Public / Host Interface"]
        P80["Host :80"]
        P443["Host :443"]
    end

    subgraph DMZ["Edge Container"]
        NG["securepay-nginx<br/>(Only Exposed Service)"]
    end

    subgraph Private["Private Internal Network (No Host Ports)"]
        FE2["securepay-frontend :8081<br/>Non-root UID 101"]
        BE2["securepay-backend :8080<br/>Non-root UID 1001"]
        PG2[("securepay-postgres :5432<br/>Named Volume: securepay_postgres_data")]
    end

    P80 --> NG
    P443 --> NG
    NG --> FE2
    NG --> BE2
    BE2 --> PG2
```

</details>
