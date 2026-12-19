package com.inventory.identity;

import com.inventory.audit.service.AuditService;
import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.domain.UserRole;
import com.inventory.identity.dto.ChangeUserRoleRequest;
import com.inventory.identity.entity.UserAccount;
import com.inventory.identity.repository.UserAccountRepository;
import com.inventory.identity.service.AdminUserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {
    @Mock UserAccountRepository users;
    @Mock AuditService auditService;
    @Mock PasswordEncoder passwordEncoder;
    @InjectMocks AdminUserService service;

    private final InventoryPrincipal actor =
            new InventoryPrincipal(UUID.randomUUID(), "root", "hash", UserRole.ADMIN, true);

    @Test
    void demotingTheOnlyActiveAdministratorIsRefused() {
        var only = new UserAccount("root", "hash", UserRole.ADMIN);
        when(users.findActiveAccountsByRoleForUpdate(UserRole.ADMIN)).thenReturn(List.of(only));
        when(users.findById(only.getId())).thenReturn(Optional.of(only));

        assertThatThrownBy(() -> service.changeRole(only.getId(), new ChangeUserRoleRequest(UserRole.MANAGER), actor))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("last active administrator");
        assertThat(only.getRole()).isEqualTo(UserRole.ADMIN);
        verifyNoInteractions(auditService);
    }

    @Test
    void oneOfTwoAdministratorsCanBeDeactivated() {
        var target = new UserAccount("a", "hash", UserRole.ADMIN);
        var other = new UserAccount("b", "hash", UserRole.ADMIN);
        when(users.findActiveAccountsByRoleForUpdate(UserRole.ADMIN)).thenReturn(List.of(target, other));
        when(users.findById(target.getId())).thenReturn(Optional.of(target));

        service.changeActive(target.getId(), false, actor);

        assertThat(target.isActive()).isFalse();
        verify(auditService).record(eq(actor.id()), eq("USER_STATUS_CHANGED"), eq("USER"), eq(target.getId()),
                any(), any());
    }

    @Test
    void settingTheCurrentRoleAgainRecordsNothing() {
        var target = new UserAccount("m", "hash", UserRole.MANAGER);
        when(users.findById(target.getId())).thenReturn(Optional.of(target));

        service.changeRole(target.getId(), new ChangeUserRoleRequest(UserRole.MANAGER), actor);

        verifyNoInteractions(auditService);
    }
}
