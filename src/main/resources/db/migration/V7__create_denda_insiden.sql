CREATE SEQUENCE denda_insiden_id_seq;

CREATE TABLE denda_insiden (
    id varchar(24) PRIMARY KEY,
    laporan_insiden_id varchar(64) NOT NULL,
    sekolah_id varchar(64) NOT NULL,
    jenis_denda varchar(127) NOT NULL CHECK (nullif(btrim(jenis_denda), '') IS NOT NULL),
    nominal numeric(19, 0) NOT NULL CHECK (nominal > 0),
    alasan text NOT NULL CHECK (nullif(btrim(alasan), '') IS NOT NULL),
    status varchar(64) NOT NULL CHECK (nullif(btrim(status), '') IS NOT NULL),
    ditetapkan_at timestamptz NOT NULL,
    ditetapkan_by varchar(64) NOT NULL CHECK (nullif(btrim(ditetapkan_by), '') IS NOT NULL),
    CONSTRAINT denda_insiden_laporan_insiden_uk UNIQUE (laporan_insiden_id)
);

CREATE INDEX denda_insiden_sekolah_tanggal_idx ON denda_insiden (sekolah_id, ditetapkan_at DESC, id DESC);
