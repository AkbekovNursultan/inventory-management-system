package com.inventory.catalog.dto;

import com.inventory.catalog.domain.Currency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** The original rate may be omitted for a price already in KGS. */
public record ProductCostRequest(
        @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 4) BigDecimal originalAmount,
        @NotNull Currency originalCurrency,
        @Positive @Digits(integer = 8, fraction = 4) BigDecimal originalRate,
        @NotNull @DecimalMin("0") @Digits(integer = 6, fraction = 6) BigDecimal massKg,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 4) BigDecimal freightCoefficient,
        @NotNull Currency freightCurrency,
        @NotNull @Positive @Digits(integer = 8, fraction = 4) BigDecimal freightRate
) {
}
