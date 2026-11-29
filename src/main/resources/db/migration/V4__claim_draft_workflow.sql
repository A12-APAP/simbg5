ALTER TABLE claim
    ALTER COLUMN submitted_at DROP NOT NULL,
    DROP CONSTRAINT claim_status_check,
    ADD CONSTRAINT claim_status_check CHECK (
        status IN ('DRAFT', 'DIAJUKAN', 'DIVERIFIKASI', 'DISETUJUI', 'DITOLAK', 'DIBATALKAN')
    ),
    ADD CONSTRAINT claim_submitted_at_check CHECK (
        status IN ('DRAFT', 'DIBATALKAN') OR submitted_at IS NOT NULL
    );

ALTER TABLE claim_status_log
    DROP CONSTRAINT claim_status_log_status_check,
    ADD CONSTRAINT claim_status_log_status_check CHECK (
        status IN ('DRAFT', 'DIAJUKAN', 'DIVERIFIKASI', 'DISETUJUI', 'DITOLAK', 'DIBATALKAN')
    );
