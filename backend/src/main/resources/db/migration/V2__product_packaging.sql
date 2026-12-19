CREATE TABLE product_packaging (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES product(id),
    code VARCHAR(40) NOT NULL,
    name VARCHAR(100) NOT NULL,
    base_quantity NUMERIC(14, 3) NOT NULL CHECK (base_quantity > 0),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_product_packaging_active_code
    ON product_packaging(product_id, lower(code))
    WHERE active;

CREATE INDEX ix_product_packaging_product ON product_packaging(product_id);
