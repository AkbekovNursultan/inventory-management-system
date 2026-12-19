package com.inventory.inventory.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** The line fields that receipt, issue and transfer requests have in common. */
public interface StockLineRequest {
    UUID productId();
    UUID packagingId();
    BigDecimal packageCount();
    BigDecimal sourceQuantityPerPackage();
    BigDecimal quantity();
}
