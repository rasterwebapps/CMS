-- V580: Late-Fee Penalty Collection Metadata, Rule Snapshot, and Dead Config Cleanup
-- 1. Extend penalties with TermBillingSchedule rule snapshot + payment tracking columns
ALTER TABLE penalties
    ADD COLUMN IF NOT EXISTS late_fee_type VARCHAR(10) NOT NULL DEFAULT 'PER_DAY',
    ADD COLUMN IF NOT EXISTS grace_days INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS effective_due_date DATE,
    ADD COLUMN IF NOT EXISTS paid_amount NUMERIC(12, 2),
    ADD COLUMN IF NOT EXISTS paid_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS payment_date DATE,
    ADD COLUMN IF NOT EXISTS payment_mode VARCHAR(30),
    ADD COLUMN IF NOT EXISTS transaction_reference VARCHAR(255),
    ADD COLUMN IF NOT EXISTS receipt_number VARCHAR(50),
    ADD COLUMN IF NOT EXISTS collected_by VARCHAR(255),
    ADD COLUMN IF NOT EXISTS payment_remarks TEXT;

UPDATE penalties
SET effective_due_date = penalty_start_date
WHERE effective_due_date IS NULL;

CREATE INDEX IF NOT EXISTS idx_penalties_receipt_number ON penalties (receipt_number);

-- 2. Remove unused dead config key; Academic Year -> Fee Billing Schedule is the sole master
DELETE FROM system_configurations WHERE config_key = 'penalty.daily_rate';
