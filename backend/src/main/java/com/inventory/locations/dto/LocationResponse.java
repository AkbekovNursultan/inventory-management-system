package com.inventory.locations.dto;

import com.inventory.locations.entity.StorageLocation;

import java.time.OffsetDateTime;
import java.util.UUID;

public record LocationResponse(UUID id, String name, boolean active, OffsetDateTime createdAt) {
    public static LocationResponse from(StorageLocation location) {
        return new LocationResponse(location.getId(), location.getName(), location.isActive(),
                location.getCreatedAt());
    }
}
