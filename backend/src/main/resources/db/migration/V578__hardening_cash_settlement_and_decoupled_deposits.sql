-- ============================================================================
-- V578: Cash Settlement Hardening, Decoupled Cash vs. Cheque Bank Deposits,
--       Optimistic Locking (@Version), Rejection Audit Snapshot & Override Revoke
-- ============================================================================

-- 1. RBAC & Segregation of Duties: Revoke CASH_SETTLEMENT_BANK_DEPOSIT from
--    cashier-only roles (hierarchy_level > 2 lacking ACKNOWLEDGE or OVERRIDE)
DELETE FROM role_permissions rp
USING permissions p, app_roles r
WHERE rp.permission_id = p.id
  AND rp.role_id = r.id
  AND p.code = 'CASH_SETTLEMENT_BANK_DEPOSIT'
  AND r.hierarchy_level > 2
  AND NOT EXISTS (
      SELECT 1
      FROM role_permissions rp2
      JOIN permissions p2 ON p2.id = rp2.permission_id
      WHERE rp2.role_id = rp.role_id
        AND p2.code IN ('CASH_SETTLEMENT_ACKNOWLEDGE', 'CASH_SETTLEMENT_OVERRIDE')
  );

-- 2. Decoupled Bank Deposits (Cash vs. Cheque/DD Instruments vs. Legacy Mixed)
ALTER TABLE cash_bank_deposits
    ADD COLUMN IF NOT EXISTS deposit_type VARCHAR(20) NOT NULL DEFAULT 'MIXED';

ALTER TABLE cash_settlement_instruments
    ADD COLUMN IF NOT EXISTS bank_deposit_id BIGINT REFERENCES cash_bank_deposits(id);

CREATE INDEX IF NOT EXISTS idx_cash_settlement_inst_deposit
    ON cash_settlement_instruments (bank_deposit_id);

-- Backfill bank_deposit_id on already-deposited/cleared/bounced instruments
UPDATE cash_settlement_instruments i
   SET bank_deposit_id = b.bank_deposit_id
  FROM cash_settlement_batches b
 WHERE i.settlement_batch_id = b.id
   AND i.bank_deposit_id IS NULL
   AND b.bank_deposit_id IS NOT NULL
   AND i.clearance_status IN ('BANK_DEPOSITED', 'CLEARED', 'BOUNCED');

-- 3. Rejected Batch Audit Snapshot (preserves itemized receipts on REJECTED batch slips)
ALTER TABLE cash_settlement_batches
    ADD COLUMN IF NOT EXISTS rejected_receipts_json TEXT;

-- 4. Override Revocation Audit Columns
ALTER TABLE settlement_admin_overrides
    ADD COLUMN IF NOT EXISTS revoked_by_name VARCHAR(255),
    ADD COLUMN IF NOT EXISTS revoked_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS revoke_reason TEXT;

-- 5. Optimistic Locking (@Version) on financial workflow tables
ALTER TABLE cash_settlement_batches
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE cash_settlement_instruments
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE cash_drawer_handovers
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE settlement_admin_overrides
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE fee_refunds
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
