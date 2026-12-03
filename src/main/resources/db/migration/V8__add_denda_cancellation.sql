ALTER TABLE denda_insiden
    ADD COLUMN cancelled_at timestamptz,
    ADD COLUMN cancelled_by varchar(64),
    ADD COLUMN cancellation_reason text,
    ADD CONSTRAINT denda_cancellation_audit CHECK (
        (status <> 'DIBATALKAN' AND cancelled_at IS NULL AND cancelled_by IS NULL AND cancellation_reason IS NULL)
        OR (status = 'DIBATALKAN' AND cancelled_at IS NOT NULL
            AND nullif(btrim(cancelled_by), '') IS NOT NULL
            AND nullif(btrim(cancellation_reason), '') IS NOT NULL)
    ) NOT VALID;
