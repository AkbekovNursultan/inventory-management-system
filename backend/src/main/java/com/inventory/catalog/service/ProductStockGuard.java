package com.inventory.catalog.service;

import java.util.UUID;

public interface ProductStockGuard {
    /** True if any location holds a positive quantity of the product. */
    boolean hasPositiveStock(UUID productId);
}
