package com.inventory.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.inventory.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ProductApiTest extends IntegrationTest {
    private static final String PRODUCTS = "/api/v1/catalog/products";

    @Test
    void createsAProductWithNormalisedPackagingAndAnAuditEvent() throws Exception {
        var created = createProduct(admin(), "CBL-1", "METRE", List.of(packaging("coil", 100.5)));

        var pack = created.body().get("packagings").get(0);
        assertThat(pack.get("code").asText()).isEqualTo("COIL");
        assertThat(pack.get("baseQuantity").decimalValue()).isEqualByComparingTo("100.5");
        assertThat(auditCount("PRODUCT_CREATED")).isEqualTo(1);
    }

    @Test
    void skuMustBeUniqueOnCreateAndUpdate() throws Exception {
        var admin = admin();
        createProduct(admin, "A", "PIECE", List.of());
        var second = createProduct(admin, "B", "PIECE", List.of());

        assertThat(admin.post(PRODUCTS, productBody("A", "PIECE", List.of())).status()).isEqualTo(409);
        assertThat(admin.put(PRODUCTS + "/" + second.id(), productBody("A", "PIECE", List.of())).status())
                .isEqualTo(409);
    }

    @Test
    void invalidProductsAreRejectedAndNotStored() throws Exception {
        var admin = admin();

        assertThat(admin.post(PRODUCTS, productBody(" ", "PIECE", List.of())).status()).isEqualTo(400);
        assertThat(admin.post(PRODUCTS, productBody("A", "LITRE", List.of())).status()).isEqualTo(400);
        assertThat(admin.post(PRODUCTS, productBody("A", "PIECE", List.of(packaging("box", 1.5)))).status())
                .isEqualTo(400);
        assertThat(admin.post(PRODUCTS, productBody("A", "PIECE", List.of(packaging("box", 0)))).status())
                .isEqualTo(400);
        assertThat(admin.post(PRODUCTS, productBody("A", "PIECE",
                List.of(packaging("box", 1), packaging("BOX", 2)))).status()).isEqualTo(400);
        assertThat(count("product")).isZero();
        assertThat(count("product_packaging")).isZero();
    }

    @Test
    void removedPackagingIsDeactivatedRatherThanDeleted() throws Exception {
        var admin = admin();
        var product = createProduct(admin, "A", "PIECE", List.of(packaging("box", 10)));

        var updated = admin.put(PRODUCTS + "/" + product.id(), productBody("A", "PIECE", List.of()));

        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.body().get("packagings").size()).isZero();
        assertThat(jdbc.queryForObject("SELECT active FROM product_packaging", Boolean.class)).isFalse();
    }

    @Test
    void archivedProductsAreHiddenUnlessRequestedAndCanBeRestored() throws Exception {
        var admin = admin();
        var id = createProduct(admin, "A", "PIECE", List.of()).id();

        admin.patch(PRODUCTS + "/" + id + "/archive", null);
        assertThat(skus(admin.get(PRODUCTS).body())).isEmpty();
        assertThat(skus(admin.get(PRODUCTS + "?includeArchived=true").body())).containsExactly("A");

        admin.patch(PRODUCTS + "/" + id + "/restore", null);
        assertThat(skus(admin.get(PRODUCTS).body())).containsExactly("A");
    }

    @ParameterizedTest(name = "list with [{0}] returns [{1}]")
    @CsvSource(delimiter = ';', value = {
            "''; AB-1,CD-2",
            "?q=ab; AB-1",
            "?q=product; AB-1,CD-2",
            "?category=tools; CD-2",
            "?q=cd&category=Tools; CD-2",
            "?q=ab&category=Tools; ''",
    })
    void searchesByTextAndCategory(String query, String expected) throws Exception {
        var admin = admin();
        createProduct(admin, "AB-1", "PIECE", List.of());
        admin.post(PRODUCTS, Map.of("sku", "CD-2", "name", "Product CD-2", "category", "Tools", "unit", "PIECE",
                "minimumQuantity", 0, "packagings", List.of()));

        var response = admin.get(PRODUCTS + query);

        assertThat(response.status()).isEqualTo(200);
        assertThat(String.join(",", skus(response.body()))).isEqualTo(expected);
    }

    @Test
    void managerMayReadButNotChangeTheCatalog() throws Exception {
        var id = createProduct(admin(), "A", "PIECE", List.of()).id();
        var manager = manager("maria");

        assertThat(manager.get(PRODUCTS).status()).isEqualTo(200);
        assertThat(manager.get(PRODUCTS + "/" + id).status()).isEqualTo(200);
        assertThat(manager.post(PRODUCTS, productBody("B", "PIECE", List.of())).status()).isEqualTo(403);
        assertThat(manager.put(PRODUCTS + "/" + id, productBody("B", "PIECE", List.of())).status()).isEqualTo(403);
        assertThat(manager.patch(PRODUCTS + "/" + id + "/archive", null).status()).isEqualTo(403);
        assertThat(manager.patch(PRODUCTS + "/" + id + "/restore", null).status()).isEqualTo(403);
    }

    @Test
    void unitCannotChangeOnceTheProductIsOnADocument() throws Exception {
        var admin = admin();
        var location = createLocation(admin, "Main");
        var id = createProduct(admin, "A", "METRE", List.of()).id();
        admin.post("/api/v1/inventory/receipts",
                Map.of("locationId", location, "lines", List.of(Map.of("productId", id, "quantity", 1))));

        var response = admin.put(PRODUCTS + "/" + id, productBody("A", "PIECE", List.of()));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.detail()).contains("base unit cannot change");
    }

    private List<String> skus(JsonNode products) {
        return products.findValuesAsText("sku");
    }
}
