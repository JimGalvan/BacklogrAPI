ALTER TABLE sources ADD COLUMN index_failure_code VARCHAR(80);
ALTER TABLE sources ADD COLUMN index_failure_stage VARCHAR(80);
ALTER TABLE sources ADD COLUMN index_failure_message VARCHAR(500);
ALTER TABLE sources ADD COLUMN index_failure_can_retry BOOLEAN;
