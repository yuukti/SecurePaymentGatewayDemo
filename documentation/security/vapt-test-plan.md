# VAPT Test Plan & DevSecOps Gate Policy
## SecurePay Integrity Lab

### 1. Scope & Authorization
- **Authorized Targets**: Local Docker Compose stack (`https://localhost`) and isolated staging environments ONLY. Active scanning against external/production systems is prohibited.
- **Methodology**: OWASP WSTG v4.2, OWASP API Security Top 10 (2023), NIST SP 800-52 Rev. 2.

### 2. Integrated Security Scanning Toolchain
| Layer | Tool | Script / Config | Output Report |
| :--- | :--- | :--- | :--- |
| DAST Baseline | OWASP ZAP | `./security-tests/zap/run-zap-baseline.sh` | `security-tests/zap/reports/zap-baseline-report.{html,json,md}` |
| Manual Proxy Intercept | Burp Suite | `documentation/security/security-lab-user-manual.md` | Manual evidence & screenshots |
| SAST (Custom + OWASP) | Semgrep | `./security-tests/semgrep/run-semgrep.sh` | `security-tests/semgrep/reports/semgrep-report.json` |
| Static Quality & Security | SonarQube | `sonar-project.properties` + GitHub Actions | SonarQube Quality Gate |
| SCA / Dependencies | OWASP Dependency-Check + `npm audit` | `./security-tests/dependency-check/run-dependency-check.sh` | `security-tests/dependency-check/reports/` |
| Container & FS Scan | Trivy | `./security-tests/trivy/run-trivy.sh` | `security-tests/trivy/reports/trivy-*.json` |
| TLS 1.3 Compliance | OpenSSL 3 | `./docker/scripts/verify-tls.sh` | Console pass/fail exit code |

### 3. CI/CD Security Gates & Exception Policy
- **Mandatory Fail Gates**:
  - Any `CRITICAL` or `HIGH` finding in Trivy (`exit-code: 1`) or OWASP Dependency-Check (`CVSS >= 7.0`) blocks container publication.
  - Any Semgrep `ERROR` finding (e.g., floating-point monetary arithmetic, unsigned JWT, JPA entity `@RequestBody` binding) fails the build.
- **Documented Exception Process**: Temporary suppressions require a security ticket with CVE ID, compensating control evidence, Security Architect sign-off, and maximum 30-day expiry date.
