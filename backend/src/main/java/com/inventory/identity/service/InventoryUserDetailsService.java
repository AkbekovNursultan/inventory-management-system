package com.inventory.identity.service;

import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.repository.UserAccountRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class InventoryUserDetailsService implements UserDetailsService {
    private final UserAccountRepository userRepository;

    public InventoryUserDetailsService(UserAccountRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return userRepository.findByUsername(username)
                .map(user -> new InventoryPrincipal(user.getId(), user.getUsername(), user.getPasswordHash(),
                        user.getRole(), user.isActive()))
                .orElseThrow(() -> new UsernameNotFoundException("Invalid username or password"));
    }
}
