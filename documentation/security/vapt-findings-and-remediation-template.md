# VAPT Findings & Remediation Report Template
## SecurePay Integrity Lab

- **Assessment Window**: `<YYYY-MM-DD to YYYY-MM-DD>`
- **Target Build / Commit**: `<git sha>`
- **Environment**: `Local Docker HTTPS (TLS 1.3)`
- **Assessor**: `<Name / Role>`

### 1. Executive Risk Summary
| Severity | Open | Mitigated | Accepted Risk | Total |
| :--- | :---: | :---: | :---: | :---: |
| Critical | 0 | 0 | 0 | 0 |
| High | 0 | 0 | 0 | 0 |
| Medium | 0 | 0 | 0 | 0 |
| Low / Info | 0 | 0 | 0 | 0 |

### 2. Finding Record Template
```markdown
#### [VAPT-001] <Short Finding Title>
- **Severity / CVSS 3.1**: <Critical | High | Medium | Low> (<Score>)
- **OWASP Category**: <e.g., API1:2023 BOLA / CWE-639>
- **Affected Endpoint / Component**: `<HTTP METHOD> <PATH>`
- **Steps to Reproduce**:
  1. ...
- **Evidence**: `<Request/Response snippet or Security Event SEC-XXXXXXXX>`
- **Remediation Recommendation**: <Specific code/config change>
- **Retest Status**: <Verified Fixed | Open>
```
