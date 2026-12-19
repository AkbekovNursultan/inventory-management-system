package com.inventory.inventory;

import com.inventory.support.IntegrationTest;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** A location, a product counted in pieces with 180-piece cartons, and a cable counted in metres. */
abstract class ReceiptTestSupport extends IntegrationTest {
    protected static final String RECEIPTS = "/api/v1/inventory/receipts";

    protected Client admin;
    protected UUID location;
    protected UUID piece;
    protected UUID carton;
    protected UUID cable;

    protected void createCatalog() throws Exception {
        admin = admin();
        location = createLocation(admin, "Main");
        var product = createProduct(admin, "PCS", "PIECE", List.of(packaging("CTN", 180)));
        piece = product.id();
        carton = UUID.fromString(product.body().get("packagings").get(0).get("id").asText());
        cable = createProduct(admin, "CBL", "METRE", List.of()).id();
    }

    protected Map<String, Object> cartons(int count) {
        return Map.of("productId", piece, "packagingId", carton, "packageCount", count);
    }

    protected static Map<String, Object> direct(UUID product, Object quantity) {
        return Map.of("productId", product, "quantity", quantity);
    }

    @SafeVarargs
    protected final Map<String, Object> receipt(UUID destination, Map<String, Object>... lines) {
        return Map.of("locationId", destination, "lines", List.of(lines));
    }

    protected UUID draft(Client client, Map<String, Object> body) throws Exception {
        var response = client.post(RECEIPTS, body);
        assertThat(response.status()).isEqualTo(201);
        return response.id();
    }
}
