package com.inventory.catalog.dto;

import com.inventory.catalog.entity.ProductPackaging;

import java.math.BigDecimal;
import java.util.UUID;

public record ProductPackagingResponse(UUID id, String code, String name,
                                       BigDecimal baseQuantity, boolean active) {
    public static ProductPackagingResponse from(ProductPackaging packaging) {
        return new ProductPackagingResponse(packaging.getId(), packaging.getCode(), packaging.getName(),
                packaging.getBaseQuantity(), packaging.isActive());
    }
}
