-- ============================================================
-- V577 — Finance & Cash Settlement Permission Alignment
--
-- 1. Align screen_label for the 4 split Cash Settlement screens,
--    FINANCE_LEGACY_BACKFILL_RUN (Fee Explorer), and MY_WARD_FEE_PAY (Ward Fees).
-- 2. Harden tiers:
--    - CASH_SETTLEMENT_OVERRIDE -> Tier 3 (Hold Only: senior roles may hold,
--      only Support+ can delegate).
--    - FINANCE_LEGACY_BACKFILL_RUN -> Tier 2 (Support+ only) and revoke from
--      roles with hierarchy_level > 2.
-- 3. Revoke CASH_SETTLEMENT_VIEW from cashier-only roles (roles with
--    hierarchy_level > 2 that lack ACKNOWLEDGE/OVERRIDE) so adding VIEW to the
--    Verify Settlements nav gate does not expose all collectors' batches to
--    regular cashiers.
-- 4. Retire the 6 unused V242 Finance CRUD codes (STUDENT_FEE_CREATE/EDIT/DELETE,
--    COMMISSION_CREATE/EDIT/DELETE): Student Fees and Commissions are append-only
--    ledgers/workflows with zero CRUD endpoints (same pattern as V573/V574).
-- ============================================================

-- 1. Align screen_label values with current sidenav items
UPDATE permissions SET screen_label = 'My Cash Drawer'          WHERE code = 'CASH_SETTLEMENT_CREATE';
UPDATE permissions SET screen_label = 'Verify Settlements'      WHERE code IN ('CASH_SETTLEMENT_ACKNOWLEDGE', 'CASH_SETTLEMENT_VIEW');
UPDATE permissions SET screen_label = 'Bank Deposits & Cheques' WHERE code = 'CASH_SETTLEMENT_BANK_DEPOSIT';
UPDATE permissions SET screen_label = 'Settlement Overrides'    WHERE code = 'CASH_SETTLEMENT_OVERRIDE';
UPDATE permissions SET screen_label = 'Fee Explorer'            WHERE code = 'FINANCE_LEGACY_BACKFILL_RUN';
UPDATE permissions SET screen_label = 'Ward Fees'               WHERE code = 'MY_WARD_FEE_PAY';

-- 2. Tier hardening
UPDATE permissions SET tier = 3 WHERE code = 'CASH_SETTLEMENT_OVERRIDE';
UPDATE permissions SET tier = 2 WHERE code = 'FINANCE_LEGACY_BACKFILL_RUN';

-- Revoke FINANCE_LEGACY_BACKFILL_RUN from roles that no longer qualify for Tier 2 (hierarchy_level > 2)
DELETE FROM role_permissions rp
USING permissions p, app_roles r
WHERE rp.permission_id = p.id
  AND rp.role_id = r.id
  AND p.code = 'FINANCE_LEGACY_BACKFILL_RUN'
  AND r.hierarchy_level > 2;

-- 3. Revoke CASH_SETTLEMENT_VIEW from cashier-only roles (hierarchy_level > 2 without ACKNOWLEDGE or OVERRIDE)
DELETE FROM role_permissions rp
USING permissions p, app_roles r
WHERE rp.permission_id = p.id
  AND rp.role_id = r.id
  AND p.code = 'CASH_SETTLEMENT_VIEW'
  AND r.hierarchy_level > 2
  AND NOT EXISTS (
      SELECT 1
      FROM role_permissions rp2
      JOIN permissions p2 ON p2.id = rp2.permission_id
      WHERE rp2.role_id = rp.role_id
        AND p2.code IN ('CASH_SETTLEMENT_ACKNOWLEDGE', 'CASH_SETTLEMENT_OVERRIDE')
  );

-- 4. Retire the 6 unused Finance CRUD codes (V242 leftovers, zero backend/frontend enforcement)
DELETE FROM role_permissions
WHERE permission_id IN (
    SELECT id FROM permissions WHERE code IN (
        'STUDENT_FEE_CREATE', 'STUDENT_FEE_EDIT', 'STUDENT_FEE_DELETE',
        'COMMISSION_CREATE', 'COMMISSION_EDIT', 'COMMISSION_DELETE'
    )
);

DELETE FROM permissions
WHERE code IN (
    'STUDENT_FEE_CREATE', 'STUDENT_FEE_EDIT', 'STUDENT_FEE_DELETE',
    'COMMISSION_CREATE', 'COMMISSION_EDIT', 'COMMISSION_DELETE'
)
AND NOT EXISTS (
    SELECT 1 FROM approval_workflow_steps aws WHERE aws.permission_id = permissions.id
);
