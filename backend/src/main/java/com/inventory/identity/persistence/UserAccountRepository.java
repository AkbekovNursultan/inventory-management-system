package com.inventory.identity.persistence;

import com.inventory.identity.domain.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
    Optional<UserAccount> findByUsername(String username);
    long countByRoleAndActiveTrue(com.inventory.identity.domain.UserRole role);
}
