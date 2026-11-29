CREATE SEQUENCE anggaran_id_seq;

CREATE TABLE anggaran (
    id varchar(24) PRIMARY KEY,
    sekolah_id varchar(64) NOT NULL,
    start_period date NOT NULL,
    end_period date NOT NULL,
    total_anggaran bigint NOT NULL,
    status varchar(16) NOT NULL,
    description varchar(255),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT anggaran_valid_period CHECK (end_period >= start_period),
    CONSTRAINT anggaran_total_positive CHECK (total_anggaran > 0),
    CONSTRAINT anggaran_valid_status CHECK (status IN ('AKTIF', 'NONAKTIF'))
);
