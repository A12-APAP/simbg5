CREATE TABLE invoice_number_counter (
    invoice_year integer PRIMARY KEY CHECK (invoice_year BETWEEN 1 AND 9999),
    last_number integer NOT NULL CHECK (last_number BETWEEN 1 AND 9999)
);

CREATE TABLE payment_invoice (
    invoice_number varchar(17) PRIMARY KEY CHECK (invoice_number ~ '^INV-MBG-[0-9]{4}-[0-9]{4}$'),
    claim_id varchar(24) NOT NULL UNIQUE REFERENCES claim(id),
    invoice_date date NOT NULL,
    due_date date NOT NULL CHECK (due_date > invoice_date),
    total_amount bigint NOT NULL CHECK (total_amount > 0),
    created_at timestamptz NOT NULL,
    cancelled_at timestamptz,
    cancelled_by varchar(64),
    cancellation_reason varchar(255),
    CONSTRAINT invoice_cancellation_details CHECK (
        (cancelled_at IS NULL AND cancelled_by IS NULL AND cancellation_reason IS NULL)
        OR (cancelled_at IS NOT NULL AND cancelled_by IS NOT NULL
            AND nullif(btrim(cancellation_reason), '') IS NOT NULL)
    )
);

CREATE SEQUENCE invoice_payment_id_seq;

CREATE TABLE invoice_payment (
    id varchar(24) PRIMARY KEY,
    invoice_number varchar(17) NOT NULL REFERENCES payment_invoice(invoice_number),
    amount bigint NOT NULL CHECK (amount > 0),
    payment_date date NOT NULL,
    transaction_reference varchar(120) NOT NULL CHECK (nullif(btrim(transaction_reference), '') IS NOT NULL),
    recorded_by varchar(64) NOT NULL,
    recorded_at timestamptz NOT NULL,
    UNIQUE (invoice_number, transaction_reference)
);
