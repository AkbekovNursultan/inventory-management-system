ALTER TABLE stock_document_line
    ADD COLUMN line_number INTEGER,
    ADD COLUMN source_quantity NUMERIC(14, 3),
    ADD COLUMN source_unit VARCHAR(20),
    ADD COLUMN package_code_snapshot VARCHAR(40),
    ADD COLUMN package_name_snapshot VARCHAR(100),
    ADD COLUMN package_count NUMERIC(14, 3),
    ADD COLUMN source_quantity_per_package NUMERIC(14, 3),
    ADD COLUMN package_base_quantity NUMERIC(14, 3);

WITH numbered_lines AS (
    SELECT id, row_number() OVER (PARTITION BY document_id ORDER BY id) AS line_number
    FROM stock_document_line
)
UPDATE stock_document_line line
SET line_number = numbered_lines.line_number
FROM numbered_lines
WHERE line.id = numbered_lines.id;

UPDATE stock_document_line line
SET source_quantity = line.quantity,
    source_unit = product.unit
FROM product
WHERE line.product_id = product.id;

ALTER TABLE stock_document_line
    ALTER COLUMN line_number SET NOT NULL,
    ALTER COLUMN source_quantity SET NOT NULL,
    ALTER COLUMN source_unit SET NOT NULL,
    ADD CONSTRAINT ck_stock_document_line_line_number CHECK (line_number > 0),
    ADD CONSTRAINT ck_stock_document_line_package_snapshot CHECK (
        (package_code_snapshot IS NULL AND package_name_snapshot IS NULL AND package_count IS NULL
            AND source_quantity_per_package IS NULL AND package_base_quantity IS NULL)
        OR
        (package_code_snapshot IS NOT NULL AND package_name_snapshot IS NOT NULL AND package_count > 0
            AND package_base_quantity > 0)
    );

CREATE UNIQUE INDEX uq_stock_document_line_number ON stock_document_line(document_id, line_number);
