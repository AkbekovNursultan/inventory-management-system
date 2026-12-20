-- Landed cost of one base unit (piece or metre). Rows are never updated: the latest one is current.
CREATE TABLE product_cost (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES product(id),
    original_amount NUMERIC(14, 4) NOT NULL CHECK (original_amount >= 0),
    original_currency VARCHAR(3) NOT NULL CHECK (original_currency IN ('KGS', 'USD', 'CNY')),
    original_rate NUMERIC(12, 4) NOT NULL CHECK (original_rate > 0),
    mass_kg NUMERIC(12, 6) NOT NULL CHECK (mass_kg >= 0),
    freight_coefficient NUMERIC(12, 4) NOT NULL CHECK (freight_coefficient >= 0),
    freight_currency VARCHAR(3) NOT NULL CHECK (freight_currency IN ('USD', 'CNY')),
    freight_rate NUMERIC(12, 4) NOT NULL CHECK (freight_rate > 0),
    original_cost_kgs NUMERIC(18, 2) NOT NULL,
    shipping_cost_kgs NUMERIC(18, 2) NOT NULL,
    total_cost_kgs NUMERIC(18, 2) NOT NULL,
    created_by UUID NOT NULL REFERENCES app_user(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_product_cost_latest ON product_cost (product_id, created_at DESC);
