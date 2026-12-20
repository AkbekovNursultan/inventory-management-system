package com.inventory.catalog.entity;

import com.inventory.catalog.domain.Currency;
import com.inventory.catalog.domain.LandedCost;
import com.inventory.common.domain.DomainRuleException;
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

/** An immutable cost entry: rates and results are kept as they were when it was recorded. */
@Entity
@Table(name = "product_cost")
public class ProductCost {
    @Id
    private UUID id;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "original_amount", nullable = false, precision = 14, scale = 4)
    private BigDecimal originalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "original_currency", nullable = false, length = 3)
    private Currency originalCurrency;

    @Column(name = "original_rate", nullable = false, precision = 12, scale = 4)
    private BigDecimal originalRate;

    @Column(name = "mass_kg", nullable = false, precision = 12, scale = 6)
    private BigDecimal massKg;

    @Column(name = "freight_coefficient", nullable = false, precision = 12, scale = 4)
    private BigDecimal freightCoefficient;

    @Enumerated(EnumType.STRING)
    @Column(name = "freight_currency", nullable = false, length = 3)
    private Currency freightCurrency;

    @Column(name = "freight_rate", nullable = false, precision = 12, scale = 4)
    private BigDecimal freightRate;

    @Column(name = "original_cost_kgs", nullable = false, precision = 18, scale = 2)
    private BigDecimal originalCostKgs;

    @Column(name = "shipping_cost_kgs", nullable = false, precision = 18, scale = 2)
    private BigDecimal shippingCostKgs;

    @Column(name = "total_cost_kgs", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalCostKgs;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected ProductCost() {
    }

    public ProductCost(UUID productId, BigDecimal originalAmount, Currency originalCurrency, BigDecimal originalRate,
                       BigDecimal massKg, BigDecimal freightCoefficient, Currency freightCurrency,
                       BigDecimal freightRate, UUID createdBy) {
        if (freightCurrency == Currency.KGS) {
            throw new DomainRuleException("The shipping coefficient must be in USD or CNY");
        }
        if (originalCurrency != Currency.KGS && originalRate == null) {
            throw new DomainRuleException("An exchange rate is required for a price in " + originalCurrency);
        }
        this.id = UUID.randomUUID();
        this.productId = productId;
        this.originalAmount = originalAmount;
        this.originalCurrency = originalCurrency;
        this.originalRate = originalCurrency == Currency.KGS ? BigDecimal.ONE : originalRate;
        this.massKg = massKg;
        this.freightCoefficient = freightCoefficient;
        this.freightCurrency = freightCurrency;
        this.freightRate = freightRate;
        this.createdBy = createdBy;
        var landed = LandedCost.of(originalAmount, this.originalRate, massKg, freightCoefficient, freightRate);
        this.originalCostKgs = landed.originalKgs();
        this.shippingCostKgs = landed.shippingKgs();
        this.totalCostKgs = landed.totalKgs();
    }

    public UUID getId() { return id; }
    public UUID getProductId() { return productId; }
    public BigDecimal getOriginalAmount() { return originalAmount; }
    public Currency getOriginalCurrency() { return originalCurrency; }
    public BigDecimal getOriginalRate() { return originalRate; }
    public BigDecimal getMassKg() { return massKg; }
    public BigDecimal getFreightCoefficient() { return freightCoefficient; }
    public Currency getFreightCurrency() { return freightCurrency; }
    public BigDecimal getFreightRate() { return freightRate; }
    public BigDecimal getOriginalCostKgs() { return originalCostKgs; }
    public BigDecimal getShippingCostKgs() { return shippingCostKgs; }
    public BigDecimal getTotalCostKgs() { return totalCostKgs; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
