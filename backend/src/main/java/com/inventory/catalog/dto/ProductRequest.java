package com.inventory.catalog.dto;

import com.inventory.catalog.domain.ProductUnit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record ProductRequest(
        @NotBlank @Size(max = 80) String sku,
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 120) String category,
        @NotNull ProductUnit unit,
        @Size(max = 2000) String specification,
        @NotNull @Digits(integer = 11, fraction = 3) BigDecimal minimumQuantity,
        @NotNull @Size(max = 25) List<@NotNull @Valid ProductPackagingInput> packagings
) {
}
