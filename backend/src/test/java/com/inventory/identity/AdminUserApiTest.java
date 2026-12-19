package com.inventory.identity;

import com.inventory.identity.domain.UserRole;
import com.inventory.identity.dto.ChangeUserRoleRequest;
import com.inventory.identity.entity.UserAccount;
import com.inventory.identity.service.AdminUserService;
import com.inventory.support.IntegrationTest;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class AdminUserApiTest extends IntegrationTest {
    private static final String USERS = "/api/v1/admin/users";

    @Autowired AdminUserService adminUserService;

    @Test
    void adminCreatesAUserWithAHashedPasswordAndAnAuditEvent() throws Exception {
        var admin = admin();

        var created = admin.post(USERS, Map.of("username", " maria ", "password", PASSWORD, "role", "MANAGER"));

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.body().get("username").asText()).isEqualTo("maria");
        assertThat(created.body().has("passwordHash")).isFalse();
        var hash = users.findById(created.id()).orElseThrow().getPasswordHash();
        assertThat(hash).isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
        assertThat(auditCount("USER_CREATED")).isEqualTo(1);
    }

    @Test
    void duplicateUsernameIsAConflict() throws Exception {
        var admin = admin();

        var response = admin.post(USERS, Map.of("username", "admin", "password", PASSWORD, "role", "MANAGER"));

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.detail()).isEqualTo("Username is already in use");
    }

    @Test
    void invalidAccountRequestsAreRejected() throws Exception {
        var admin = admin();

        assertThat(admin.post(USERS, Map.of("username", "a", "password", "short", "role", "MANAGER")).status())
                .isEqualTo(400);
        assertThat(admin.post(USERS, Map.of("username", " ", "password", PASSWORD, "role", "MANAGER")).status())
                .isEqualTo(400);
        assertThat(admin.post(USERS, Map.of("username", "a", "password", PASSWORD, "role", "OWNER")).status())
                .isEqualTo(400);
        // 40 two-byte characters pass the length check but exceed BCrypt's 72-byte limit
        assertThat(admin.post(USERS, Map.of("username", "a", "password", "ж".repeat(40), "role", "MANAGER")).status())
                .isEqualTo(400);
        assertThat(count("app_user")).isEqualTo(1);
    }

    @Test
    void managerCannotUseAccountAdministration() throws Exception {
        var manager = manager("maria");

        assertThat(manager.get(USERS).status()).isEqualTo(403);
        assertThat(manager.post(USERS, Map.of("username", "x", "password", PASSWORD, "role", "ADMIN")).status())
                .isEqualTo(403);
        assertThat(count("app_user")).isEqualTo(1);
    }

    @Test
    void adminChangesRoleAndStatus() throws Exception {
        var admin = admin();
        var target = account("maria", UserRole.MANAGER);

        assertThat(admin.patch(USERS + "/" + target.getId() + "/role", Map.of("role", "ADMIN")).status())
                .isEqualTo(200);
        assertThat(admin.patch(USERS + "/" + target.getId() + "/status", Map.of("active", false)).status())
                .isEqualTo(200);

        var stored = users.findById(target.getId()).orElseThrow();
        assertThat(stored.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(stored.isActive()).isFalse();
        assertThat(auditCount("USER_ROLE_CHANGED")).isEqualTo(1);
        assertThat(auditCount("USER_STATUS_CHANGED")).isEqualTo(1);
    }

    @Test
    void lastActiveAdministratorCannotBeDemotedOrDeactivated() throws Exception {
        var root = account("root", UserRole.ADMIN);
        var admin = loginAs(root);

        assertThat(admin.patch(USERS + "/" + root.getId() + "/role", Map.of("role", "MANAGER")).status())
                .isEqualTo(409);
        assertThat(admin.patch(USERS + "/" + root.getId() + "/status", Map.of("active", false)).status())
                .isEqualTo(409);

        var stored = users.findById(root.getId()).orElseThrow();
        assertThat(stored.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(stored.isActive()).isTrue();
    }

    @RepeatedTest(5)
    void twoAdministratorsDemotingEachOtherAtOnceLeaveOne() throws Exception {
        var first = account("first", UserRole.ADMIN);
        var second = account("second", UserRole.ADMIN);
        var barrier = new CyclicBarrier(2);

        var both = CompletableFuture.allOf(
                demoteAfter(barrier, second.getId(), first),
                demoteAfter(barrier, first.getId(), second));
        both.handle((ok, error) -> ok).get(30, TimeUnit.SECONDS);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM app_user WHERE role = 'ADMIN' AND active",
                Integer.class)).isEqualTo(1);
    }

    private CompletableFuture<Void> demoteAfter(CyclicBarrier barrier, UUID target, UserAccount actor) {
        return CompletableFuture.runAsync(() -> {
            try {
                barrier.await(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            adminUserService.changeRole(target, new ChangeUserRoleRequest(UserRole.MANAGER), principal(actor));
        });
    }
}
