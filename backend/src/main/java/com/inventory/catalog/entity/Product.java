package com.inventory.catalog.entity;

import com.inventory.common.domain.DomainRuleException;
import com.inventory.catalog.domain.ProductUnit;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "product")
public class Product {
    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 80)
    private String sku;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, length = 120)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductUnit unit;

    @Column(nullable = false, columnDefinition = "text")
    private String specification = "";

    @Column(name = "minimum_quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal minimumQuantity = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean archived;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Product() {
    }

    public Product(String sku, String name, String category, ProductUnit unit,
                   String specification, BigDecimal minimumQuantity) {
        this.id = UUID.randomUUID();
        this.sku = sku;
        this.name = name;
        this.category = category;
        this.unit = unit;
        this.specification = specification == null ? "" : specification;
        this.minimumQuantity = minimumQuantity == null ? BigDecimal.ZERO : minimumQuantity;
        validateQuantity(this.minimumQuantity);
    }

    public void validateQuantity(BigDecimal quantity) {
        validateQuantity(unit, quantity);
    }

    public void updateDetails(String sku, String name, String category, ProductUnit unit,
                              String specification, BigDecimal minimumQuantity) {
        validateQuantity(unit, minimumQuantity);
        this.sku = sku;
        this.name = name;
        this.category = category;
        this.unit = unit;
        this.specification = specification == null ? "" : specification;
        this.minimumQuantity = minimumQuantity;
    }

    public void validateQuantity(ProductUnit quantityUnit, BigDecimal quantity) {
        if (quantity == null || quantity.signum() < 0 || quantity.scale() > 3) {
            throw new DomainRuleException("Quantity must be non-negative with at most three decimal places");
        }
        if (quantity.precision() - quantity.scale() > 11) {
            throw new DomainRuleException("Quantity is too large: at most 11 digits before the decimal point");
        }
        if (quantityUnit == ProductUnit.PIECE && quantity.stripTrailingZeros().scale() > 0) {
            throw new DomainRuleException("PIECE quantities must be whole numbers");
        }
    }

    public void archive() { this.archived = true; }
    public void restore() { this.archived = false; }
    public void ensureAvailableForNewDocuments() {
        if (archived) throw new DomainRuleException("Archived products cannot be added to new stock documents");
    }
    public UUID getId() { return id; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public ProductUnit getUnit() { return unit; }
    public String getSpecification() { return specification; }
    public BigDecimal getMinimumQuantity() { return minimumQuantity; }
    public boolean isArchived() { return archived; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
