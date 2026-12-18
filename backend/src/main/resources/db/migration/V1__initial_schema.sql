CREATE TABLE app_user (
    id UUID PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('ADMIN', 'MANAGER')),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE product (
    id UUID PRIMARY KEY,
    sku VARCHAR(80) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    category VARCHAR(120) NOT NULL,
    unit VARCHAR(20) NOT NULL CHECK (unit IN ('PIECE', 'METRE')),
    specification TEXT NOT NULL DEFAULT '',
    minimum_quantity NUMERIC(14, 3) NOT NULL DEFAULT 0 CHECK (minimum_quantity >= 0),
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE location (
    id UUID PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_location_active_name ON location (lower(name)) WHERE active;

CREATE TABLE stock_document (
    id UUID PRIMARY KEY,
    document_type VARCHAR(20) NOT NULL CHECK (document_type IN ('RECEIPT', 'ISSUE', 'TRANSFER', 'ADJUSTMENT')),
    status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'POSTED')),
    source_location_id UUID REFERENCES location(id),
    destination_location_id UUID REFERENCES location(id),
    cancels_id UUID REFERENCES stock_document(id),
    reason TEXT,
    created_by UUID NOT NULL REFERENCES app_user(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    posted_by UUID REFERENCES app_user(id),
    posted_at TIMESTAMPTZ,
    CHECK (source_location_id IS NULL OR destination_location_id IS NULL OR source_location_id <> destination_location_id)
);

CREATE TABLE stock_document_line (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES stock_document(id) ON DELETE CASCADE,
    product_id UUID NOT NULL REFERENCES product(id),
    quantity NUMERIC(14, 3) NOT NULL CHECK (quantity <> 0)
);
CREATE INDEX ix_stock_document_line_product ON stock_document_line(product_id);

CREATE TABLE stock_balance (
    product_id UUID NOT NULL REFERENCES product(id),
    location_id UUID NOT NULL REFERENCES location(id),
    quantity NUMERIC(14, 3) NOT NULL DEFAULT 0 CHECK (quantity >= 0),
    PRIMARY KEY (product_id, location_id)
);

CREATE TABLE audit_event (
    id UUID PRIMARY KEY,
    actor_id UUID REFERENCES app_user(id),
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100) NOT NULL,
    entity_id UUID NOT NULL,
    before_data JSONB,
    after_data JSONB,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_event_entity ON audit_event(entity_type, entity_id, occurred_at DESC);
