package com.inventory.inventory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReceiptPostingApiTest extends ReceiptTestSupport {

    @BeforeEach
    void setUp() throws Exception {
        createCatalog();
    }

    @Test
    void postingConvertsPackagesAddsStockAndKeepsSourceDetails() throws Exception {
        var manager = manager("maria");
        var id = draft(manager, receipt(location,
                Map.of("productId", piece, "packagingId", carton, "packageCount", 20,
                        "sourceQuantityPerPackage", 180, "quantity", 3600),
                direct(cable, 12.345)));

        var posted = manager.post(RECEIPTS + "/" + id + "/post", null);

        assertThat(posted.status()).isEqualTo(200);
        assertThat(posted.body().get("status").asText()).isEqualTo("POSTED");
        assertThat(posted.body().get("postedByUsername").asText()).isEqualTo("maria");
        var line = posted.body().get("lines").get(0);
        assertThat(line.get("quantity").decimalValue()).isEqualByComparingTo("3600");
        assertThat(line.get("sourceQuantity").decimalValue()).isEqualByComparingTo("3600");
        assertThat(line.get("packageCode").asText()).isEqualTo("CTN");
        assertThat(line.get("packageCount").decimalValue()).isEqualByComparingTo("20");
        assertThat(line.get("sourceQuantityPerPackage").decimalValue()).isEqualByComparingTo("180");
        assertThat(line.get("packageBaseQuantity").decimalValue()).isEqualByComparingTo("180");
        assertThat(balance(piece, location)).isEqualByComparingTo("3600");
        assertThat(balance(cable, location)).isEqualByComparingTo("12.345");
        assertThat(auditCount("RECEIPT_POSTED")).isEqualTo(1);
    }

    @Test
    void linesAndLaterReceiptsForTheSameProductAccumulate() throws Exception {
        var first = draft(admin, receipt(location, cartons(1), direct(piece, 5)));
        var second = draft(admin, receipt(location, cartons(2)));

        admin.post(RECEIPTS + "/" + first + "/post", null);
        admin.post(RECEIPTS + "/" + second + "/post", null);

        assertThat(balance(piece, location)).isEqualByComparingTo("545");
    }

    @Test
    void draftKeepsTheConversionItWasEnteredWith() throws Exception {
        var id = draft(admin, receipt(location, cartons(1)));
        admin.put("/api/v1/catalog/products/" + piece,
                productBody("PCS", "PIECE", List.of(packaging("CTN", 200))));

        admin.post(RECEIPTS + "/" + id + "/post", null);

        assertThat(balance(piece, location)).isEqualByComparingTo("180");
    }

    @Test
    void aPostedReceiptCannotBePostedChangedOrDeletedAgain() throws Exception {
        var id = draft(admin, receipt(location, cartons(1)));
        admin.post(RECEIPTS + "/" + id + "/post", null);

        assertThat(admin.post(RECEIPTS + "/" + id + "/post", null).status()).isEqualTo(409);
        assertThat(admin.put(RECEIPTS + "/" + id, receipt(location, cartons(9))).status()).isEqualTo(409);
        assertThat(admin.delete(RECEIPTS + "/" + id).status()).isEqualTo(409);
        assertThat(balance(piece, location)).isEqualByComparingTo("180");
        assertThat(auditCount("RECEIPT_POSTED")).isEqualTo(1);
    }

    @Test
    void postingIsRefusedIfTheProductWasArchivedOrTheLocationClosedMeanwhile() throws Exception {
        var closed = createLocation(admin, "Closed");
        var toClosed = draft(admin, receipt(closed, cartons(1)));
        var archived = draft(admin, receipt(location, direct(cable, 1)));
        admin.patch("/api/v1/locations/" + closed + "/status", Map.of("active", false));
        admin.patch("/api/v1/catalog/products/" + cable + "/archive", null);

        assertThat(admin.post(RECEIPTS + "/" + toClosed + "/post", null).status()).isEqualTo(409);
        assertThat(admin.post(RECEIPTS + "/" + archived + "/post", null).status()).isEqualTo(400);
        assertThat(count("stock_balance")).isZero();
    }

    @Test
    void listCanBeFilteredByStatus() throws Exception {
        var posted = draft(admin, receipt(location, cartons(1)));
        draft(admin, receipt(location, cartons(2)));
        admin.post(RECEIPTS + "/" + posted + "/post", null);

        assertThat(admin.get(RECEIPTS).body().size()).isEqualTo(2);
        assertThat(admin.get(RECEIPTS + "?status=POSTED").body().size()).isEqualTo(1);
        assertThat(admin.get(RECEIPTS + "?status=DRAFT").body().size()).isEqualTo(1);
        assertThat(admin.get(RECEIPTS + "?status=NOPE").status()).isEqualTo(400);
    }
}
