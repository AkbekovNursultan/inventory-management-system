package com.inventory.catalog.dto;

import com.inventory.catalog.domain.Currency;
import com.inventory.catalog.entity.ProductCost;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ProductCostResponse(
        UUID id, UUID productId,
        BigDecimal originalAmount, Currency originalCurrency, BigDecimal originalRate,
        BigDecimal massKg, BigDecimal freightCoefficient, Currency freightCurrency, BigDecimal freightRate,
        BigDecimal originalCostKgs, BigDecimal shippingCostKgs, BigDecimal totalCostKgs,
        OffsetDateTime createdAt
) {
    public static ProductCostResponse from(ProductCost cost) {
        return new ProductCostResponse(cost.getId(), cost.getProductId(),
                cost.getOriginalAmount(), cost.getOriginalCurrency(), cost.getOriginalRate(),
                cost.getMassKg(), cost.getFreightCoefficient(), cost.getFreightCurrency(), cost.getFreightRate(),
                cost.getOriginalCostKgs(), cost.getShippingCostKgs(), cost.getTotalCostKgs(), cost.getCreatedAt());
    }
}
