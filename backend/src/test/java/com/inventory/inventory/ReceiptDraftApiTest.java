package com.inventory.inventory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReceiptDraftApiTest extends ReceiptTestSupport {

    @BeforeEach
    void setUp() throws Exception {
        createCatalog();
    }

    @Test
    void draftsDoNotChangeStockWhenCreatedEditedOrDeleted() throws Exception {
        var id = draft(admin, receipt(location, cartons(2)));
        assertThat(count("stock_balance")).isZero();

        assertThat(admin.put(RECEIPTS + "/" + id, receipt(location, cartons(3), direct(cable, 1.5))).status())
                .isEqualTo(200);
        assertThat(count("stock_balance")).isZero();
        assertThat(count("stock_document_line")).isEqualTo(2);

        assertThat(admin.delete(RECEIPTS + "/" + id).status()).isEqualTo(204);
        assertThat(count("stock_balance")).isZero();
    }

    @Test
    void deletingADraftRemovesItAndItsLinesButKeepsTheAuditRecord() throws Exception {
        var id = draft(admin, receipt(location, cartons(1), cartons(2)));

        assertThat(admin.delete(RECEIPTS + "/" + id).status()).isEqualTo(204);

        assertThat(admin.get(RECEIPTS + "/" + id).status()).isEqualTo(404);
        assertThat(count("stock_document")).isZero();
        assertThat(count("stock_document_line")).isZero();
        assertThat(jdbc.queryForObject("SELECT jsonb_array_length(before_data->'lines') FROM audit_event "
                + "WHERE action = 'RECEIPT_DRAFT_DELETED'", Integer.class)).isEqualTo(2);
    }

    @Test
    void onlyTheCreatorOrAnAdministratorMayChangeADraft() throws Exception {
        var creator = manager("creator");
        var other = manager("other");
        var id = draft(creator, receipt(location, cartons(1)));

        assertThat(other.get(RECEIPTS + "/" + id).status()).isEqualTo(200);
        assertThat(other.put(RECEIPTS + "/" + id, receipt(location, cartons(2))).status()).isEqualTo(403);
        assertThat(other.delete(RECEIPTS + "/" + id).status()).isEqualTo(403);
        assertThat(other.post(RECEIPTS + "/" + id + "/post", null).status()).isEqualTo(403);
        assertThat(count("stock_balance")).isZero();

        assertThat(creator.put(RECEIPTS + "/" + id, receipt(location, cartons(2))).status()).isEqualTo(200);
        assertThat(admin.put(RECEIPTS + "/" + id, receipt(location, cartons(3))).status()).isEqualTo(200);
    }

    @Test
    void invalidLinesAreRejectedAndNothingIsStored() throws Exception {
        List<Map<String, Object>> invalid = List.of(
                Map.of("productId", piece, "packagingId", carton, "packageCount", 2, "quantity", 361),
                Map.of("productId", piece, "packagingId", carton, "packageCount", 2, "sourceQuantityPerPackage", 100),
                Map.of("productId", piece, "packagingId", carton, "packageCount", 1.5),
                Map.of("productId", piece, "packagingId", carton, "packageCount", 0),
                Map.of("productId", piece, "packagingId", carton),
                Map.of("productId", piece, "packageCount", 2, "quantity", 5),
                Map.of("productId", cable, "packagingId", carton, "packageCount", 1),
                direct(piece, 1.5),
                direct(piece, -1),
                direct(cable, 1.2345),
                Map.of("productId", piece));

        for (var line : invalid) {
            var response = admin.post(RECEIPTS, receipt(location, line));
            assertThat(response.status()).as("line %s", line).isEqualTo(400);
        }
        assertThat(admin.post(RECEIPTS, receipt(location)).status()).isEqualTo(400);
        assertThat(admin.post(RECEIPTS, receipt(location, direct(UUID.randomUUID(), 1))).status()).isEqualTo(404);
        assertThat(count("stock_document")).isZero();
    }

    @Test
    void archivedProductsAndInactiveLocationsCannotBeUsed() throws Exception {
        var closed = createLocation(admin, "Closed");
        admin.patch("/api/v1/locations/" + closed + "/status", Map.of("active", false));
        admin.patch("/api/v1/catalog/products/" + cable + "/archive", null);

        assertThat(admin.post(RECEIPTS, receipt(closed, cartons(1))).status()).isEqualTo(400);
        assertThat(admin.post(RECEIPTS, receipt(location, direct(cable, 1))).status()).isEqualTo(400);
    }
}
