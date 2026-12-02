-- ============================================================================
-- SecurePay Integrity Lab - Flyway V3
-- Configurable Multi-Tax Engine, UPPCL 5-DISCOM Electricity Consumers,
-- External Partner Integration Clients & Outbound Webhook Delivery Ledger
-- ============================================================================

CREATE TABLE tax_configurations (
    id UUID PRIMARY KEY,
    tax_code VARCHAR(48) NOT NULL UNIQUE,
    tax_name VARCHAR(120) NOT NULL,
    applicable_scope VARCHAR(32) NOT NULL,
    calculation_type VARCHAR(24) NOT NULL,
    rate NUMERIC(10, 4) NOT NULL CHECK (rate >= 0),
    active BOOLEAN NOT NULL DEFAULT FALSE,
    description VARCHAR(500) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE electricity_consumers (
    id UUID PRIMARY KEY,
    account_number VARCHAR(20) NOT NULL UNIQUE,
    discom_code VARCHAR(16) NOT NULL,
    discom_name VARCHAR(160) NOT NULL,
    division_name VARCHAR(120) NOT NULL,
    subdivision_name VARCHAR(120) NOT NULL,
    consumer_name VARCHAR(160) NOT NULL,
    mobile VARCHAR(24) NOT NULL,
    email VARCHAR(160) NOT NULL,
    tariff_category VARCHAR(64) NOT NULL,
    sanctioned_load_kw NUMERIC(6, 2) NOT NULL CHECK (sanctioned_load_kw > 0),
    meter_type VARCHAR(16) NOT NULL,
    meter_number VARCHAR(40) NOT NULL UNIQUE,
    bill_number VARCHAR(48),
    billing_cycle VARCHAR(16),
    units_consumed_kwh INTEGER,
    bill_amount NUMERIC(12, 2) CHECK (bill_amount IS NULL OR bill_amount >= 0),
    late_payment_surcharge NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (late_payment_surcharge >= 0),
    due_date DATE,
    bill_status VARCHAR(24),
    current_balance NUMERIC(12, 2),
    min_recharge_amount NUMERIC(12, 2) NOT NULL DEFAULT 100.00,
    max_recharge_amount NUMERIC(12, 2) NOT NULL DEFAULT 50000.00,
    last_sts_token VARCHAR(40),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE integration_clients (
    id UUID PRIMARY KEY,
    client_id VARCHAR(64) NOT NULL UNIQUE,
    client_name VARCHAR(160) NOT NULL,
    client_type VARCHAR(32) NOT NULL,
    webhook_secret VARCHAR(255) NOT NULL,
    callback_url VARCHAR(500),
    allowed_origin VARCHAR(255),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE webhook_deliveries (
    id UUID PRIMARY KEY,
    delivery_reference VARCHAR(40) NOT NULL UNIQUE,
    direction VARCHAR(16) NOT NULL,
    client_id VARCHAR(64) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    target_url VARCHAR(500) NOT NULL,
    order_reference VARCHAR(40),
    payment_reference VARCHAR(40),
    http_status INTEGER NOT NULL,
    signature_valid BOOLEAN NOT NULL DEFAULT TRUE,
    request_payload TEXT,
    response_body TEXT,
    latency_ms BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Extend orders with optional external consumer & itemized multi-tax snapshot columns
ALTER TABLE orders ADD COLUMN external_client_id VARCHAR(64);
ALTER TABLE orders ADD COLUMN consumer_account_number VARCHAR(20);
ALTER TABLE orders ADD COLUMN discom_code VARCHAR(16);
ALTER TABLE orders ADD COLUMN meter_type VARCHAR(16);
ALTER TABLE orders ADD COLUMN tax_breakdown_json TEXT;

-- Seed internal catalog item for UPPCL electricity billing/recharge orders
INSERT INTO products (id, product_code, name, description, base_price, gst_percentage, active) VALUES
    ('22222222-2222-2222-2222-222222222299', 'PROD-UPPCL-UTILITY', 'UPPCL Electricity Bill / Smart Prepaid Recharge', 'Authoritative UPPCL DISCOM electricity bill payment or smart prepaid meter recharge.', 100.00, 0.00, FALSE);

-- Seed Configurable Multi-Tax Rules (Admin can toggle/edit/add any tax or levy at runtime)
INSERT INTO tax_configurations (id, tax_code, tax_name, applicable_scope, calculation_type, rate, active, description) VALUES
    ('44444444-4444-4444-4444-444444444401', 'ELECTRICITY_TARIFF_GST', 'GST on Electricity Supply (Exempt Default)', 'ALL_UTILITY', 'PERCENTAGE', 0.0000, TRUE, 'Electricity supply is GST-exempt (0%) by default in India; configurable if regulatory rules change.'),
    ('44444444-4444-4444-4444-444444444402', 'UP_ELECTRICITY_DUTY', 'UP State Electricity Duty', 'POSTPAID_BILL', 'PERCENTAGE', 5.0000, FALSE, 'Optional state electricity duty percentage applied to postpaid bills when activated by Administrator.'),
    ('44444444-4444-4444-4444-444444444403', 'GREEN_ENERGY_CESS', 'Green Energy & Renewable Cess', 'ALL_UTILITY', 'FLAT', 15.0000, FALSE, 'Optional flat INR levy supporting renewable grid integration; toggleable by Administrator.'),
    ('44444444-4444-4444-4444-444444444404', 'DIGITAL_CONVENIENCE_FEE', 'Payment Gateway Convenience Fee', 'ALL_UTILITY', 'FLAT', 10.0000, FALSE, 'Optional flat platform processing fee; toggleable by Administrator.'),
    ('44444444-4444-4444-4444-444444444405', 'GST_SERVICE_18', 'Standard Service GST (18%)', 'SERVICE_ORDER', 'PERCENTAGE', 18.0000, TRUE, 'Default 18% GST applied to enterprise catalog services.');

-- Seed External Partner Clients (Angular Portal, PHP Portal, Mobile App)
INSERT INTO integration_clients (id, client_id, client_name, client_type, webhook_secret, callback_url, allowed_origin, active) VALUES
    ('55555555-5555-5555-5555-555555555501', 'UPPCL-ANGULAR-PORTAL', 'UPPCL Angular 19 Consumer Portal', 'ANGULAR_BFF', 'DemoSecret_AngularPortal_HMAC_2026!', 'http://angular-portal:4200/angular-portal/bff/callback', 'https://localhost', TRUE),
    ('55555555-5555-5555-5555-555555555502', 'UPPCL-PHP-PORTAL', 'UPPCL PHP 8.3 BillPay Portal', 'PHP_SERVER', 'DemoSecret_PhpPortal_HMAC_2026!', 'http://php-portal:80/webhook-receiver.php', 'https://localhost', TRUE),
    ('55555555-5555-5555-5555-555555555503', 'UPPCL-MOBILE-APP', 'UPPCL Consumer Mobile App (Android/iOS)', 'MOBILE_BACKEND', 'DemoSecret_MobileApp_HMAC_2026!', '', 'https://localhost', TRUE);

CREATE INDEX idx_consumers_discom_type ON electricity_consumers(discom_code, meter_type);
CREATE INDEX idx_consumers_division ON electricity_consumers(division_name);
CREATE INDEX idx_consumers_account ON electricity_consumers(account_number);
CREATE INDEX idx_webhook_deliveries_created ON webhook_deliveries(created_at DESC);
CREATE INDEX idx_webhook_deliveries_client ON webhook_deliveries(client_id);
CREATE INDEX idx_tax_config_scope_active ON tax_configurations(applicable_scope, active);
