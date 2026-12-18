package com.inventory.inventory.entity;

import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class StockBalanceKey implements Serializable {
    private UUID productId;
    private UUID locationId;

    public StockBalanceKey() {
    }

    public StockBalanceKey(UUID productId, UUID locationId) {
        this.productId = productId;
        this.locationId = locationId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof StockBalanceKey that)) return false;
        return Objects.equals(productId, that.productId) && Objects.equals(locationId, that.locationId);
    }

    @Override
    public int hashCode() { return Objects.hash(productId, locationId); }
}
