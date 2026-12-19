package com.inventory.locations.service;

import java.util.UUID;

public interface LocationStockGuard {
    boolean hasPositiveStock(UUID locationId);
}
