package com.inventory.catalog.entity;

import com.inventory.common.domain.DomainRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "product_packaging")
public class ProductPackaging {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "base_quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal baseQuantity;

    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected ProductPackaging() {
    }

    public ProductPackaging(Product product, String code, String name, BigDecimal baseQuantity) {
        this.id = UUID.randomUUID();
        this.product = product;
        update(code, name, baseQuantity);
        this.active = true;
    }

    public void update(String code, String name, BigDecimal baseQuantity) {
        if (baseQuantity == null || baseQuantity.signum() <= 0 || baseQuantity.scale() > 3) {
            throw new DomainRuleException("Package conversion must be positive with at most three decimal places");
        }
        product.validateQuantity(baseQuantity);
        this.code = code;
        this.name = name;
        this.baseQuantity = baseQuantity;
        this.active = true;
    }

    public void deactivate() { this.active = false; }
    public UUID getId() { return id; }
    public Product getProduct() { return product; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public BigDecimal getBaseQuantity() { return baseQuantity; }
    public boolean isActive() { return active; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
