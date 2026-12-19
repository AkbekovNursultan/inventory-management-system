package com.inventory.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record TransferRequest(
        @NotNull UUID sourceLocationId,
        @NotNull UUID destinationLocationId,
        @NotEmpty @Size(max = 500) List<@NotNull @Valid TransferLineRequest> lines
) {
}
