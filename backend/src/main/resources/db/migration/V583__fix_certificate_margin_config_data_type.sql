-- V583: Fix invalid ConfigDataType 'NUMBER' inserted by V582 for college.certificate_preprinted_top_margin_mm
-- ConfigDataType enum only supports STRING, INTEGER, DECIMAL, BOOLEAN.
UPDATE system_configurations
SET data_type = 'INTEGER',
    updated_at = CURRENT_TIMESTAMP
WHERE config_key = 'college.certificate_preprinted_top_margin_mm'
  AND data_type = 'NUMBER';
