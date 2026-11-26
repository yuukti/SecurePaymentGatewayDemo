# Dummy Users, Seeded Products & Synthetic Test Data Reference
## SecurePay Integrity Lab

> **IMPORTANT**: All accounts, phone numbers, addresses, and payment identifiers below are **100% synthetic demonstration fixtures** created automatically in `dev` / `test` profiles by `DemoUserInitializer` (using **BCrypt strength 12**) and Flyway `V2__seed_data.sql`. Demo seeding is automatically disabled when `SPRING_PROFILES_ACTIVE=prod`.

---

## 1. Seeded Application User Accounts (Environment A — Secure App)

| User ID | Role | Email (Username) | Password | Full Name | Phone | Address | Must Change Password | Purpose in Testing |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- |
| **`ADMIN-1001`** | `ADMIN` | `admin@securepay.demo` | `Admin@12345` | Platform Security Administrator | `+91-9800000001` | Bengaluru Security HQ, India | `true` | Admin dashboard, user mgmt, product pricing, reconciliation, refunds, audit logs, DPDP review |
| **`CUST-1001`** | `CUSTOMER` | `customer@securepay.demo` | `Customer@12345` | Aarav Sharma (Demo Customer) | `+91-9800001001` | Mumbai, Maharashtra, India | `false` | Primary customer flow, order creation, payment tampering demos, Security Lab, DPDP self-service |
| **`CUST-1002`** | `CUSTOMER` | `customer2@securepay.demo` | `Customer@12345` | Priya Nair (IDOR Test Customer) | `+91-9800001002` | Pune, Maharashtra, India | `false` | Cross-customer IDOR / BOLA & identity spoofing target (`CUST-1001` <-> `CUST-1002`) |

### Initial Seeded DPDP Consents for `CUST-1001`
| Purpose Code | Description | Version | Status | Channel |
| :--- | :--- | :---: | :---: | :---: |
| `PAYMENT_PROCESSING` | Processing order, GST invoicing, and payment gateway settlement. | `v1.0` | `GRANTED` | `WEB_UI` |
| `SECURITY_FRAUD_MONITORING` | Detecting payment tampering, unauthorized access, and account takeover. | `v1.0` | `GRANTED` | `WEB_UI` |

---

## 2. Seeded Product Catalog & Authoritative INR Pricing (Flyway `V2__seed_data.sql`)

| Product UUID | Product Code | Name | Base Price (INR) | GST % | GST Amount (INR) | Authoritative Total (INR) |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| `22222222-2222-2222-2222-222222222201` | `PROD-BASIC` | Basic Service | ₹500.00 | 18.00% | ₹90.00 | **₹590.00** |
| `22222222-2222-2222-2222-222222222202` | `PROD-STANDARD` | Standard Service | ₹850.00 | 18.00% | ₹153.00 | **₹1,003.00** |
| `22222222-2222-2222-2222-222222222203` | `PROD-PREMIUM` | Premium Service | ₹1,500.00 | 18.00% | ₹270.00 | **₹1,770.00** |
| `22222222-2222-2222-2222-222222222204` | `PROD-ENTERPRISE` | Enterprise Service | ₹2,500.00 | 18.00% | ₹450.00 | **₹2,950.00** |

---

## 3. Seeded DPDP Retention Policies

| Data Category | Retention Days | Auto-Delete Allowed | Legal Basis |
| :--- | :---: | :---: | :--- |
| `CUSTOMER_PROFILE_PII` | 1095 (3 yrs) | `true` | Consent / Contract Performance (DPDP Act 2023 Sec. 6 & 8(7)) |
| `FINANCIAL_ORDERS_PAYMENTS` | 2920 (8 yrs) | `false` (Locked) | Indian Income Tax Act / GST Act Statutory Retention |
| `SECURITY_AND_AUDIT_LOGS` | 1825 (5 yrs) | `false` (Locked) | CERT-In Directions / Fraud Prevention & Legal Compliance |
| `CONSENT_PROOF_RECORDS` | 1825 (5 yrs) | `false` (Locked) | DPDP Accountability Obligation (Proof of Notice & Consent) |

---

## 4. Isolated Vulnerable Lab Synthetic Fixtures (Environment B — Local Only)

Active ONLY when started locally with `LAB_VULNERABLE_MODE=true` (non-prod profile). Completely decoupled from PostgreSQL and real gateways:

| Fixture Type | Identifier | Synthetic Owner | Amount | Endpoint |
| :--- | :--- | :--- | :---: | :--- |
| Synthetic Order 1 | `SYN-ORD-1001` | `SYN-CUST-1` | ₹1,770.00 | `GET /api/lab-vulnerable/orders/SYN-ORD-1001` |
| Synthetic Order 2 | `SYN-ORD-1002` | `SYN-CUST-2` | ₹2,950.00 | `GET /api/lab-vulnerable/orders/SYN-ORD-1002` |
| Synthetic Profile | `SYN-CUST-1` | Synthetic Demo User (`CUSTOMER`) | N/A | `PUT /api/lab-vulnerable/profile` |
| Synthetic Pay Demo | Dynamic `SYN-PAY-*` | Client-controlled | Trusts client | `POST /api/lab-vulnerable/payments/pay` |

---

## 5. Quick Copy-Paste API Test Commands (`curl`)

```bash
# 1. Login as Customer (CUST-1001)
TOKEN=$(curl -sk -X POST https://localhost/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"customer@securepay.demo","password":"Customer@12345"}' \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['accessToken'])")

# 2. Test Amount Tampering (Client sends INR 1.00 -> Server enforces INR 1,770.00)
curl -sk -X POST https://localhost/api/v1/orders \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"productId":"22222222-2222-2222-2222-222222222203","quantity":1,"amount":1.00}'

# 3. Test IDOR / Cross-Customer Access (CUST-1001 -> CUST-1002 -> Expect 403)
curl -sk -i https://localhost/api/v1/customers/CUST-1002 \
  -H "Authorization: Bearer $TOKEN"

# 4. Test Role Escalation / Mass Assignment (Expect 403)
curl -sk -i -X PUT https://localhost/api/v1/customers/me \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"fullName":"Aarav","role":"ADMIN"}'

# 5. Test RBAC Admin Access with Customer Token (Expect 403)
curl -sk -i https://localhost/api/v1/admin/dashboard \
  -H "Authorization: Bearer $TOKEN"
```
