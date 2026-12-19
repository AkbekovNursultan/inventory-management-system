package com.inventory.identity.api;

import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.dto.ChangeUserRoleRequest;
import com.inventory.identity.dto.ChangeUserStatusRequest;
import com.inventory.identity.dto.CreateUserRequest;
import com.inventory.identity.dto.UserAccountResponse;
import com.inventory.identity.service.AdminUserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {
    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public List<UserAccountResponse> listUsers() {
        return adminUserService.listUsers();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserAccountResponse createUser(@Valid @RequestBody CreateUserRequest request,
                                         @AuthenticationPrincipal InventoryPrincipal actor) {
        return adminUserService.createUser(request, actor);
    }

    @PatchMapping("/{userId}/role")
    public UserAccountResponse changeRole(@PathVariable UUID userId,
                                          @Valid @RequestBody ChangeUserRoleRequest request,
                                          @AuthenticationPrincipal InventoryPrincipal actor) {
        return adminUserService.changeRole(userId, request, actor);
    }

    @PatchMapping("/{userId}/status")
    public UserAccountResponse changeStatus(@PathVariable UUID userId,
                                            @Valid @RequestBody ChangeUserStatusRequest request,
                                            @AuthenticationPrincipal InventoryPrincipal actor) {
        return adminUserService.changeActive(userId, request.active(), actor);
    }
}
