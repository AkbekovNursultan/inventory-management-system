package com.inventory.inventory;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The receipt catalog plus a second location and a way to put stock on the shelves. */
abstract class StockTestSupport extends ReceiptTestSupport {
    protected static final String ISSUES = "/api/v1/inventory/issues";
    protected static final String TRANSFERS = "/api/v1/inventory/transfers";

    protected UUID warehouse;

    protected void createStockCatalog() throws Exception {
        createCatalog();
        warehouse = createLocation(admin, "Warehouse");
    }

    /** Adds stock through the real receipt workflow. */
    protected void stock(UUID product, UUID destination, Object quantity) throws Exception {
        var id = draft(admin, receipt(destination, direct(product, quantity)));
        assertThat(admin.post(RECEIPTS + "/" + id + "/post", null).status()).isEqualTo(200);
    }

    @SafeVarargs
    protected final Map<String, Object> issue(UUID source, Map<String, Object>... lines) {
        return Map.of("locationId", source, "lines", List.of(lines));
    }

    @SafeVarargs
    protected final Map<String, Object> transfer(UUID source, UUID destination, Map<String, Object>... lines) {
        return Map.of("sourceLocationId", source, "destinationLocationId", destination, "lines", List.of(lines));
    }

    protected UUID create(Client client, String path, Map<String, Object> body) throws Exception {
        var response = client.post(path, body);
        assertThat(response.status()).isEqualTo(201);
        return response.id();
    }

    protected String documentStatus(UUID id) {
        return jdbc.queryForObject("SELECT status FROM stock_document WHERE id = ?", String.class, id);
    }

    protected String auditField(String action, String field) {
        return jdbc.queryForObject("SELECT after_data->>'" + field + "' FROM audit_event WHERE action = ?",
                String.class, action);
    }
}
