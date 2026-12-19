package com.inventory.locations.dto;

import jakarta.validation.constraints.NotNull;

public record LocationStatusRequest(@NotNull Boolean active) {
}
