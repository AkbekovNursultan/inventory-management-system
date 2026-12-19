package com.inventory.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StockQueryApiTest extends StockTestSupport {
    private static final String STOCK = "/api/v1/inventory/stock";

    @BeforeEach
    void setUp() throws Exception {
        createStockCatalog();
        var minimumTen = Map.of("sku", "PCS", "name", "Product PCS", "category", "General", "unit", "PIECE",
                "minimumQuantity", 10, "packagings", List.of(packaging("CTN", 180)));
        assertThat(admin.put("/api/v1/catalog/products/" + piece, minimumTen).status()).isEqualTo(200);
        stock(piece, location, 3);
        stock(piece, warehouse, 4);
    }

    @Test
    void reportsBalancesPerLocationTotalAndSuggestedOrder() throws Exception {
        var pieces = find(admin.get(STOCK).body(), "PCS");

        assertThat(pieces.get("totalQuantity").decimalValue()).isEqualByComparingTo("7");
        assertThat(pieces.get("belowMinimum").asBoolean()).isTrue();
        assertThat(pieces.get("suggestedOrderQuantity").decimalValue()).isEqualByComparingTo("3");
        assertThat(pieces.get("locations").size()).isEqualTo(2);
    }

    @Test
    void locationFilterNarrowsTheRowsButKeepsTheOverallTotal() throws Exception {
        var pieces = find(admin.get(STOCK + "?locationId=" + warehouse).body(), "PCS");

        assertThat(pieces.get("locations").size()).isEqualTo(1);
        assertThat(pieces.get("locations").get(0).get("quantity").decimalValue()).isEqualByComparingTo("4");
        assertThat(pieces.get("totalQuantity").decimalValue()).isEqualByComparingTo("7");
    }

    @Test
    void stockExactlyAtTheMinimumIsNotLow() throws Exception {
        assertThat(skus(admin.get(STOCK + "?belowMinimum=true").body())).containsExactly("PCS");

        stock(piece, location, 3);

        assertThat(skus(admin.get(STOCK + "?belowMinimum=true").body())).isEmpty();
    }

    @Test
    void filtersByTextAndCategoryAndHidesArchivedProducts() throws Exception {
        assertThat(skus(admin.get(STOCK).body())).containsExactly("CBL", "PCS");
        assertThat(skus(admin.get(STOCK + "?query=pc").body())).containsExactly("PCS");
        assertThat(skus(admin.get(STOCK + "?category=general").body())).containsExactly("CBL", "PCS");
        assertThat(skus(admin.get(STOCK + "?category=tools").body())).isEmpty();

        admin.patch("/api/v1/catalog/products/" + cable + "/archive", null);

        assertThat(skus(admin.get(STOCK).body())).containsExactly("PCS");
    }

    @Test
    void managersMayViewStockButAnonymousUsersMayNot() throws Exception {
        assertThat(manager("maria").get(STOCK).status()).isEqualTo(200);
        mvc.perform(MockMvcRequestBuilders.get(STOCK)).andExpect(status().isUnauthorized());
    }

    private static JsonNode find(JsonNode products, String sku) {
        for (var product : products) {
            if (product.get("sku").asText().equals(sku)) return product;
        }
        throw new AssertionError(sku + " is not listed");
    }

    private static List<String> skus(JsonNode products) {
        return products.findValuesAsText("sku");
    }
}
