-- ============================================================================
-- SecurePay Integrity Lab - Reference Seed Data (Flyway V2)
-- Roles, Initial Products (INR), and DPDP Retention Policies
-- Default demo users are seeded via controlled DemoUserInitializer using BCrypt
-- ============================================================================

INSERT INTO roles (id, name, description) VALUES
    ('11111111-1111-1111-1111-111111111101', 'ADMIN', 'Platform Administrator with user, product, audit, and DPDP governance access'),
    ('11111111-1111-1111-1111-111111111102', 'CUSTOMER', 'Authenticated Customer with strict self-owned order, payment, and privacy access');

INSERT INTO products (id, product_code, name, description, base_price, gst_percentage, active) VALUES
    ('22222222-2222-2222-2222-222222222201', 'PROD-BASIC', 'Basic Service', 'Essential security monitoring and baseline integrity checks for small workloads.', 500.00, 18.00, TRUE),
    ('22222222-2222-2222-2222-222222222202', 'PROD-STANDARD', 'Standard Service', 'Standard payment verification, automated reconciliation, and webhook protection.', 850.00, 18.00, TRUE),
    ('22222222-2222-2222-2222-222222222203', 'PROD-PREMIUM', 'Premium Service', 'Enterprise payment integrity suite with real-time tamper detection and GST invoicing.', 1500.00, 18.00, TRUE),
    ('22222222-2222-2222-2222-222222222204', 'PROD-ENTERPRISE', 'Enterprise Service', 'Full-stack VAPT telemetry, DPDP privacy governance, and dedicated security SLA.', 2500.00, 18.00, TRUE);

INSERT INTO retention_policies (id, data_category, retention_days, legal_basis, auto_delete_allowed, description) VALUES
    ('33333333-3333-3333-3333-333333333301', 'CUSTOMER_PROFILE_PII', 1095, 'Consent / Contract Performance (DPDP Act 2023 Sec. 6 & 8(7))', TRUE, 'Customer profile fields (name, phone, address) eligible for erasure upon withdrawal/closure when no active legal hold applies.'),
    ('33333333-3333-3333-3333-333333333302', 'FINANCIAL_ORDERS_PAYMENTS', 2920, 'Statutory Retention (Indian Income Tax Act / GST Act - 8 Years)', FALSE, 'Immutable order snapshots, GST invoices, payments, and refunds cannot be auto-deleted during erasure requests due to statutory tax retention.'),
    ('33333333-3333-3333-3333-333333333303', 'SECURITY_AND_AUDIT_LOGS', 1825, 'CERT-In Directions / Fraud Prevention & Legal Compliance (5 Years)', FALSE, 'Sanitized security events and audit trails preserved without secrets/tokens for incident investigation and compliance evidence.'),
    ('33333333-3333-3333-3333-333333333304', 'CONSENT_PROOF_RECORDS', 1825, 'DPDP Accountability Obligation (Proof of Notice & Consent)', FALSE, 'Timestamped consent grant and withdrawal records maintained to demonstrate lawful processing.');
