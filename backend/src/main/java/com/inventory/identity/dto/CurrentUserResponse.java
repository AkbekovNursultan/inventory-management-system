package com.inventory.identity.dto;

import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.domain.UserRole;

import java.util.UUID;

public record CurrentUserResponse(UUID id, String username, UserRole role) {
    public static CurrentUserResponse from(InventoryPrincipal principal) {
        return new CurrentUserResponse(principal.id(), principal.username(), principal.role());
    }
}
