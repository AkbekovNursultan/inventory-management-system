package com.inventory.locations.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LocationRequest(@NotBlank @Size(max = 160) String name) {
}
