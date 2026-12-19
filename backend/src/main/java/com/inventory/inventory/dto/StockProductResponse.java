package com.inventory.inventory.dto;

import com.inventory.catalog.entity.Product;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record StockProductResponse(UUID productId, String sku, String name, String category, String unit,
                                   BigDecimal minimumQuantity, BigDecimal totalQuantity,
                                   boolean belowMinimum, BigDecimal suggestedOrderQuantity,
                                   List<StockLocationBalanceResponse> locations) {
    public static StockProductResponse from(Product product, BigDecimal totalQuantity,
                                            List<StockLocationBalanceResponse> locations) {
        var suggested = product.getMinimumQuantity().subtract(totalQuantity).max(BigDecimal.ZERO);
        return new StockProductResponse(product.getId(), product.getSku(), product.getName(), product.getCategory(),
                product.getUnit().name(), product.getMinimumQuantity(), totalQuantity,
                totalQuantity.compareTo(product.getMinimumQuantity()) < 0, suggested, locations);
    }
}
