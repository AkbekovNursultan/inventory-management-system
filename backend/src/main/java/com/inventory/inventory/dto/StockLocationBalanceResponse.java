package com.inventory.inventory.dto;

import com.inventory.inventory.entity.StockBalance;

import java.math.BigDecimal;
import java.util.UUID;

public record StockLocationBalanceResponse(UUID locationId, String locationName, boolean locationActive,
                                           BigDecimal quantity) {
    public static StockLocationBalanceResponse from(StockBalance balance) {
        var location = balance.getLocation();
        return new StockLocationBalanceResponse(location.getId(), location.getName(), location.isActive(),
                balance.getQuantity());
    }
}
