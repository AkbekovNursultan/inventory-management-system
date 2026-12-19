package com.inventory.identity.dto;

import com.inventory.identity.domain.UserRole;
import com.inventory.identity.entity.UserAccount;

import java.time.OffsetDateTime;
import java.util.UUID;

public record UserAccountResponse(UUID id, String username, UserRole role,
                                  boolean active, OffsetDateTime createdAt) {
    public static UserAccountResponse from(UserAccount account) {
        return new UserAccountResponse(account.getId(), account.getUsername(), account.getRole(),
                account.isActive(), account.getCreatedAt());
    }
}
