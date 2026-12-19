package com.inventory.identity.service;

import com.inventory.audit.entity.AuditEvent;
import com.inventory.audit.repository.AuditEventRepository;
import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.domain.UserRole;
import com.inventory.identity.dto.ChangeUserRoleRequest;
import com.inventory.identity.dto.CreateUserRequest;
import com.inventory.identity.dto.UserAccountResponse;
import com.inventory.identity.entity.UserAccount;
import com.inventory.identity.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AdminUserService {
    private static final String ENTITY_TYPE = "USER";

    private final UserAccountRepository users;
    private final AuditEventRepository auditEvents;
    private final PasswordEncoder passwordEncoder;

    public AdminUserService(UserAccountRepository users, AuditEventRepository auditEvents,
                            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.auditEvents = auditEvents;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<UserAccountResponse> listUsers() {
        return users.findAllByOrderByCreatedAtDesc().stream().map(UserAccountResponse::from).toList();
    }

    @Transactional
    public UserAccountResponse createUser(CreateUserRequest request, InventoryPrincipal actorPrincipal) {
        var username = request.username().trim();
        if (users.existsByUsername(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username is already in use");
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Password must not exceed 72 UTF-8 bytes when using BCrypt");
        }

        var created = users.saveAndFlush(new UserAccount(username,
                passwordEncoder.encode(request.password()), request.role()));
        var actor = requireActor(actorPrincipal.id());
        auditEvents.save(new AuditEvent(actor, "USER_CREATED", ENTITY_TYPE, created.getId(), null,
                snapshot(created)));
        return UserAccountResponse.from(created);
    }

    @Transactional
    public UserAccountResponse changeRole(UUID userId, ChangeUserRoleRequest request,
                                          InventoryPrincipal actorPrincipal) {
        var lockedAdmins = lockActiveAdministrators();
        var target = requireUser(userId);
        var oldRole = target.getRole();
        if (oldRole == request.role()) return UserAccountResponse.from(target);

        if (target.isActive() && oldRole == UserRole.ADMIN && request.role() != UserRole.ADMIN
                && isOnlyActiveAdministrator(lockedAdmins, target)) {
            throw lastAdminConflict();
        }

        target.changeRole(request.role());
        var actor = requireActor(actorPrincipal.id());
        auditEvents.save(new AuditEvent(actor, "USER_ROLE_CHANGED", ENTITY_TYPE, target.getId(),
                Map.of("role", oldRole.name(), "active", target.isActive()), snapshot(target)));
        return UserAccountResponse.from(target);
    }

    @Transactional
    public UserAccountResponse changeActive(UUID userId, boolean active, InventoryPrincipal actorPrincipal) {
        var lockedAdmins = lockActiveAdministrators();
        var target = requireUser(userId);
        if (target.isActive() == active) return UserAccountResponse.from(target);

        if (!active && target.getRole() == UserRole.ADMIN && isOnlyActiveAdministrator(lockedAdmins, target)) {
            throw lastAdminConflict();
        }

        boolean wasActive = target.isActive();
        target.setActive(active);
        var actor = requireActor(actorPrincipal.id());
        auditEvents.save(new AuditEvent(actor, "USER_STATUS_CHANGED", ENTITY_TYPE, target.getId(),
                Map.of("role", target.getRole().name(), "active", wasActive), snapshot(target)));
        return UserAccountResponse.from(target);
    }

    private List<UserAccount> lockActiveAdministrators() {
        return users.findActiveAccountsByRoleForUpdate(UserRole.ADMIN);
    }

    private boolean isOnlyActiveAdministrator(List<UserAccount> lockedAdmins, UserAccount target) {
        return lockedAdmins.size() == 1 && lockedAdmins.getFirst().getId().equals(target.getId());
    }

    private UserAccount requireUser(UUID id) {
        return users.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private UserAccount requireActor(UUID id) {
        return users.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unavailable"));
    }

    private Map<String, Object> snapshot(UserAccount account) {
        return Map.of("username", account.getUsername(), "role", account.getRole().name(),
                "active", account.isActive());
    }

    private ResponseStatusException lastAdminConflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "The last active administrator cannot be demoted or deactivated");
    }
}
