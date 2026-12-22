-- V582: Transfer Certificate (TC) & Course Completion Certificate (CCC) module
-- Additive, zero-downtime migration:
--   1. Course certificate naming & optional duration override columns
--   2. Student leaving_date column (admission_date is never mutated)
--   3. Institution letterhead & certificate print mode branding keys
--   4. student_certificates register & certificate_approval_requests (2-step Maker-Checker)
--   5. Operation-wise CERTIFICATE_* permissions + COLLEGE_ADMIN + mandatory DEV_ADMIN/SUPPORT_ADMIN sync

-- =============================================================================
-- 1. Course certificate metadata
-- =============================================================================
ALTER TABLE courses
    ADD COLUMN IF NOT EXISTS certificate_full_name VARCHAR(200),
    ADD COLUMN IF NOT EXISTS certificate_short_name VARCHAR(100),
    ADD COLUMN IF NOT EXISTS certificate_code VARCHAR(30),
    ADD COLUMN IF NOT EXISTS certificate_duration_years INTEGER;

-- Seed sensible defaults for known B.Sc Nursing course if present and unset
UPDATE courses
SET certificate_full_name  = COALESCE(certificate_full_name, 'Bachelor of Science in Nursing'),
    certificate_short_name = COALESCE(certificate_short_name, 'B.Sc. Nursing'),
    certificate_code       = COALESCE(certificate_code, 'B.Sc.(N)')
WHERE code IN ('BSC-NURS-GEN', 'BSC_NURS', 'BSN')
  AND certificate_code IS NULL;

-- =============================================================================
-- 2. Student leaving_date (single source of truth shared across TC & CCC)
-- =============================================================================
ALTER TABLE students
    ADD COLUMN IF NOT EXISTS leaving_date DATE;

-- =============================================================================
-- 3. Institution letterhead & certificate print mode branding keys
-- =============================================================================
INSERT INTO system_configurations (config_key, config_value, description, data_type, category, is_editable, created_at, updated_at)
VALUES
    ('college.short_code', 'SKSCON',
     'Short institution code used as prefix in Transfer & Course Completion Certificate numbers',
     'STRING', 'BRANDING', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('college.govt_approval', 'Approved by Govt. Of Tamil Nadu G.O.(MS). No.584',
     'Government approval line printed on official certificate letterhead',
     'STRING', 'BRANDING', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('college.affiliating_university', 'The Tamil Nadu Dr. M.G.R. Medical University, Chennai.',
     'Affiliating university printed on certificate letterhead and Course Completion Certificate body',
     'STRING', 'BRANDING', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('college.recognition_details', E'Recognized by The Indian Nursing Council, New Delhi, &\nThe Tamil Nadu Nurses & Midwives Council, Chennai.',
     'Statutory council recognition lines printed on official certificate letterhead',
     'STRING', 'BRANDING', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('college.website', 'www.sksnursing.org',
     'Institution website URL printed on official certificate letterhead',
     'STRING', 'BRANDING', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('college.certificate_letterhead_mode', 'FULL_LETTERHEAD',
     'Certificate PDF header mode: FULL_LETTERHEAD or PRE_PRINTED_STATIONERY',
     'STRING', 'BRANDING', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('college.certificate_preprinted_top_margin_mm', '45',
     'Top whitespace margin in millimeters when certificate_letterhead_mode is PRE_PRINTED_STATIONERY',
     'NUMBER', 'BRANDING', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON CONFLICT (config_key) DO NOTHING;

-- =============================================================================
-- 4. Student Certificates Register & Maker-Checker Approval Requests
-- =============================================================================
CREATE TABLE IF NOT EXISTS student_certificates (
    id                          BIGSERIAL PRIMARY KEY,
    student_id                  BIGINT NOT NULL REFERENCES students(id),
    certificate_type            VARCHAR(40) NOT NULL,
    certificate_number          VARCHAR(100) NOT NULL,
    version                     INTEGER NOT NULL DEFAULT 1,
    status                      VARCHAR(20) NOT NULL DEFAULT 'ISSUED',
    previous_certificate_id     BIGINT REFERENCES student_certificates(id),

    course_start_date           DATE NOT NULL,
    course_start_date_source    VARCHAR(40),
    date_of_leaving             DATE NOT NULL,
    issue_date                  DATE NOT NULL,
    conduct_and_character       VARCHAR(30) NOT NULL,
    reason_for_leaving          VARCHAR(150),
    promotion_qualification     VARCHAR(150),

    storage_key                 VARCHAR(500) NOT NULL,
    snapshot_json               JSONB NOT NULL,

    date_overridden             BOOLEAN NOT NULL DEFAULT FALSE,
    date_override_reason        TEXT,
    date_overridden_by          VARCHAR(100),

    clearance_passed            BOOLEAN NOT NULL DEFAULT TRUE,
    clearance_summary_json      JSONB,
    clearance_override_reason   TEXT,
    clearance_requested_by      VARCHAR(100),
    clearance_approved_by       VARCHAR(100),

    reissue_reason              TEXT,
    reissue_requested_by        VARCHAR(100),
    reissue_approved_by         VARCHAR(100),
    approval_request_id         BIGINT,

    first_printed_by            VARCHAR(100),
    first_printed_at            TIMESTAMP WITH TIME ZONE,
    reprint_count               INTEGER NOT NULL DEFAULT 0,
    last_reprinted_by           VARCHAR(100),
    last_reprinted_at           TIMESTAMP WITH TIME ZONE,

    issued_by                   VARCHAR(100) NOT NULL,
    issued_at                   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    superseded_by               VARCHAR(100),
    superseded_at               TIMESTAMP WITH TIME ZONE,
    cancelled_by                VARCHAR(100),
    cancelled_at                TIMESTAMP WITH TIME ZONE,
    cancellation_reason         TEXT,

    created_at                  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Guarantees at most 1 active original TC and 1 active original CCC per student
CREATE UNIQUE INDEX IF NOT EXISTS uq_student_cert_active_type
    ON student_certificates (student_id, certificate_type)
    WHERE status = 'ISSUED';

-- Guarantees unique active certificate numbers across the college
CREATE UNIQUE INDEX IF NOT EXISTS uq_student_cert_active_number
    ON student_certificates (certificate_number)
    WHERE status = 'ISSUED';

CREATE INDEX IF NOT EXISTS idx_student_cert_student_type
    ON student_certificates (student_id, certificate_type, version DESC);

CREATE INDEX IF NOT EXISTS idx_student_cert_status_type
    ON student_certificates (status, certificate_type);

CREATE TABLE IF NOT EXISTS certificate_approval_requests (
    id                          BIGSERIAL PRIMARY KEY,
    request_type                VARCHAR(30) NOT NULL,
    status                      VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    student_id                  BIGINT NOT NULL REFERENCES students(id),
    certificate_type            VARCHAR(40) NOT NULL,
    target_certificate_id       BIGINT REFERENCES student_certificates(id),

    proposed_payload_json       JSONB NOT NULL,
    clearance_snapshot_json     JSONB,
    request_reason              TEXT NOT NULL,

    requested_by                VARCHAR(100) NOT NULL,
    requested_at                TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_by                 VARCHAR(100),
    reviewed_at                 TIMESTAMP WITH TIME ZONE,
    review_remarks              TEXT,
    resulting_certificate_id    BIGINT REFERENCES student_certificates(id),

    created_at                  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_cert_approval_pending
    ON certificate_approval_requests (student_id, certificate_type, request_type)
    WHERE status = 'PENDING';

CREATE INDEX IF NOT EXISTS idx_cert_approval_status
    ON certificate_approval_requests (status, requested_at DESC);

ALTER TABLE student_certificates
    ADD CONSTRAINT fk_student_cert_approval_req
    FOREIGN KEY (approval_request_id) REFERENCES certificate_approval_requests(id);

-- =============================================================================
-- 5. Operation-Wise Permissions (per CLAUDE.md mandatory pattern)
-- =============================================================================
INSERT INTO permissions (code, display_name, category, screen_label, tier, created_at) VALUES
    ('CERTIFICATE_VIEW',               'View Certificates Register & History',            'STUDENT_MGMT', 'Certificates', 3, CURRENT_TIMESTAMP),
    ('CERTIFICATE_ISSUE',              'Issue TC / CCC & Submit Approval Requests',       'STUDENT_MGMT', 'Certificates', 3, CURRENT_TIMESTAMP),
    ('CERTIFICATE_REPRINT',            'Reprint Archived TC / CCC (MinIO Copy)',          'STUDENT_MGMT', 'Certificates', 3, CURRENT_TIMESTAMP),
    ('CERTIFICATE_EXPORT',             'Export Certificates Register',                    'STUDENT_MGMT', 'Certificates', 3, CURRENT_TIMESTAMP),
    ('CERTIFICATE_DATE_OVERRIDE',      'Override Auto-Prefilled Certificate Dates',       'STUDENT_MGMT', 'Certificates', 4, CURRENT_TIMESTAMP),
    ('CERTIFICATE_CLEARANCE_OVERRIDE', 'Approve TC / CCC Release with Pending Dues',      'STUDENT_MGMT', 'Certificates', 4, CURRENT_TIMESTAMP),
    ('CERTIFICATE_REISSUE_APPROVE',    'Approve Edited Re-issue (Supersede & Version+1)', 'STUDENT_MGMT', 'Certificates', 4, CURRENT_TIMESTAMP),
    ('CERTIFICATE_CANCEL',             'Cancel Issued Certificate',                       'STUDENT_MGMT', 'Certificates', 4, CURRENT_TIMESTAMP)
ON CONFLICT (code) DO NOTHING;

-- Grant full certificate permissions to COLLEGE_ADMIN / collegeadmin
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT r.id, p.id
FROM app_roles r
CROSS JOIN permissions p
WHERE r.name IN ('collegeadmin', 'COLLEGE_ADMIN')
  AND p.code IN (
      'CERTIFICATE_VIEW', 'CERTIFICATE_ISSUE', 'CERTIFICATE_REPRINT', 'CERTIFICATE_EXPORT',
      'CERTIFICATE_DATE_OVERRIDE', 'CERTIFICATE_CLEARANCE_OVERRIDE',
      'CERTIFICATE_REISSUE_APPROVE', 'CERTIFICATE_CANCEL'
  )
ON CONFLICT DO NOTHING;

-- Mandatory DEV_ADMIN / SUPPORT_ADMIN catch-all sync
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT r.id, p.id
FROM app_roles r
CROSS JOIN permissions p
WHERE r.name IN ('DEV_ADMIN', 'SUPPORT_ADMIN')
ON CONFLICT DO NOTHING;
