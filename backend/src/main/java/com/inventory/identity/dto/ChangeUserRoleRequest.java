package com.inventory.identity.dto;

import com.inventory.identity.domain.UserRole;
import jakarta.validation.constraints.NotNull;

public record ChangeUserRoleRequest(@NotNull UserRole role) {
}
