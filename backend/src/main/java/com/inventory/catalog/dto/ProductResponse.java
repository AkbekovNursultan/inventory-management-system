package com.inventory.catalog.dto;

import com.inventory.catalog.domain.ProductUnit;
import com.inventory.catalog.entity.Product;
import com.inventory.catalog.entity.ProductPackaging;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record ProductResponse(UUID id, String sku, String name, String category, ProductUnit unit,
                              String specification, BigDecimal minimumQuantity, boolean archived,
                              OffsetDateTime createdAt, List<ProductPackagingResponse> packagings) {
    public static ProductResponse from(Product product, List<ProductPackaging> packagings) {
        var activePackagings = packagings.stream().filter(ProductPackaging::isActive)
                .map(ProductPackagingResponse::from).toList();
        return new ProductResponse(product.getId(), product.getSku(), product.getName(), product.getCategory(),
                product.getUnit(), product.getSpecification(), product.getMinimumQuantity(), product.isArchived(),
                product.getCreatedAt(), activePackagings);
    }
}
