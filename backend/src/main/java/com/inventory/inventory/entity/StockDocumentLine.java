package com.inventory.inventory.entity;

import com.inventory.common.domain.DomainRuleException;
import com.inventory.catalog.entity.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "stock_document_line")
public class StockDocumentLine {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private StockDocument document;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(name = "source_quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal sourceQuantity;

    @Column(name = "source_unit", nullable = false, length = 20)
    private String sourceUnit;

    @Column(name = "package_code_snapshot", length = 40)
    private String packageCodeSnapshot;

    @Column(name = "package_name_snapshot", length = 100)
    private String packageNameSnapshot;

    @Column(name = "package_count", precision = 14, scale = 3)
    private BigDecimal packageCount;

    @Column(name = "source_quantity_per_package", precision = 14, scale = 3)
    private BigDecimal sourceQuantityPerPackage;

    @Column(name = "package_base_quantity", precision = 14, scale = 3)
    private BigDecimal packageBaseQuantity;

    protected StockDocumentLine() {
    }

    public StockDocumentLine(StockDocument document, Product product, BigDecimal quantity) {
        this(document, product, 1, quantity, quantity, product.getUnit().name(), null, null,
                null, null, null);
    }

    public StockDocumentLine(StockDocument document, Product product, int lineNumber, BigDecimal quantity,
                             BigDecimal sourceQuantity, String sourceUnit, String packageCodeSnapshot,
                             String packageNameSnapshot, BigDecimal packageCount,
                             BigDecimal sourceQuantityPerPackage, BigDecimal packageBaseQuantity) {
        if (lineNumber < 1) throw new DomainRuleException("Line number must be positive");
        if (quantity == null || quantity.signum() == 0 || quantity.scale() > 3) {
            throw new DomainRuleException("Quantity must be non-zero with at most three decimal places");
        }
        if (sourceQuantity == null || sourceQuantity.signum() == 0 || sourceQuantity.scale() > 3) {
            throw new DomainRuleException("Source quantity must be non-zero with at most three decimal places");
        }
        if (!document.isReversal()) product.ensureAvailableForNewDocuments();
        product.validateQuantity(quantity.abs());
        product.validateQuantity(sourceQuantity.abs());
        if (sourceUnit == null || sourceUnit.isBlank()) {
            throw new DomainRuleException("Source unit is required");
        }
        boolean hasPackage = packageCodeSnapshot != null;
        if (hasPackage != (packageNameSnapshot != null)
                || hasPackage != (packageCount != null)
                || hasPackage != (packageBaseQuantity != null)) {
            throw new DomainRuleException("Package conversion details must be provided together");
        }
        if (hasPackage) {
            if (packageCount.signum() <= 0 || packageBaseQuantity.signum() <= 0) {
                throw new DomainRuleException("Package count and base conversion must be positive");
            }
            product.validateQuantity(packageBaseQuantity);
        }
        this.id = UUID.randomUUID();
        this.document = document;
        this.product = product;
        this.lineNumber = lineNumber;
        this.quantity = quantity;
        this.sourceQuantity = sourceQuantity;
        this.sourceUnit = sourceUnit;
        this.packageCodeSnapshot = packageCodeSnapshot;
        this.packageNameSnapshot = packageNameSnapshot;
        this.packageCount = packageCount;
        this.sourceQuantityPerPackage = sourceQuantityPerPackage;
        this.packageBaseQuantity = packageBaseQuantity;
    }

    public UUID getId() { return id; }
    public StockDocument getDocument() { return document; }
    public Product getProduct() { return product; }
    public BigDecimal getQuantity() { return quantity; }
    public int getLineNumber() { return lineNumber; }
    public BigDecimal getSourceQuantity() { return sourceQuantity; }
    public String getSourceUnit() { return sourceUnit; }
    public String getPackageCodeSnapshot() { return packageCodeSnapshot; }
    public String getPackageNameSnapshot() { return packageNameSnapshot; }
    public BigDecimal getPackageCount() { return packageCount; }
    public BigDecimal getSourceQuantityPerPackage() { return sourceQuantityPerPackage; }
    public BigDecimal getPackageBaseQuantity() { return packageBaseQuantity; }
}
