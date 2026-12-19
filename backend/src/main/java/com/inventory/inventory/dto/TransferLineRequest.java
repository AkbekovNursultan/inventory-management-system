package com.inventory.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record TransferLineRequest(
        @NotNull UUID productId,
        UUID packagingId,
        @DecimalMin(value = "1") @Digits(integer = 11, fraction = 0) BigDecimal packageCount,
        @DecimalMin(value = "0.001") @Digits(integer = 11, fraction = 3) BigDecimal sourceQuantityPerPackage,
        @DecimalMin(value = "0.001") @Digits(integer = 11, fraction = 3) BigDecimal quantity
) implements StockLineRequest {
}
