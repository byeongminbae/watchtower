ALTER TABLE tower
    ADD COLUMN job_timeout_at timestamp(6) without time zone;

UPDATE tower
SET job_timeout_at = updated_at + interval '10 minutes'
WHERE status = 'RUNNING';
