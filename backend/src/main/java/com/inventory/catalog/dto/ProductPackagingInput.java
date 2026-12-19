package com.inventory.catalog.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductPackagingInput(
        @NotBlank @Size(max = 40) String code,
        @NotBlank @Size(max = 100) String name,
        @DecimalMin(value = "0.001") @Digits(integer = 11, fraction = 3) BigDecimal baseQuantity
) {
}
