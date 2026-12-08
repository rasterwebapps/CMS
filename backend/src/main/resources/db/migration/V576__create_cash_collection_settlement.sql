-- ============================================================================
-- V573: Cash & Cheque Collection Settlement, Student Cheque Clearance/Bounce,
--       Mid-Shift Drawer Handover, College Admin Overrides & RBAC Permissions
-- ============================================================================

-- 1. Seed Number Series Definitions (reuses existing ApplicationNumberSequenceService)
INSERT INTO number_series_definitions
    (series_code, series_name, scope_type, prefix, separator, sequence_padding, description)
VALUES
    (
        'CASH_SETTLEMENT_NUMBER',
        'Cash Settlement Batch Number',
        'CALENDAR_YEAR',
        'SET',
        '-',
        5,
        'Sequential number for Cash & Cheque Settlement Batches, e.g. SET-2026-00001.'
    ),
    (
        'BANK_DEPOSIT_NUMBER',
        'Bank Deposit Number',
        'CALENDAR_YEAR',
        'DEP',
        '-',
        5,
        'Sequential number for Phase 2 Bank Deposit records, e.g. DEP-2026-00001.'
    ),
    (
        'CASH_HANDOVER_NUMBER',
        'Cash Drawer Handover Number',
        'CALENDAR_YEAR',
        'HND',
        '-',
        5,
        'Sequential number for Mid-Shift Cashier-to-Cashier / Admin Drawer Handovers, e.g. HND-2026-00001.'
    )
ON CONFLICT (series_code) DO NOTHING;

-- 2. Seed System Configuration for College Admin Override Exposure Cap (default Rs. 50,000)
INSERT INTO system_configurations
    (config_key, config_value, description, data_type, category, is_editable, created_at, updated_at)
VALUES (
    'finance.settlement_override_max_amount',
    '50000',
    'Maximum unsettled physical cash/cheque exposure (INR) allowed for a College Admin 24-hour emergency collection override',
    'DECIMAL',
    'FINANCE',
    true,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
)
ON CONFLICT (config_key) DO NOTHING;

-- 3. Phase 2 Bank Deposits Master Table
CREATE TABLE IF NOT EXISTS cash_bank_deposits (
    id BIGSERIAL PRIMARY KEY,
    deposit_number VARCHAR(50) NOT NULL UNIQUE,
    bank_name VARCHAR(120) NOT NULL,
    bank_account_number VARCHAR(100) NOT NULL,
    deposit_date DATE NOT NULL,
    deposit_mode VARCHAR(40) NOT NULL DEFAULT 'BRANCH_COUNTER',
    challan_number VARCHAR(100) NOT NULL,
    utr_reference VARCHAR(120),
    total_cash_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    total_cheque_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    total_dd_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    total_amount NUMERIC(14, 2) NOT NULL,
    counterfoil_url VARCHAR(500),
    remarks TEXT,
    deposited_by_user_id BIGINT NOT NULL REFERENCES app_users(id),
    deposited_by_name VARCHAR(255) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_cash_bank_deposits_date ON cash_bank_deposits (deposit_date DESC);

-- 4. Mid-Shift Cashier Drawer Handovers Table
CREATE TABLE IF NOT EXISTS cash_drawer_handovers (
    id BIGSERIAL PRIMARY KEY,
    handover_number VARCHAR(50) NOT NULL UNIQUE,
    from_user_id BIGINT NOT NULL REFERENCES app_users(id),
    from_user_name VARCHAR(255) NOT NULL,
    to_user_id BIGINT NOT NULL REFERENCES app_users(id),
    to_user_name VARCHAR(255) NOT NULL,
    receipt_count INT NOT NULL DEFAULT 0,
    total_cash_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    total_cheque_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    total_dd_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    total_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    denomination_json TEXT,
    handover_reason TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_ACCEPTANCE',
    responded_at TIMESTAMP WITH TIME ZONE,
    response_remarks TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_handover_different_user CHECK (from_user_id <> to_user_id)
);

CREATE INDEX IF NOT EXISTS idx_cash_drawer_handovers_from ON cash_drawer_handovers (from_user_id, status);
CREATE INDEX IF NOT EXISTS idx_cash_drawer_handovers_to ON cash_drawer_handovers (to_user_id, status);

-- 5. Phase 1 Settlement Batches Table
CREATE TABLE IF NOT EXISTS cash_settlement_batches (
    id BIGSERIAL PRIMARY KEY,
    settlement_number VARCHAR(50) NOT NULL UNIQUE,
    collector_user_id BIGINT NOT NULL REFERENCES app_users(id),
    collector_name VARCHAR(255) NOT NULL,
    collection_location VARCHAR(100) NOT NULL DEFAULT 'FRONT_OFFICE',
    from_date DATE,
    to_date DATE,
    receipt_count INT NOT NULL DEFAULT 0,
    total_cash_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    total_cheque_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    total_dd_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    total_batch_amount NUMERIC(14, 2) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_HANDOVER',
    handover_mode VARCHAR(30) NOT NULL DEFAULT 'DIRECT_ACCOUNTS',
    pouch_seal_number VARCHAR(100),
    handover_otp VARCHAR(12),
    courier_user_id BIGINT REFERENCES app_users(id),
    courier_name VARCHAR(255),
    courier_role VARCHAR(40),
    courier_phone VARCHAR(30),
    courier_picked_up_at TIMESTAMP WITH TIME ZONE,
    verified_by_user_id BIGINT REFERENCES app_users(id),
    verified_by_name VARCHAR(255),
    verified_at TIMESTAMP WITH TIME ZONE,
    is_admin_direct_settlement BOOLEAN NOT NULL DEFAULT FALSE,
    verification_remarks TEXT,
    rejection_reason TEXT,
    bank_deposit_id BIGINT REFERENCES cash_bank_deposits(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_cash_settlement_batches_collector ON cash_settlement_batches (collector_user_id, status);
CREATE INDEX IF NOT EXISTS idx_cash_settlement_batches_status ON cash_settlement_batches (status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_cash_settlement_batches_deposit ON cash_settlement_batches (bank_deposit_id);

-- 6. Settlement Cash Denomination Breakdown Table
CREATE TABLE IF NOT EXISTS cash_settlement_denominations (
    id BIGSERIAL PRIMARY KEY,
    settlement_batch_id BIGINT NOT NULL REFERENCES cash_settlement_batches(id) ON DELETE CASCADE,
    stage VARCHAR(30) NOT NULL DEFAULT 'COLLECTOR_DECLARED',
    denomination_value INT NOT NULL,
    note_count INT NOT NULL DEFAULT 0,
    line_total NUMERIC(14, 2) NOT NULL DEFAULT 0.00
);

CREATE INDEX IF NOT EXISTS idx_cash_settlement_denoms_batch ON cash_settlement_denominations (settlement_batch_id, stage);

-- 7. Student Cheque / DD Instruments in Settlement Batches
CREATE TABLE IF NOT EXISTS cash_settlement_instruments (
    id BIGSERIAL PRIMARY KEY,
    settlement_batch_id BIGINT NOT NULL REFERENCES cash_settlement_batches(id) ON DELETE CASCADE,
    receipt_id BIGINT NOT NULL REFERENCES payment_receipts(id),
    receipt_number VARCHAR(50) NOT NULL,
    student_id BIGINT,
    student_name VARCHAR(255),
    roll_number VARCHAR(50),
    instrument_type VARCHAR(30) NOT NULL,
    instrument_number VARCHAR(100) NOT NULL,
    bank_name VARCHAR(120),
    branch_name VARCHAR(120),
    instrument_date DATE,
    drawer_name VARCHAR(255),
    amount NUMERIC(14, 2) NOT NULL,
    clearance_status VARCHAR(30) NOT NULL DEFAULT 'IN_SETTLEMENT',
    cleared_at TIMESTAMP WITH TIME ZONE,
    cleared_by_name VARCHAR(255),
    bank_value_date DATE,
    bounced_at TIMESTAMP WITH TIME ZONE,
    bounced_by_name VARCHAR(255),
    bounce_reason_code VARCHAR(50),
    bounce_remarks TEXT,
    bank_return_memo_ref VARCHAR(100),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_cash_settlement_inst_batch ON cash_settlement_instruments (settlement_batch_id);
CREATE INDEX IF NOT EXISTS idx_cash_settlement_inst_receipt ON cash_settlement_instruments (receipt_id);
CREATE INDEX IF NOT EXISTS idx_cash_settlement_inst_status ON cash_settlement_instruments (clearance_status);
CREATE INDEX IF NOT EXISTS idx_cash_settlement_inst_number ON cash_settlement_instruments (instrument_number);

-- 8. College Admin 24-Hour Emergency Overrides Table
CREATE TABLE IF NOT EXISTS settlement_admin_overrides (
    id BIGSERIAL PRIMARY KEY,
    collector_user_id BIGINT NOT NULL REFERENCES app_users(id),
    collector_name VARCHAR(255) NOT NULL,
    approved_by_user_id BIGINT NOT NULL REFERENCES app_users(id),
    approved_by_name VARCHAR(255) NOT NULL,
    unsettled_amount_at_grant NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    unsettled_receipt_count INT NOT NULL DEFAULT 0,
    reason_code VARCHAR(50) NOT NULL,
    reason_remarks TEXT NOT NULL,
    valid_from TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    valid_until TIMESTAMP WITH TIME ZONE NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_settlement_overrides_collector ON settlement_admin_overrides (collector_user_id, status, valid_until DESC);

-- 9. Extend payment_receipts with Custodian, Settlement & Cheque/DD Metadata
ALTER TABLE payment_receipts
    ADD COLUMN IF NOT EXISTS collected_by_user_id BIGINT REFERENCES app_users(id),
    ADD COLUMN IF NOT EXISTS current_custodian_user_id BIGINT REFERENCES app_users(id),
    ADD COLUMN IF NOT EXISTS current_custodian_name VARCHAR(100),
    ADD COLUMN IF NOT EXISTS last_handover_id BIGINT REFERENCES cash_drawer_handovers(id),
    ADD COLUMN IF NOT EXISTS settlement_status VARCHAR(30) NOT NULL DEFAULT 'NOT_APPLICABLE',
    ADD COLUMN IF NOT EXISTS settlement_batch_id BIGINT REFERENCES cash_settlement_batches(id),
    ADD COLUMN IF NOT EXISTS issued_under_override_id BIGINT REFERENCES settlement_admin_overrides(id),
    ADD COLUMN IF NOT EXISTS instrument_bank_name VARCHAR(120),
    ADD COLUMN IF NOT EXISTS instrument_branch VARCHAR(120),
    ADD COLUMN IF NOT EXISTS instrument_date DATE,
    ADD COLUMN IF NOT EXISTS drawer_name VARCHAR(255),
    ADD COLUMN IF NOT EXISTS instrument_status VARCHAR(30) NOT NULL DEFAULT 'NOT_APPLICABLE',
    ADD COLUMN IF NOT EXISTS cleared_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS bounced_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS bounce_reason VARCHAR(500),
    ADD COLUMN IF NOT EXISTS bank_return_memo_ref VARCHAR(100);

CREATE INDEX IF NOT EXISTS idx_payment_receipts_custodian_settlement
    ON payment_receipts (current_custodian_user_id, settlement_status, payment_date);
CREATE INDEX IF NOT EXISTS idx_payment_receipts_settlement_batch
    ON payment_receipts (settlement_batch_id);
CREATE INDEX IF NOT EXISTS idx_payment_receipts_instrument_status
    ON payment_receipts (instrument_status);

-- Backfill historical pre-migration physical receipts as SETTLED / CLEARED so existing cashiers are not retroactively blocked on go-live
UPDATE payment_receipts
   SET settlement_status = 'SETTLED'
 WHERE payment_mode IN ('CASH', 'CHEQUE', 'DEMAND_DRAFT')
   AND settlement_status = 'NOT_APPLICABLE';

UPDATE payment_receipts
   SET instrument_status = 'CLEARED'
 WHERE payment_mode IN ('CHEQUE', 'DEMAND_DRAFT')
   AND instrument_status = 'NOT_APPLICABLE';

-- Backfill collected_by_user_id & current_custodian_user_id from matching app_users where unambiguous
UPDATE payment_receipts pr
   SET collected_by_user_id = u.id,
       current_custodian_user_id = u.id,
       current_custodian_name = u.full_name
  FROM (
      SELECT MIN(id) AS id, LOWER(BTRIM(full_name)) AS norm_name, MAX(full_name) AS full_name
      FROM app_users
      WHERE full_name IS NOT NULL AND BTRIM(full_name) <> ''
      GROUP BY LOWER(BTRIM(full_name))
      HAVING COUNT(*) = 1
  ) u
 WHERE pr.collected_by_user_id IS NULL
   AND pr.collected_by IS NOT NULL
   AND LOWER(BTRIM(pr.collected_by)) = u.norm_name;

-- 10. Seed Cash Settlement RBAC Permissions & Role Mappings
INSERT INTO permissions (code, display_name, category, screen_label, tier, created_at) VALUES
    ('CASH_SETTLEMENT_VIEW',         'View Cash Settlements',             'FINANCE', 'Cash Settlements', 4, CURRENT_TIMESTAMP),
    ('CASH_SETTLEMENT_CREATE',       'Create Cash Settlement & Handover', 'FINANCE', 'Cash Settlements', 4, CURRENT_TIMESTAMP),
    ('CASH_SETTLEMENT_ACKNOWLEDGE',  'Acknowledge Cash Settlements',      'FINANCE', 'Cash Settlements', 4, CURRENT_TIMESTAMP),
    ('CASH_SETTLEMENT_BANK_DEPOSIT', 'Record Bank Deposits & Cheques',    'FINANCE', 'Cash Settlements', 4, CURRENT_TIMESTAMP),
    ('CASH_SETTLEMENT_OVERRIDE',     'Grant Settlement Admin Override',   'FINANCE', 'Cash Settlements', 4, CURRENT_TIMESTAMP)
ON CONFLICT (code) DO NOTHING;

-- Grant VIEW & CREATE to any role that already holds FEE_COLLECT
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT rp.role_id, new_p.id
FROM role_permissions rp
JOIN permissions old_p ON rp.permission_id = old_p.id AND old_p.code = 'FEE_COLLECT'
CROSS JOIN permissions new_p
WHERE new_p.code IN ('CASH_SETTLEMENT_VIEW', 'CASH_SETTLEMENT_CREATE')
ON CONFLICT DO NOTHING;

-- Grant VIEW, ACKNOWLEDGE & BANK_DEPOSIT to any role that already holds FEE_REFUND_APPROVE or STUDENT_FEE_MANAGE
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT rp.role_id, new_p.id
FROM role_permissions rp
JOIN permissions old_p ON rp.permission_id = old_p.id AND old_p.code IN ('FEE_REFUND_APPROVE', 'STUDENT_FEE_MANAGE')
CROSS JOIN permissions new_p
WHERE new_p.code IN ('CASH_SETTLEMENT_VIEW', 'CASH_SETTLEMENT_ACKNOWLEDGE', 'CASH_SETTLEMENT_BANK_DEPOSIT')
ON CONFLICT DO NOTHING;

-- Rule #4: Grant collegeadmin / COLLEGE_ADMIN full fallback financial & settlement permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT r.id, p.id
FROM app_roles r
CROSS JOIN permissions p
WHERE r.name IN ('collegeadmin', 'COLLEGE_ADMIN')
  AND p.code IN (
      'CASH_SETTLEMENT_VIEW', 'CASH_SETTLEMENT_CREATE', 'CASH_SETTLEMENT_ACKNOWLEDGE',
      'CASH_SETTLEMENT_BANK_DEPOSIT', 'CASH_SETTLEMENT_OVERRIDE',
      'FEE_COLLECT', 'FEE_FINALIZE', 'FEE_COLLECT_EXCESS', 'ENQUIRY_FEE_COLLECT_ADVANCE',
      'STUDENT_FEE_VIEW', 'STUDENT_FEE_MANAGE', 'STUDENT_FEE_EXPORT',
      'RECEIPT_VIEW', 'RECEIPT_EXPORT',
      'FEE_REFUND', 'FEE_REFUND_APPROVE', 'FEE_REFUND_EXPORT'
  )
ON CONFLICT DO NOTHING;

-- Mandatory DEV_ADMIN / SUPPORT_ADMIN catch-all sync
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT r.id, p.id
FROM app_roles r
CROSS JOIN permissions p
WHERE r.name IN ('DEV_ADMIN', 'SUPPORT_ADMIN')
ON CONFLICT DO NOTHING;
