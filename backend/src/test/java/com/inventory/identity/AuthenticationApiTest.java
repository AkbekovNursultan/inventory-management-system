package com.inventory.identity;

import com.inventory.identity.domain.UserRole;
import com.inventory.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthenticationApiTest extends IntegrationTest {

    @Test
    void loginStartsASessionThatIdentifiesTheUser() throws Exception {
        var client = manager("maria");

        var me = client.get("/api/v1/auth/me");

        assertThat(me.status()).isEqualTo(200);
        assertThat(me.body().get("username").asText()).isEqualTo("maria");
        assertThat(me.body().get("role").asText()).isEqualTo("MANAGER");
        assertThat(me.body().has("password")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"maria", "nobody"})
    void wrongPasswordAndUnknownUserGetTheSameAnswer(String username) throws Exception {
        account("maria", UserRole.MANAGER);

        mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("username", username, "password", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid username or password"));
    }

    @Test
    void inactiveUserCannotLogIn() throws Exception {
        var account = account("maria", UserRole.MANAGER);
        jdbc.update("UPDATE app_user SET active = FALSE WHERE id = ?", account.getId());

        mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("username", "maria", "password", PASSWORD))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deactivationEndsAnExistingSessionOnTheNextRequest() throws Exception {
        var account = account("maria", UserRole.MANAGER);
        var client = loginAs(account);

        jdbc.update("UPDATE app_user SET active = FALSE WHERE id = ?", account.getId());

        assertThat(client.get("/api/v1/auth/me").status()).isEqualTo(401);
    }

    @Test
    void roleChangeAppliesToAnExistingSession() throws Exception {
        var account = account("maria", UserRole.ADMIN);
        var client = loginAs(account);

        jdbc.update("UPDATE app_user SET role = 'MANAGER' WHERE id = ?", account.getId());

        assertThat(client.get("/api/v1/admin/users").status()).isEqualTo(403);
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        var client = manager("maria");

        assertThat(client.post("/api/v1/auth/logout", null).status()).isEqualTo(200);

        assertThat(client.get("/api/v1/auth/me").status()).isEqualTo(401);
    }

    @Test
    void loginWithoutCsrfTokenIsRejected() throws Exception {
        account("maria", UserRole.MANAGER);

        mvc.perform(post("/api/v1/auth/login").session(new MockHttpSession()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("username", "maria", "password", PASSWORD))))
                .andExpect(status().is4xxClientError());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/auth/me", "/api/v1/admin/users", "/api/v1/catalog/products",
            "/api/v1/locations", "/api/v1/inventory/receipts"})
    void anonymousRequestsAreRejected(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }
}
