package com.inventory.e2e;

import org.junit.jupiter.api.Test;

class E2E03ReceiptToStockTest extends BrowserTest {

    @Test
    void managerPostsAReceiptAndSeesTheStock() {
        var location = "Depot " + unique();
        var sku = "CBL-" + unique();
        var manager = "manager-" + unique();
        signIn(Stack.ADMIN);
        createUser(manager, "Manager");
        createLocation(location);
        createProduct(sku, "50", "COIL", "100");
        signOut();
        signIn(manager);

        open("Receipts");
        choose("receipt-location", location);
        choose("line-product-0", sku);
        choose("line-packaging-0", "COIL");
        type("line-amount-0", "2");
        click(id("save-draft"));
        expectExactText(cell("receipt-" + location, "status"), "DRAFT");
        expectText(testId("receipt-" + location), sku + ": 200 METRE");

        // a draft must not change stock
        open("Stock");
        expectExactText(cell("stock-" + sku, "total"), "0");
        expectText(testId("stock-" + sku), "Low");

        open("Receipts");
        click(cell("receipt-" + location, "post"));
        click(id("confirm-action"));
        expectExactText(cell("receipt-" + location, "status"), "POSTED");

        open("Stock");
        type("stock-search", sku);
        expectExactText(cell("stock-" + sku, "total"), "200");
        expectExactText(cell("stock-" + sku, "locations"), location + ": 200");
        expectText(testId("stock-" + sku), "OK");
    }
}
