CREATE SEQUENCE budget_component_id_seq;

CREATE TABLE budget_component (
    id varchar(24) PRIMARY KEY,
    anggaran_id varchar(24) NOT NULL REFERENCES anggaran(id),
    material_id varchar(64) NOT NULL,
    component_name varchar(255) NOT NULL,
    allocated_amount bigint NOT NULL,
    max_rate bigint NOT NULL,
    rate_basis varchar(16) NOT NULL,
    description varchar(255),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT budget_component_allocation_positive CHECK (allocated_amount > 0),
    CONSTRAINT budget_component_rate_nonnegative CHECK (max_rate >= 0),
    CONSTRAINT budget_component_valid_basis CHECK (rate_basis IN ('PER_PORSI', 'PER_HARI', 'TOTAL'))
);

CREATE INDEX budget_component_anggaran_idx ON budget_component (anggaran_id);
