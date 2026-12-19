package com.inventory.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.domain.UserRole;
import com.inventory.identity.entity.UserAccount;
import com.inventory.identity.repository.UserAccountRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Full application against a throwaway PostgreSQL container. All subclasses share one container and
 * one Spring context; every test starts from empty tables.
 */
@SpringBootTest(properties = {"app.bootstrap-admin.username=", "app.bootstrap-admin.password="})
@AutoConfigureMockMvc
public abstract class IntegrationTest {
    protected static final String PASSWORD = "test-password-123";

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected UserAccountRepository users;
    @Autowired protected PasswordEncoder passwordEncoder;

    @BeforeEach
    @AfterEach
    void resetDatabase() {
        jdbc.execute("DROP TRIGGER IF EXISTS test_failure ON audit_event");
        jdbc.execute("TRUNCATE app_user, product, location, stock_document, stock_document_line, "
                + "stock_balance, product_packaging, audit_event CASCADE");
    }

    protected UserAccount account(String username, UserRole role) {
        return users.saveAndFlush(new UserAccount(username, passwordEncoder.encode(PASSWORD), role));
    }

    protected InventoryPrincipal principal(UserAccount account) {
        return new InventoryPrincipal(account.getId(), account.getUsername(), account.getPasswordHash(),
                account.getRole(), account.isActive());
    }

    /** A client that has signed in through the real login endpoint and keeps its session. */
    protected Client loginAs(UserAccount account) throws Exception {
        var client = new Client(new MockHttpSession());
        var response = client.post("/api/v1/auth/login",
                Map.of("username", account.getUsername(), "password", PASSWORD));
        assertThat(response.status()).isEqualTo(200);
        return client;
    }

    protected Client admin() throws Exception {
        return loginAs(account("admin", UserRole.ADMIN));
    }

    protected Client manager(String username) throws Exception {
        return loginAs(account(username, UserRole.MANAGER));
    }

    public record Response(int status, JsonNode body) {
        public UUID id() {
            return UUID.fromString(body.get("id").asText());
        }

        public String detail() {
            return body.path("detail").asText();
        }
    }

    public class Client {
        private final MockHttpSession session;

        Client(MockHttpSession session) {
            this.session = session;
        }

        public Response get(String path) throws Exception {
            return send(HttpMethod.GET, path, null);
        }

        public Response post(String path, Object body) throws Exception {
            return send(HttpMethod.POST, path, body);
        }

        public Response put(String path, Object body) throws Exception {
            return send(HttpMethod.PUT, path, body);
        }

        public Response patch(String path, Object body) throws Exception {
            return send(HttpMethod.PATCH, path, body);
        }

        public Response delete(String path) throws Exception {
            return send(HttpMethod.DELETE, path, null);
        }

        private Response send(HttpMethod method, String path, Object body) throws Exception {
            var builder = request(method, path).session(session);
            if (method != HttpMethod.GET) builder.with(csrf());
            if (body != null) builder.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
            var response = mvc.perform(builder).andReturn().getResponse();
            var text = response.getContentAsString(StandardCharsets.UTF_8);
            return new Response(response.getStatus(), text.isEmpty() ? json.nullNode() : json.readTree(text));
        }
    }

    // --- fixtures and assertions shared by several test classes ---

    protected UUID createLocation(Client admin, String name) throws Exception {
        var response = admin.post("/api/v1/locations", Map.of("name", name));
        assertThat(response.status()).isEqualTo(201);
        return response.id();
    }

    protected static Map<String, Object> packaging(String code, Object baseQuantity) {
        return Map.of("code", code, "name", code + " pack", "baseQuantity", baseQuantity);
    }

    protected static Map<String, Object> productBody(String sku, String unit, List<Map<String, Object>> packagings) {
        return Map.of("sku", sku, "name", "Product " + sku, "category", "General", "unit", unit,
                "minimumQuantity", 0, "packagings", packagings);
    }

    protected Response createProduct(Client admin, String sku, String unit,
                                     List<Map<String, Object>> packagings) throws Exception {
        var response = admin.post("/api/v1/catalog/products", productBody(sku, unit, packagings));
        assertThat(response.status()).isEqualTo(201);
        return response;
    }

    protected BigDecimal balance(UUID productId, UUID locationId) {
        var rows = jdbc.queryForList("SELECT quantity FROM stock_balance WHERE product_id = ? AND location_id = ?",
                BigDecimal.class, productId, locationId);
        return rows.isEmpty() ? BigDecimal.ZERO : rows.getFirst();
    }

    protected int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    protected int auditCount(String action) {
        return jdbc.queryForObject("SELECT count(*) FROM audit_event WHERE action = ?", Integer.class, action);
    }

    /** Makes the database reject audit rows with this action, to simulate a failure late in a transaction. */
    protected void failAuditFor(String action) {
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION test_failure() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    IF NEW.action = TG_ARGV[0] THEN RAISE EXCEPTION 'simulated audit failure'; END IF;
                    RETURN NEW;
                END $$""");
        jdbc.execute("CREATE TRIGGER test_failure BEFORE INSERT ON audit_event "
                + "FOR EACH ROW EXECUTE FUNCTION test_failure('" + action + "')");
    }
}
