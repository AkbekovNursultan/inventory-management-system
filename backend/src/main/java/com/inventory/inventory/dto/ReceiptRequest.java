package com.inventory.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record ReceiptRequest(
        @NotNull UUID locationId,
        @NotEmpty @Size(max = 500) List<@NotNull @Valid ReceiptLineRequest> lines
) {
}
