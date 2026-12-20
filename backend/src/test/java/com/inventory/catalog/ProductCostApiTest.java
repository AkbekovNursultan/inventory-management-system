package com.inventory.catalog;

import com.inventory.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProductCostApiTest extends IntegrationTest {

    private static String costs(UUID productId) {
        return "/api/v1/catalog/products/" + productId + "/costs";
    }

    /** 10 CNY at 12 = 120.00 KGS; 0.5 kg x 3 USD/kg x 87.5 = 131.25 KGS. */
    private static Map<String, Object> cost() {
        return new HashMap<>(Map.of("originalAmount", 10, "originalCurrency", "CNY", "originalRate", 12,
                "massKg", 0.5, "freightCoefficient", 3, "freightCurrency", "USD", "freightRate", 87.5));
    }

    @Test
    void addsShippingByMassToTheOriginalCost() throws Exception {
        var admin = admin();
        var product = createProduct(admin, "A", "PIECE", java.util.List.of()).id();

        var saved = admin.post(costs(product), cost());

        assertThat(saved.status()).isEqualTo(201);
        assertThat(saved.body().get("originalCostKgs").decimalValue()).isEqualByComparingTo("120.00");
        assertThat(saved.body().get("shippingCostKgs").decimalValue()).isEqualByComparingTo("131.25");
        assertThat(saved.body().get("totalCostKgs").decimalValue()).isEqualByComparingTo("251.25");
        assertThat(auditCount("PRODUCT_COST_RECORDED")).isEqualTo(1);
    }

    @Test
    void keepsHistoryAndReportsTheLatestAsCurrent() throws Exception {
        var admin = admin();
        var product = createProduct(admin, "A", "PIECE", java.util.List.of()).id();
        admin.post(costs(product), cost());
        var inSom = cost();
        inSom.put("originalCurrency", "KGS");
        inSom.remove("originalRate");
        inSom.put("freightCurrency", "CNY");
        inSom.put("freightRate", 12);

        assertThat(admin.post(costs(product), inSom).status()).isEqualTo(201);

        assertThat(admin.get(costs(product)).body()).hasSize(2);
        var current = admin.get("/api/v1/catalog/product-costs").body();
        assertThat(current).hasSize(1);
        // 10 KGS + 0.5 x 3 x 12
        assertThat(current.get(0).get("totalCostKgs").decimalValue()).isEqualByComparingTo("28.00");
    }

    @Test
    void rejectsUnusableInput() throws Exception {
        var admin = admin();
        var product = createProduct(admin, "A", "PIECE", java.util.List.of()).id();
        for (var change : java.util.List.<Map.Entry<String, Object>>of(
                Map.entry("originalAmount", -1), Map.entry("massKg", -0.1), Map.entry("freightRate", 0),
                Map.entry("freightCurrency", "KGS"), Map.entry("originalCurrency", "EUR"))) {
            var body = cost();
            body.put(change.getKey(), change.getValue());
            assertThat(admin.post(costs(product), body).status()).as(change.toString()).isEqualTo(400);
        }
        var noRate = cost();
        noRate.remove("originalRate");

        assertThat(admin.post(costs(product), noRate).status()).isEqualTo(400);
        assertThat(admin.post(costs(UUID.randomUUID()), cost()).status()).isEqualTo(404);
        assertThat(count("product_cost")).isZero();
    }

    @Test
    void managersSeeCostsButCannotSetThem() throws Exception {
        var admin = admin();
        var product = createProduct(admin, "A", "PIECE", java.util.List.of()).id();
        admin.post(costs(product), cost());
        var manager = manager("employee");

        assertThat(manager.get(costs(product)).status()).isEqualTo(200);
        assertThat(manager.post(costs(product), cost()).status()).isEqualTo(403);
        assertThat(count("product_cost")).isEqualTo(1);
    }

    @Test
    void savesNothingWhenTheAuditRecordFails() throws Exception {
        var admin = admin();
        var product = createProduct(admin, "A", "PIECE", java.util.List.of()).id();
        failAuditFor("PRODUCT_COST_RECORDED");

        try {
            admin.post(costs(product), cost());
        } catch (Exception expected) {
            // MockMvc rethrows errors that a real server would answer with 500
        }

        assertThat(count("product_cost")).isZero();
    }
}
