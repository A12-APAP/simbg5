CREATE SEQUENCE claim_id_seq;
CREATE SEQUENCE claim_item_id_seq;

CREATE TABLE claim (
    id varchar(24) PRIMARY KEY,
    anggaran_id varchar(24) NOT NULL REFERENCES anggaran(id),
    claim_date date NOT NULL,
    total_claim bigint NOT NULL CHECK (total_claim >= 0),
    status varchar(16) NOT NULL CHECK (status IN ('DIAJUKAN', 'DISETUJUI', 'DITOLAK')),
    submitted_by varchar(64) NOT NULL,
    submitted_at timestamptz NOT NULL,
    approved_by varchar(64),
    approved_at timestamptz,
    rejected_reason varchar(255),
    rejection_count integer NOT NULL CHECK (rejection_count BETWEEN 0 AND 3),
    description varchar(255),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    UNIQUE (id, anggaran_id),
    CHECK ((status = 'DISETUJUI') = (approved_by IS NOT NULL AND approved_at IS NOT NULL)),
    CHECK (status <> 'DITOLAK' OR (rejection_count > 0 AND nullif(btrim(rejected_reason), '') IS NOT NULL))
);

ALTER TABLE budget_component ADD CONSTRAINT budget_component_id_parent_unique UNIQUE (id, anggaran_id);

CREATE TABLE claim_item (
    id varchar(24) PRIMARY KEY,
    claim_id varchar(24) NOT NULL,
    anggaran_id varchar(24) NOT NULL,
    budget_component_id varchar(24) NOT NULL,
    description varchar(255) NOT NULL CHECK (nullif(btrim(description), '') IS NOT NULL),
    quantity integer NOT NULL CHECK (quantity > 0),
    unit_price bigint NOT NULL CHECK (unit_price > 0),
    amount bigint NOT NULL CHECK (amount > 0 AND amount::numeric = quantity::numeric * unit_price),
    FOREIGN KEY (claim_id, anggaran_id) REFERENCES claim(id, anggaran_id),
    FOREIGN KEY (budget_component_id, anggaran_id) REFERENCES budget_component(id, anggaran_id)
);

CREATE TABLE claim_status_log (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    claim_id varchar(24) NOT NULL REFERENCES claim(id),
    status varchar(16) NOT NULL CHECK (status IN ('DIAJUKAN', 'DISETUJUI', 'DITOLAK')),
    actor_id varchar(64) NOT NULL,
    reason varchar(255),
    occurred_at timestamptz NOT NULL,
    CHECK (status <> 'DITOLAK' OR nullif(btrim(reason), '') IS NOT NULL)
);

CREATE INDEX claim_submitter_idx ON claim (submitted_by, created_at DESC, id DESC);
CREATE INDEX claim_item_claim_idx ON claim_item (claim_id);
CREATE INDEX claim_item_component_idx ON claim_item (budget_component_id);
CREATE INDEX claim_status_log_claim_idx ON claim_status_log (claim_id, id);
