-- ============================================================================
-- V579: Decouple Negotiable Instruments (Cheque / Demand Draft) from
--       Fee Realization & Official Receipt Generation (Deferred Realization),
--       plus Audited Late-Fee Penalty Waiver Support
-- ============================================================================

-- 1. Seed Instrument Acknowledgment Number Series (ACK-YYYY-NNNNN)
INSERT INTO number_series_definitions
    (series_code, series_name, scope_type, prefix, separator, sequence_padding, description)
VALUES
    (
        'INSTRUMENT_ACK_NUMBER',
        'Instrument Acknowledgment Number',
        'CALENDAR_YEAR',
        'ACK',
        '-',
        5,
        'Sequential provisional acknowledgment slip number for Cheque/DD submissions prior to bank realization, e.g. ACK-2026-00001.'
    )
ON CONFLICT (series_code) DO NOTHING;

-- 2. Create First-Class payment_instruments Table
CREATE TABLE IF NOT EXISTS payment_instruments (
    id                          BIGSERIAL PRIMARY KEY,
    acknowledgment_number       VARCHAR(50) NOT NULL UNIQUE,
    payer_type                  VARCHAR(10) NOT NULL DEFAULT 'STUDENT'
                                CHECK (payer_type IN ('STUDENT')),
    student_id                  BIGINT NOT NULL REFERENCES students(id),
    student_name                VARCHAR(255) NOT NULL,
    roll_number                 VARCHAR(50),
    admission_number            VARCHAR(20),
    program_name                VARCHAR(255),

    -- Instrument metadata
    instrument_type             VARCHAR(30) NOT NULL
                                CHECK (instrument_type IN ('CHEQUE', 'DEMAND_DRAFT')),
    instrument_number           VARCHAR(100) NOT NULL,
    bank_name                   VARCHAR(120) NOT NULL,
    branch_name                 VARCHAR(120),
    instrument_date             DATE NOT NULL,
    drawer_name                 VARCHAR(255) NOT NULL,
    amount                      NUMERIC(14, 2) NOT NULL CHECK (amount > 0),

    -- Collection intent preserved for atomic realization on bank clearance
    collection_type             VARCHAR(20) NOT NULL DEFAULT 'STANDARD'
                                CHECK (collection_type IN ('STANDARD', 'ADVANCE')),
    allow_excess                BOOLEAN NOT NULL DEFAULT FALSE,
    submitted_date              DATE NOT NULL,
    remarks                     TEXT,
    fee_category                VARCHAR(30),

    -- Physical custody & settlement tracking
    collected_by_user_id        BIGINT REFERENCES app_users(id),
    collected_by_name           VARCHAR(255),
    current_custodian_user_id   BIGINT REFERENCES app_users(id),
    current_custodian_name      VARCHAR(255),
    last_handover_id            BIGINT REFERENCES cash_drawer_handovers(id),
    settlement_batch_id         BIGINT REFERENCES cash_settlement_batches(id),
    issued_under_override_id    BIGINT REFERENCES settlement_admin_overrides(id),
    bank_deposit_id             BIGINT REFERENCES cash_bank_deposits(id),

    -- Lifecycle state machine
    status                      VARCHAR(30) NOT NULL DEFAULT 'RECEIVED'
                                CHECK (status IN (
                                    'RECEIVED', 'PENDING_PEER_HANDOVER',
                                    'IN_SETTLEMENT', 'IN_TRANSIT', 'ACKNOWLEDGED',
                                    'BANK_DEPOSITED', 'CLEARED', 'BOUNCED',
                                    'CANCELLED_RETURNED'
                                )),

    -- Realization link (NULL until bank CLEARED)
    receipt_id                  BIGINT REFERENCES payment_receipts(id),
    receipt_number              VARCHAR(50),
    cleared_at                  TIMESTAMPTZ,
    cleared_by_user_id          BIGINT REFERENCES app_users(id),
    cleared_by_name             VARCHAR(255),
    bank_value_date             DATE,
    clearance_remarks           TEXT,

    -- Dishonour / pre-deposit cancellation metadata
    bounced_at                  TIMESTAMPTZ,
    bounced_by_user_id          BIGINT REFERENCES app_users(id),
    bounced_by_name             VARCHAR(255),
    bounce_reason_code          VARCHAR(50),
    bounce_remarks              TEXT,
    bank_return_memo_ref        VARCHAR(100),
    cancelled_at                TIMESTAMPTZ,
    cancelled_by_name           VARCHAR(255),
    cancellation_reason         TEXT,

    version                     BIGINT NOT NULL DEFAULT 0,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_pi_student_status
    ON payment_instruments (student_id, status);
CREATE INDEX IF NOT EXISTS idx_pi_custodian_status
    ON payment_instruments (current_custodian_user_id, status);
CREATE INDEX IF NOT EXISTS idx_pi_batch
    ON payment_instruments (settlement_batch_id);
CREATE INDEX IF NOT EXISTS idx_pi_deposit
    ON payment_instruments (bank_deposit_id);
CREATE INDEX IF NOT EXISTS idx_pi_number
    ON payment_instruments (instrument_number);
CREATE INDEX IF NOT EXISTS idx_pi_status_created
    ON payment_instruments (status, created_at DESC);

-- Prevent duplicate active cheque/DD entry; allows re-entry after BOUNCED or CANCELLED_RETURNED
CREATE UNIQUE INDEX IF NOT EXISTS uq_pi_active_instrument
    ON payment_instruments (LOWER(TRIM(instrument_number)), LOWER(TRIM(bank_name)), amount)
    WHERE status NOT IN ('BOUNCED', 'CANCELLED_RETURNED');

-- 3. Link payment_receipts to payment_instruments (for cleared instrument traceability)
ALTER TABLE payment_receipts
    ADD COLUMN IF NOT EXISTS payment_instrument_id BIGINT REFERENCES payment_instruments(id);

CREATE INDEX IF NOT EXISTS idx_payment_receipts_instrument_id
    ON payment_receipts (payment_instrument_id);

-- 4. Track physical instrument count on mid-shift drawer handovers
ALTER TABLE cash_drawer_handovers
    ADD COLUMN IF NOT EXISTS instrument_count INT NOT NULL DEFAULT 0;

-- 5. Add audited late-fee penalty waiver columns on penalties
ALTER TABLE penalties
    ADD COLUMN IF NOT EXISTS is_waived BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS waived_amount NUMERIC(12, 2),
    ADD COLUMN IF NOT EXISTS waived_by VARCHAR(255),
    ADD COLUMN IF NOT EXISTS waived_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS waive_reason TEXT;

-- 6. Seed FEE_PENALTY_WAIVE RBAC Permission
INSERT INTO permissions (code, display_name, category, screen_label, tier, created_at)
VALUES (
    'FEE_PENALTY_WAIVE',
    'Waive Late Fee Penalty',
    'FINANCE',
    'Fee Explorer',
    4,
    CURRENT_TIMESTAMP
)
ON CONFLICT (code) DO NOTHING;

-- Grant FEE_PENALTY_WAIVE to roles holding FEE_REFUND_APPROVE or STUDENT_FEE_MANAGE
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT rp.role_id, new_p.id
FROM role_permissions rp
JOIN permissions old_p ON rp.permission_id = old_p.id AND old_p.code IN ('FEE_REFUND_APPROVE', 'STUDENT_FEE_MANAGE')
CROSS JOIN permissions new_p
WHERE new_p.code = 'FEE_PENALTY_WAIVE'
ON CONFLICT DO NOTHING;

-- Grant FEE_PENALTY_WAIVE to collegeadmin / COLLEGE_ADMIN / DEV_ADMIN / SUPPORT_ADMIN
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT r.id, p.id
FROM app_roles r
CROSS JOIN permissions p
WHERE r.name IN ('collegeadmin', 'COLLEGE_ADMIN', 'DEV_ADMIN', 'SUPPORT_ADMIN')
  AND p.code = 'FEE_PENALTY_WAIVE'
ON CONFLICT DO NOTHING;
