package com.inventory.e2e;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;

class E2E02CatalogAndLocationTest extends BrowserTest {
    private static final By ALERT = By.cssSelector("[role='alert']");

    @Test
    void administratorManagesAProductAndAStorageLocation() {
        var location = "Store " + unique();
        var sku = "CBL-" + unique();
        signIn(Stack.ADMIN);

        createLocation(location);
        expectExactText(cell("location-" + location, "status"), "Active");
        type("location-name", location);
        click(id("create-location"));
        expectText(ALERT, "An active location already uses this name");

        createProduct(sku, "50", "COIL", "100");
        expectText(testId("product-" + sku), "COIL × 100");
        type("product-sku", sku);
        type("product-name", "Duplicate");
        type("product-category", "Cables");
        click(id("create-product"));
        expectText(ALERT, "SKU is already in use");

        click(cell("product-" + sku, "toggle"));
        expectExactText(cell("product-" + sku, "status"), "Archived");
        click(cell("product-" + sku, "toggle"));
        expectExactText(cell("product-" + sku, "status"), "Active");

        // the change survived in the database, not just on the page
        driver.navigate().refresh();
        open("Locations");
        click(cell("location-" + location, "toggle"));
        expectExactText(cell("location-" + location, "status"), "Inactive");
        open("Products");
        expectExactText(cell("product-" + sku, "status"), "Active");
    }
}
