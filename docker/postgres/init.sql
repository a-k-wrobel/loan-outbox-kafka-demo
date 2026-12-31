CREATE SCHEMA IF NOT EXISTS loan_schema;
CREATE SCHEMA IF NOT EXISTS core_schema;

-- =====================================================================
-- SERVICE 1: loan-service (loan_schema)
-- =====================================================================

-- Customer bank account
CREATE TABLE loan_schema.bank_account (
    id BIGSERIAL PRIMARY KEY,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    balance NUMERIC(15, 2) NOT NULL DEFAULT 0.00
);

-- Loan agreement (id = loan_id)
-- total_credit_limit is the original loan limit.
-- available_limit includes amounts reserved for pending disbursements.
-- total_credit_limit = available_limit + disbursed_amount.
CREATE TABLE loan_schema.loans (
    id BIGSERIAL PRIMARY KEY,
    bank_account_id BIGINT NOT NULL REFERENCES loan_schema.bank_account(id),
    total_credit_limit NUMERIC(15, 2) NOT NULL,
    available_limit NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    reserved_limit NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    disbursed_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00
);

-- Transactions linked directly to loan_id
CREATE TABLE loan_schema.transactions (
    id BIGSERIAL PRIMARY KEY,
    transaction_id VARCHAR(64) NOT NULL UNIQUE, -- Idempotency-Key
    loan_id BIGINT NOT NULL REFERENCES loan_schema.loans(id),
    amount NUMERIC(15, 2) NOT NULL,
    status VARCHAR(20) NOT NULL                 -- PENDING, CLOSED, FAILED, COMPENSATED
);

-- Saga failure audit log
CREATE TABLE loan_schema.transaction_failures (
    id BIGSERIAL PRIMARY KEY,
    transaction_id VARCHAR(64) NOT NULL REFERENCES loan_schema.transactions(transaction_id),
    reason TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE loan_schema.outbox_events (
    id UUID PRIMARY KEY,
    loan_id BIGINT NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NEW', -- NEW, PROCESSING, SENT, FAILED
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processing_started_at TIMESTAMP
);

CREATE INDEX idx_outbox_status_created ON loan_schema.outbox_events(status, created_at);
CREATE INDEX idx_outbox_processing_started
    ON loan_schema.outbox_events(processing_started_at)
    WHERE status = 'PROCESSING';

-- =====================================================================
-- SERVICE 2: core-banking-simulator (core_schema)
-- =====================================================================

CREATE TABLE core_schema.account_transfers (
    id BIGSERIAL PRIMARY KEY,
    transaction_id VARCHAR(64) NOT NULL UNIQUE, -- Prevents duplicate booking
    bank_account_id BIGINT NOT NULL,
    amount NUMERIC(15, 2) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO core_schema.account_transfers (transaction_id, bank_account_id, amount)
VALUES ('seed-transfer-001', 1, 50.00);

CREATE TABLE core_schema.outbox_events (
    id UUID PRIMARY KEY,
    loan_id BIGINT NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NEW', -- NEW, PROCESSING, SENT, FAILED
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processing_started_at TIMESTAMP
);

-- =====================================================================
-- SEED DATA
-- =====================================================================

-- 1. Customer bank accounts (IDs: 1, 2, 3)
INSERT INTO loan_schema.bank_account (first_name, last_name, balance) VALUES
    ('John', 'Smith', 5000.00),
    ('Emily', 'Johnson', 12500.50),
    ('Michael', 'Brown', 850.00);

-- 2. Loan agreements (IDs: 1, 2, 3, 4)
INSERT INTO loan_schema.loans (bank_account_id, total_credit_limit, available_limit, reserved_limit, disbursed_amount) VALUES
    -- Loan 1 (John Smith): total 1000.00 (ideal for concurrency tests 5x 300.00 & failure test 666.00)
    (1, 1000.00, 1000.00, 0.00, 0.00),
    -- Loan 2 (John Smith): total 7000.00, already disbursed 2000.00 (tests Kafka partitioning by loan_id)
    (1, 7000.00, 5000.00, 0.00, 2000.00),
    -- Loan 3 (Emily Johnson): total 25000.00 (high corporate credit limit)
    (2, 25000.00, 25000.00, 0.00, 0.00),
    -- Loan 4 (Michael Brown): total 1000.00, already disbursed 850.00 (quick insufficient funds test)
    (3, 1000.00, 150.00, 0.00, 850.00);
