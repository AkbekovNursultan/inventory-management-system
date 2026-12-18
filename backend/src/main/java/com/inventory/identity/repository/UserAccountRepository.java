package com.inventory.identity.repository;

import com.inventory.identity.domain.UserRole;
import com.inventory.identity.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
    Optional<UserAccount> findByUsername(String username);
    long countByRoleAndActiveTrue(UserRole role);
}
