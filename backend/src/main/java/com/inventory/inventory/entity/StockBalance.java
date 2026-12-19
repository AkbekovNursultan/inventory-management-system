package com.inventory.inventory.entity;

import com.inventory.common.domain.DomainRuleException;
import com.inventory.catalog.entity.Product;
import com.inventory.locations.entity.StorageLocation;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "stock_balance")
public class StockBalance {
    @EmbeddedId
    private StockBalanceKey id;

    @MapsId("productId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @MapsId("locationId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private StorageLocation location;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity = BigDecimal.ZERO;

    protected StockBalance() {
    }

    public StockBalance(Product product, StorageLocation location) {
        this.id = new StockBalanceKey(product.getId(), location.getId());
        this.product = product;
        this.location = location;
        this.quantity = BigDecimal.ZERO;
    }

    public void changeBy(BigDecimal delta) {
        var updated = quantity.add(delta);
        if (updated.signum() < 0) {
            throw new DomainRuleException("Stock balance cannot be negative");
        }
        product.validateQuantity(updated);
        quantity = updated;
    }

    public Product getProduct() { return product; }
    public StorageLocation getLocation() { return location; }
    public BigDecimal getQuantity() { return quantity; }
}
