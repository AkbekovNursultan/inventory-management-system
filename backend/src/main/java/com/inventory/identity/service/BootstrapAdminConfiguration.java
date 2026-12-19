package com.inventory.identity.service;

import com.inventory.identity.entity.UserAccount;
import com.inventory.identity.domain.UserRole;
import com.inventory.identity.repository.UserAccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;

@Configuration
public class BootstrapAdminConfiguration {
    @Bean
    ApplicationRunner bootstrapAdmin(UserAccountRepository users, PasswordEncoder passwordEncoder,
                                     @Value("${app.bootstrap-admin.username:}") String username,
                                     @Value("${app.bootstrap-admin.password:}") String password) {
        return args -> {
            if (username.isBlank() && password.isBlank()) return;
            if (username.isBlank() || password.isBlank()) {
                throw new IllegalStateException("Set both APP_BOOTSTRAP_ADMIN_USERNAME and APP_BOOTSTRAP_ADMIN_PASSWORD");
            }
            if (password.length() < 12) {
                throw new IllegalStateException("Bootstrap administrator password must be at least 12 characters");
            }
            if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("Bootstrap administrator password must not exceed 72 UTF-8 bytes");
            }
            if (users.findByUsername(username).isEmpty()) {
                users.save(new UserAccount(username, passwordEncoder.encode(password), UserRole.ADMIN));
            }
        };
    }
}
