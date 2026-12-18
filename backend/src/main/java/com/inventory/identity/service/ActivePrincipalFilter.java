package com.inventory.identity.service;

import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.repository.UserAccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class ActivePrincipalFilter extends OncePerRequestFilter {
    private final UserAccountRepository userRepository;

    public ActivePrincipalFilter(UserAccountRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof InventoryPrincipal principal) {
            var account = userRepository.findById(principal.id()).orElse(null);
            if (account == null || !account.isActive()) {
                SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session != null) session.invalidate();
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Account is inactive");
                return;
            }

            var currentPrincipal = new InventoryPrincipal(account.getId(), account.getUsername(),
                    account.getPasswordHash(), account.getRole(), account.isActive());
            var currentAuthentication = new UsernamePasswordAuthenticationToken(
                    currentPrincipal, null, currentPrincipal.getAuthorities());
            currentAuthentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(currentAuthentication);
        }
        filterChain.doFilter(request, response);
    }
}
