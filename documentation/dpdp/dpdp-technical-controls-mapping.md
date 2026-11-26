# India DPDP Act 2023 — Technical Controls Mapping & Assessment Guide
## SecurePay Integrity Lab

> **Compliance Disclaimer**: Implementing these software screens and APIs does **NOT** by itself make an organization legally compliant with India's Digital Personal Data Protection (DPDP) Act, 2023 or its notified Rules. Full compliance requires legal review, formal privacy notices, Consent Manager / Data Protection Officer governance, breach notification SLAs, vendor DPAs, and periodic audits.

### 1. Control Mapping Matrix

| DPDP Act 2023 Principle / Section | Implemented Technical Control in SecurePay | Operational Requirement (Outside Software) | Evidence Required for Audit |
| :--- | :--- | :--- | :--- |
| **Notice & Free, Specific, Informed Consent (Sec. 5 & 6)** | `consent_records` table + `/api/v1/dpdp/consents` storing `purpose_code`, `purpose_description`, `consent_version`, `collection_channel`, UTC `granted_at` | Legal drafting of multilingual notices (English + Eighth Schedule languages) | Exported consent ledger + versioned privacy notice archive |
| **Right to Withdraw Consent (Sec. 6(4))** | `POST /api/v1/dpdp/consents/{id}/withdraw` records UTC `withdrawn_at` and audit event | Downstream operational cessation of optional processing | Audit trail showing withdrawal timestamp & status change |
| **Right to Access Information (Sec. 11)** | `GET /api/v1/dpdp/personal-data` & `/export` provides structured JSON of profile, consents, orders, payments; logs access audit | Identity verification policy for offline requests | `DPDP_PERSONAL_DATA_ACCESSED_EXPORTED` audit entries |
| **Right to Correction & Erasure (Sec. 12)** | `privacy_requests` workflow (`DATA_CORRECTION`, `DATA_ERASURE`) with Admin review & profile contact anonymization | SLA tracking (timely response per DPDP Rules) | Resolved `privacy_requests` ledger + timestamps |
| **Statutory Retention Override (Sec. 8(7))** | Automatic `legal_retention_hold=true` prevents deletion of GST invoices, `orders`, `payments`, and `security_events` during erasure; `retention_policies` blocks `auto_delete_allowed` on financial/audit tables | Periodic legal review of Indian Income Tax, GST, and CERT-In retention mandates | Retention Policy Register & `PARTIALLY_COMPLETED` erasure resolution logs |
| **Right of Grievance Redressal (Sec. 13)** | `GRIEVANCE` request type in `privacy_requests` | Published Grievance Officer contact & escalation SLA to Data Protection Board of India | Grievance resolution logs & turnaround metrics |
| **Reasonable Security Safeguards (Sec. 8(5))** | TLS 1.3 strict, BCrypt hashing, RS256 JWT, BOLA/RBAC, rate limiting, sanitized audit logs, SAST/DAST/Trivy CI gates | Security awareness training, periodic external VAPT, key rotation SOPs | VAPT reports, TLS verification logs, CI/CD security artifacts |

### 2. Documented Operational Procedures
1. **Data Principal Rights Handling**: Customer submits request via UI/API -> unique `PRV-*` reference created -> Admin reviews within SLA -> non-essential PII corrected/anonymized while legally mandated financial/audit records remain protected under statutory hold.
2. **Breach Response Procedure**: Security alert detected in `security_events` / Prometheus -> contain compromised tokens via JTI/family revocation -> preserve forensic logs -> notify Data Protection Board of India and affected Data Principals per notified DPDP Rules timelines and CERT-In 6-hour reporting directions where applicable.
3. **Processor / Vendor Management**: Third-party payment gateways (e.g., Razorpay) must operate under executed Data Processing Agreements (DPAs) with webhook HMAC verification and strict data minimization.

### 3. Identified Gaps to Close Before Production Compliance Assessment
- Multilingual consent notice rendering (Eighth Schedule languages).
- Verifiable parental consent workflow if processing data of children (<18 years).
- Automated scheduled purge job for expired `CUSTOMER_PROFILE_PII` records past `retention_days` without active legal holds.
- Integration with registered Consent Managers once notified under DPDP Rules.
