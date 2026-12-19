package com.inventory.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Pins the observable behaviour that receipts, issues and transfers share, and where they differ. */
class MovementContractTest extends StockTestSupport {

    enum Movement {
        RECEIPT("Receipt", "receipts"), ISSUE("Issue", "issues"), TRANSFER("Transfer", "transfers");

        final String label;
        final String path;

        Movement(String label, String resource) {
            this.label = label;
            this.path = "/api/v1/inventory/" + resource;
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        createStockCatalog();
        stock(piece, location, 1000);
        jdbc.execute("DELETE FROM audit_event");
    }

    private Map<String, Object> body(Movement movement, Map<String, Object> line) {
        return switch (movement) {
            case RECEIPT -> receipt(location, line);
            case ISSUE -> issue(location, line);
            case TRANSFER -> transfer(location, warehouse, line);
        };
    }

    @ParameterizedTest
    @EnumSource(Movement.class)
    void packagedLinesAreStoredWithTheSameConversionDetails(Movement movement) throws Exception {
        var line = Map.<String, Object>of("productId", piece, "packagingId", carton, "packageCount", 2,
                "sourceQuantityPerPackage", 180, "quantity", 360);

        var id = create(admin, movement.path, body(movement, line));

        var stored = jdbc.queryForMap("SELECT * FROM stock_document_line WHERE document_id = ?", id);
        assertThat(stored.get("quantity").toString()).isEqualTo("360.000");
        assertThat(stored.get("source_quantity").toString()).isEqualTo("360.000");
        assertThat(stored.get("source_unit")).isEqualTo("PIECE");
        assertThat(stored.get("package_code_snapshot")).isEqualTo("CTN");
        assertThat(stored.get("package_name_snapshot")).isEqualTo("CTN pack");
        assertThat(stored.get("package_count").toString()).isEqualTo("2.000");
        assertThat(stored.get("source_quantity_per_package").toString()).isEqualTo("180.000");
        assertThat(stored.get("package_base_quantity").toString()).isEqualTo("180.000");
    }

    @ParameterizedTest
    @EnumSource(Movement.class)
    void lineErrorsKeepTheirStatusAndWording(Movement movement) throws Exception {
        expect(movement, Map.of("productId", piece), 400, movement.label + " quantity must be positive");
        expect(movement, Map.of("productId", piece, "packageCount", 1), 400,
                "Package count and per-package quantity require a packaging selection");
        expect(movement, Map.of("productId", piece, "packagingId", carton), 400,
                "Package count must be a positive whole number");
        expect(movement, Map.of("productId", piece, "packagingId", UUID.randomUUID(), "packageCount", 1), 400,
                "The selected packaging is not active for this product");
        expect(movement, Map.of("productId", piece, "packagingId", carton, "packageCount", 1,
                "sourceQuantityPerPackage", 5), 400, "Source per-package quantity does not match the catalog conversion");
        expect(movement, Map.of("productId", piece, "packagingId", carton, "packageCount", 1, "quantity", 5), 400,
                "Source total quantity does not match package count and conversion");
        expect(movement, direct(UUID.randomUUID(), 1), 404, "Product not found");
        // an oversize conversion that also disagrees with the total: receipts report the size first
        expect(movement, Map.of("productId", piece, "packagingId", carton, "packageCount", 99999999999L,
                "quantity", 1), 400, movement == Movement.RECEIPT
                ? "Quantity is too large: at most 11 digits before the decimal point"
                : "Source total quantity does not match package count and conversion");
        assertThat(count("audit_event")).isZero();
    }

    private void expect(Movement movement, Map<String, Object> line, int status, String detail) throws Exception {
        var response = admin.post(movement.path, body(movement, line));
        assertThat(response.status()).as("line %s", line).isEqualTo(status);
        assertThat(response.detail()).isEqualTo(detail);
    }

    @ParameterizedTest
    @EnumSource(Movement.class)
    void documentErrorsKeepTheirStatusAndWording(Movement movement) throws Exception {
        var other = manager("other");
        var id = create(admin, movement.path, body(movement, direct(piece, 1)));
        var missing = movement.path + "/" + UUID.randomUUID();

        assertThat(admin.get(missing).detail()).isEqualTo(movement.label + " not found");
        assertThat(admin.delete(missing).detail()).isEqualTo(movement.label + " not found");
        var forbidden = other.delete(movement.path + "/" + id);
        assertThat(forbidden.status()).isEqualTo(403);
        assertThat(forbidden.detail()).isEqualTo("Only the creator or an administrator may change this draft");

        admin.post(movement.path + "/" + id + "/post", null);
        var again = admin.post(movement.path + "/" + id + "/post", null);
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.detail()).isEqualTo("Only draft " + movement.path.substring(movement.path.lastIndexOf('/') + 1)
                + " can be changed or posted");
    }

    @ParameterizedTest
    @EnumSource(Movement.class)
    void auditEventsKeepTheirActionsAndShape(Movement movement) throws Exception {
        var id = create(admin, movement.path, body(movement, cartons(1)));
        admin.put(movement.path + "/" + id, body(movement, cartons(2)));
        admin.post(movement.path + "/" + id + "/post", null);
        var deleted = create(admin, movement.path, body(movement, cartons(1)));
        admin.delete(movement.path + "/" + deleted);

        var header = new ArrayList<>(List.of("type", "status", "createdBy", "createdAt", "postedBy", "postedAt",
                "lines"));
        header.addAll(movement == Movement.TRANSFER
                ? List.of("sourceLocationId", "sourceLocationName", "destinationLocationId", "destinationLocationName")
                : List.of("locationId", "locationName"));
        var line = new ArrayList<>(List.of("lineNumber", "productId", "sku", "quantity", "unit", "packageCode",
                "packageName", "packageCount", "packageBaseQuantity"));
        if (movement == Movement.RECEIPT) {
            line.addAll(List.of("sourceQuantity", "sourceUnit", "sourceQuantityPerPackage"));
        }

        for (var expected : List.of(
                new String[]{"DRAFT_CREATED", "after_data"}, new String[]{"DRAFT_UPDATED", "before_data"},
                new String[]{"DRAFT_UPDATED", "after_data"}, new String[]{"POSTED", "before_data"},
                new String[]{"POSTED", "after_data"}, new String[]{"DRAFT_DELETED", "before_data"})) {
            var action = movement.name() + "_" + expected[0];
            var data = json.readTree(jdbc.queryForList("SELECT " + expected[1] + "::text FROM audit_event "
                    + "WHERE action = ? AND entity_type = 'STOCK_DOCUMENT' ORDER BY occurred_at",
                    String.class, action).getFirst());
            assertThat(names(data)).as(action).containsExactlyInAnyOrderElementsOf(header);
            assertThat(names(data.get("lines").get(0))).as(action).containsExactlyInAnyOrderElementsOf(line);
            assertThat(data.get("type").asText()).isEqualTo(movement.name());
        }
        assertThat(count("audit_event")).isEqualTo(5);
    }

    private static Set<String> names(JsonNode node) {
        var names = new java.util.HashSet<String>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }
}
