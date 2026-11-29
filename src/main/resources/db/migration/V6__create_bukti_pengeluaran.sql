CREATE SEQUENCE bukti_pengeluaran_id_seq;

CREATE TABLE bukti_pengeluaran (
    id varchar(24) PRIMARY KEY,
    claim_item_id varchar(24) NOT NULL REFERENCES claim_item(id) ON DELETE CASCADE,
    nama_file varchar(255) NOT NULL CHECK (nullif(btrim(nama_file), '') IS NOT NULL),
    file_url varchar(255) NOT NULL,
    tipe_file varchar(127) NOT NULL,
    uploaded_by varchar(64) NOT NULL,
    created_at timestamptz NOT NULL,
    content bytea NOT NULL CHECK (octet_length(content) > 0)
);

CREATE INDEX bukti_pengeluaran_claim_item_idx ON bukti_pengeluaran (claim_item_id, created_at, id);
