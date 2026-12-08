-- ============================================================================
-- V581: Miscellaneous / Non-Fee Cash Collections & Unified EOD Settlement
--
-- Supports:
--   1. Individual Student, Whole Class (Bulk Checklist or Lump-Sum),
--      Individual Faculty, Faculty Group (Bulk Checklist or Lump-Sum),
--      and Waste / Surplus Item Sales (no Inventory asset tagging).
--   2. Two-stage Save (DRAFT) -> Edit (Before Confirm) -> Confirm lifecycle.
--   3. Confirmed CASH entries feed into unified EOD Cash Settlement drawer,
--      handover, batch, Accounts verification, and Phase 2 bank deposits.
--   4. Unconfirmed DRAFT entries trigger the Unconfirmed Guard (Option B).
--   5. Tier-3 Admin-only pre-settlement soft-void with full audit trail.
--   6. Granular Permission Tier alignment under FINANCE -> Misc Cash Collections.
-- ============================================================================

-- 1. Seed Number Series Definition (MSC-YYYY-NNNNN)
INSERT INTO number_series_definitions
    (series_code, series_name, scope_type, prefix, separator, sequence_padding, description)
VALUES (
    'MISC_COLLECTION_NUMBER',
    'Miscellaneous Cash Collection Reference Number',
    'CALENDAR_YEAR',
    'MSC',
    '-',
    5,
    'Internal sequential tracking reference for non-fee miscellaneous collections, e.g. MSC-2026-00001 (not a fee receipt).'
)
ON CONFLICT (series_code) DO NOTHING;

-- 2. Configurable Collection Categories
CREATE TABLE IF NOT EXISTS misc_collection_categories (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(60) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(500),
    applicable_source VARCHAR(20) NOT NULL DEFAULT 'ALL',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    display_order INT NOT NULL DEFAULT 100,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_misc_cat_source CHECK (applicable_source IN ('ALL', 'STUDENT', 'FACULTY', 'SALE'))
);

INSERT INTO misc_collection_categories (code, name, description, applicable_source, active, display_order) VALUES
    ('STUDENT_EVENT',         'Student Event / Excursion',         'Educational tours, industrial visits, cultural or club events collected from students', 'STUDENT', TRUE, 10),
    ('STUDENT_FINE',          'Student Fine / Lab Breakage',       'Lab breakage charges, discipline fines, or excess non-fee student charges',          'STUDENT', TRUE, 20),
    ('ID_CARD_DOCUMENT',      'ID Card / Document Re-issue',       'Duplicate ID card, bonafide, or document handling charges',                          'STUDENT', TRUE, 30),
    ('UNIFORM_KIT',           'Uniform / Kit / Record Book',       'Lab coat, record notebook, uniform, or clinical kit collections',                    'STUDENT', TRUE, 40),
    ('FACULTY_CONTRIBUTION',  'Faculty Event / Welfare',           'Faculty welfare fund, staff event, or group contributions',                          'FACULTY', TRUE, 50),
    ('FACULTY_MISC',          'Faculty Miscellaneous',             'Other non-fee collections from individual or grouped faculty',                       'FACULTY', TRUE, 60),
    ('WASTE_SELLING',         'Waste Selling',                     'General college waste, scrap, or surplus item sales',                                'SALE',    TRUE, 70),
    ('EWASTE_SALE',           'E-Waste Selling',                   'Disposed electronics, cables, batteries, and IT e-waste sales',                      'SALE',    TRUE, 80),
    ('LIBRARY_WASTE',         'Library Waste Selling',             'Old newspapers, damaged books, and library paper waste sales',                     'SALE',    TRUE, 90),
    ('LAB_WASTE',             'Lab Waste Selling',                 'Condemned lab equipment, glassware, and non-hazardous lab scrap sales',              'SALE',    TRUE, 100),
    ('OTHERS',                'Others',                            'Any other miscellaneous non-fee collection',                                         'ALL',     TRUE, 999)
ON CONFLICT (code) DO NOTHING;

-- 3. Miscellaneous Cash Collections Master Table
CREATE TABLE IF NOT EXISTS misc_cash_collections (
    id BIGSERIAL PRIMARY KEY,
    reference_number VARCHAR(50) NOT NULL UNIQUE,
    category_id BIGINT NOT NULL REFERENCES misc_collection_categories(id),
    source_type VARCHAR(30) NOT NULL,
    entry_mode VARCHAR(30) NOT NULL DEFAULT 'SINGLE',

    -- Two-stage workflow: DRAFT -> CONFIRMED (or VOIDED pre-settlement by Admin)
    entry_status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    confirmed_by_user_id BIGINT REFERENCES app_users(id),
    confirmed_by_name VARCHAR(255),
    confirmed_at TIMESTAMP WITH TIME ZONE,

    -- Payer / Scope snapshots (nullable depending on source_type)
    student_id BIGINT REFERENCES students(id),
    program_id BIGINT REFERENCES programs(id),
    program_name VARCHAR(255),
    semester INT,
    cohort_id BIGINT REFERENCES cohorts(id),

    faculty_id BIGINT REFERENCES faculty(id),
    speciality_id BIGINT REFERENCES specialities(id),
    speciality_name VARCHAR(255),

    payer_name VARCHAR(255) NOT NULL,
    payer_identifier VARCHAR(80),

    -- Waste / Extra Item Sale fields (no Inventory asset tagging required)
    item_description VARCHAR(500),
    item_quantity NUMERIC(12, 2),
    item_unit VARCHAR(30),
    buyer_name VARCHAR(255),
    buyer_phone VARCHAR(30),

    -- Financial & Payment details
    member_count INT NOT NULL DEFAULT 1,
    total_amount NUMERIC(14, 2) NOT NULL,
    original_amount NUMERIC(14, 2) NOT NULL,
    payment_date DATE NOT NULL,
    payment_mode VARCHAR(30) NOT NULL,
    original_payment_mode VARCHAR(30) NOT NULL,
    transaction_reference VARCHAR(255),
    remarks TEXT,

    -- Dual-Custody & Unified EOD Settlement columns (mirrors payment_receipts)
    collected_by_user_id BIGINT NOT NULL REFERENCES app_users(id),
    collected_by_name VARCHAR(255) NOT NULL,
    current_custodian_user_id BIGINT NOT NULL REFERENCES app_users(id),
    current_custodian_name VARCHAR(255) NOT NULL,
    last_handover_id BIGINT REFERENCES cash_drawer_handovers(id),
    settlement_status VARCHAR(30) NOT NULL DEFAULT 'NOT_CONFIRMED',
    settlement_batch_id BIGINT REFERENCES cash_settlement_batches(id),
    issued_under_override_id BIGINT REFERENCES settlement_admin_overrides(id),

    -- Pre-confirm Edit & Admin Void Audit columns
    edit_count INT NOT NULL DEFAULT 0,
    amount_or_mode_edited BOOLEAN NOT NULL DEFAULT FALSE,
    last_edited_by_user_id BIGINT REFERENCES app_users(id),
    last_edited_by_name VARCHAR(255),
    last_edited_at TIMESTAMP WITH TIME ZONE,

    voided_by_user_id BIGINT REFERENCES app_users(id),
    voided_by_name VARCHAR(255),
    voided_at TIMESTAMP WITH TIME ZONE,
    void_reason TEXT,

    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_misc_total_positive CHECK (total_amount > 0),
    CONSTRAINT chk_misc_member_count CHECK (member_count >= 1),
    CONSTRAINT chk_misc_entry_status CHECK (entry_status IN ('DRAFT', 'CONFIRMED', 'VOIDED')),
    CONSTRAINT chk_misc_payment_mode CHECK (payment_mode IN ('CASH', 'UPI', 'BANK_TRANSFER')),
    CONSTRAINT chk_misc_source_type CHECK (source_type IN (
        'INDIVIDUAL_STUDENT', 'STUDENT_CLASS', 'INDIVIDUAL_FACULTY', 'FACULTY_GROUP', 'WASTE_OR_ITEM_SALE'
    )),
    CONSTRAINT chk_misc_entry_mode CHECK (entry_mode IN ('SINGLE', 'BULK_MEMBER_LIST', 'LUMP_SUM'))
);

CREATE INDEX IF NOT EXISTS idx_misc_cash_custodian_settlement
    ON misc_cash_collections (current_custodian_user_id, settlement_status, payment_date);
CREATE INDEX IF NOT EXISTS idx_misc_cash_collector_draft
    ON misc_cash_collections (collected_by_user_id, entry_status, payment_date);
CREATE INDEX IF NOT EXISTS idx_misc_cash_settlement_batch
    ON misc_cash_collections (settlement_batch_id);
CREATE INDEX IF NOT EXISTS idx_misc_cash_last_handover
    ON misc_cash_collections (last_handover_id);
CREATE INDEX IF NOT EXISTS idx_misc_cash_payment_date
    ON misc_cash_collections (payment_date DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_misc_cash_category
    ON misc_cash_collections (category_id);

-- 4. Bulk Per-Member Checklist Lines (for STUDENT_CLASS / FACULTY_GROUP BULK_MEMBER_LIST)
CREATE TABLE IF NOT EXISTS misc_cash_collection_members (
    id BIGSERIAL PRIMARY KEY,
    collection_id BIGINT NOT NULL REFERENCES misc_cash_collections(id) ON DELETE CASCADE,
    member_type VARCHAR(20) NOT NULL,
    member_id BIGINT NOT NULL,
    member_name VARCHAR(255) NOT NULL,
    member_identifier VARCHAR(80),
    amount NUMERIC(12, 2) NOT NULL,
    remarks VARCHAR(255),
    CONSTRAINT chk_misc_member_type CHECK (member_type IN ('STUDENT', 'FACULTY')),
    CONSTRAINT chk_misc_member_amount_positive CHECK (amount > 0)
);

CREATE INDEX IF NOT EXISTS idx_misc_members_collection ON misc_cash_collection_members (collection_id);
CREATE INDEX IF NOT EXISTS idx_misc_members_lookup ON misc_cash_collection_members (member_type, member_id);

-- 5. Seed Permission Tier-Aligned RBAC Permissions (FINANCE -> Misc Cash Collections)
--    Tier 4: Standard Delegable (View-Only, Create Draft, Edit Draft, Confirm, Export)
--    Tier 3: Hold Only (Senior / Admin — Pre-Settlement Void & Category Management)
INSERT INTO permissions (code, display_name, category, screen_label, tier, created_at) VALUES
    ('MISC_COLLECTION_VIEW',            'View Misc Cash Collections (Read-Only)',        'FINANCE', 'Misc Cash Collections', 4, CURRENT_TIMESTAMP),
    ('MISC_COLLECTION_CREATE',          'Save Draft Misc Cash Collection',               'FINANCE', 'Misc Cash Collections', 4, CURRENT_TIMESTAMP),
    ('MISC_COLLECTION_EDIT',            'Edit Draft Misc Cash Collection',               'FINANCE', 'Misc Cash Collections', 4, CURRENT_TIMESTAMP),
    ('MISC_COLLECTION_CONFIRM',         'Confirm Misc Cash Collection to Drawer',        'FINANCE', 'Misc Cash Collections', 4, CURRENT_TIMESTAMP),
    ('MISC_COLLECTION_EXPORT',          'Export Misc Cash Collections (CSV)',            'FINANCE', 'Misc Cash Collections', 4, CURRENT_TIMESTAMP),
    ('MISC_COLLECTION_VOID',            'Void Pre-Settlement Misc Cash Collection',      'FINANCE', 'Misc Cash Collections', 3, CURRENT_TIMESTAMP),
    ('MISC_COLLECTION_CATEGORY_MANAGE', 'Manage Misc Collection Categories',             'FINANCE', 'Misc Cash Collections', 3, CURRENT_TIMESTAMP)
ON CONFLICT (code) DO NOTHING;

-- Grant VIEW, CREATE, EDIT, CONFIRM, EXPORT to roles that already hold FEE_COLLECT
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT rp.role_id, new_p.id
FROM role_permissions rp
JOIN permissions old_p ON rp.permission_id = old_p.id AND old_p.code = 'FEE_COLLECT'
CROSS JOIN permissions new_p
WHERE new_p.code IN (
    'MISC_COLLECTION_VIEW', 'MISC_COLLECTION_CREATE', 'MISC_COLLECTION_EDIT',
    'MISC_COLLECTION_CONFIRM', 'MISC_COLLECTION_EXPORT'
)
ON CONFLICT DO NOTHING;

-- Grant VIEW & EXPORT to Accounts / Senior Finance roles holding FEE_REFUND_APPROVE, STUDENT_FEE_MANAGE, or CASH_SETTLEMENT_ACKNOWLEDGE
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT rp.role_id, new_p.id
FROM role_permissions rp
JOIN permissions old_p ON rp.permission_id = old_p.id
  AND old_p.code IN ('FEE_REFUND_APPROVE', 'STUDENT_FEE_MANAGE', 'CASH_SETTLEMENT_ACKNOWLEDGE')
CROSS JOIN permissions new_p
WHERE new_p.code IN ('MISC_COLLECTION_VIEW', 'MISC_COLLECTION_EXPORT')
ON CONFLICT DO NOTHING;

-- Grant collegeadmin / COLLEGE_ADMIN all 7 MISC_COLLECTION_* permissions (including Tier 3 VOID & CATEGORY_MANAGE)
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT r.id, p.id
FROM app_roles r
CROSS JOIN permissions p
WHERE r.name IN ('collegeadmin', 'COLLEGE_ADMIN')
  AND p.code IN (
      'MISC_COLLECTION_VIEW', 'MISC_COLLECTION_CREATE', 'MISC_COLLECTION_EDIT',
      'MISC_COLLECTION_CONFIRM', 'MISC_COLLECTION_EXPORT',
      'MISC_COLLECTION_VOID', 'MISC_COLLECTION_CATEGORY_MANAGE'
  )
ON CONFLICT DO NOTHING;

-- Mandatory DEV_ADMIN / SUPPORT_ADMIN catch-all sync
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT r.id, p.id
FROM app_roles r
CROSS JOIN permissions p
WHERE r.name IN ('DEV_ADMIN', 'SUPPORT_ADMIN')
ON CONFLICT DO NOTHING;
