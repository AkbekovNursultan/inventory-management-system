package com.inventory.inventory;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TransferApiTest extends StockTestSupport {

    @BeforeEach
    void setUp() throws Exception {
        createStockCatalog();
        stock(piece, location, 500);
        stock(cable, location, 10);
    }

    @Test
    void draftsDoNotChangeStockWhenCreatedEditedOrDeleted() throws Exception {
        var id = create(admin, TRANSFERS, transfer(location, warehouse, cartons(1)));
        assertThat(admin.put(TRANSFERS + "/" + id, transfer(location, warehouse, direct(cable, 4))).status())
                .isEqualTo(200);
        assertThat(admin.delete(TRANSFERS + "/" + id).status()).isEqualTo(204);

        assertThat(balance(piece, location)).isEqualByComparingTo("500");
        assertThat(balance(cable, location)).isEqualByComparingTo("10");
        assertThat(balance(piece, warehouse)).isEqualByComparingTo("0");
        assertThat(auditCount("TRANSFER_DRAFT_DELETED")).isEqualTo(1);
    }

    @Test
    void postingMovesStockBetweenLocationsWithoutChangingTheTotal() throws Exception {
        var id = create(admin, TRANSFERS, transfer(location, warehouse, cartons(2), direct(cable, 2.5)));

        var posted = admin.post(TRANSFERS + "/" + id + "/post", null);

        assertThat(posted.status()).isEqualTo(200);
        assertThat(posted.body().get("sourceLocationName").asText()).isEqualTo("Main");
        assertThat(posted.body().get("destinationLocationName").asText()).isEqualTo("Warehouse");
        assertThat(balance(piece, location)).isEqualByComparingTo("140");
        assertThat(balance(piece, warehouse)).isEqualByComparingTo("360");
        assertThat(balance(cable, location)).isEqualByComparingTo("7.5");
        assertThat(balance(cable, warehouse)).isEqualByComparingTo("2.5");
        assertThat(auditCount("TRANSFER_POSTED")).isEqualTo(1);
    }

    @Test
    void shortageOnOneLineMovesNothing() throws Exception {
        var id = create(admin, TRANSFERS, transfer(location, warehouse, direct(piece, 100), direct(cable, 11)));

        var response = admin.post(TRANSFERS + "/" + id + "/post", null);

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.detail()).contains("Insufficient stock");
        assertThat(balance(piece, location)).isEqualByComparingTo("500");
        assertThat(balance(piece, warehouse)).isEqualByComparingTo("0");
        assertThat(count("stock_balance")).isEqualTo(2);
        assertThat(documentStatus(id)).isEqualTo("DRAFT");
    }

    @Test
    void sourceAndDestinationMustDiffer() throws Exception {
        assertThat(admin.post(TRANSFERS, transfer(location, location, direct(piece, 1))).status()).isEqualTo(400);

        var id = create(admin, TRANSFERS, transfer(location, warehouse, direct(piece, 1)));
        assertThat(admin.put(TRANSFERS + "/" + id, transfer(warehouse, warehouse, direct(piece, 1))).status())
                .isEqualTo(400);
    }

    @Test
    void aClosedLocationBlocksCreationAndPosting() throws Exception {
        var id = create(admin, TRANSFERS, transfer(location, warehouse, direct(piece, 1)));
        admin.patch("/api/v1/locations/" + warehouse + "/status", Map.of("active", false));

        assertThat(admin.post(TRANSFERS + "/" + id + "/post", null).status()).isBetween(400, 409);
        assertThat(admin.post(TRANSFERS, transfer(location, warehouse, direct(piece, 1))).status()).isEqualTo(400);
        assertThat(balance(piece, location)).isEqualByComparingTo("500");
    }

    @Test
    void aPostedTransferCannotBeChangedAgain() throws Exception {
        var id = create(admin, TRANSFERS, transfer(location, warehouse, direct(piece, 1)));
        admin.post(TRANSFERS + "/" + id + "/post", null);

        assertThat(admin.post(TRANSFERS + "/" + id + "/post", null).status()).isEqualTo(409);
        assertThat(admin.delete(TRANSFERS + "/" + id).status()).isEqualTo(409);
        assertThat(balance(piece, warehouse)).isEqualByComparingTo("1");
    }

    @Test
    void onlyTheCreatorOrAnAdministratorMayChangeADraft() throws Exception {
        var creator = manager("creator");
        var other = manager("other");
        var id = create(creator, TRANSFERS, transfer(location, warehouse, direct(piece, 1)));

        assertThat(other.put(TRANSFERS + "/" + id, transfer(location, warehouse, direct(piece, 2))).status())
                .isEqualTo(403);
        assertThat(other.delete(TRANSFERS + "/" + id).status()).isEqualTo(403);
        assertThat(other.post(TRANSFERS + "/" + id + "/post", null).status()).isEqualTo(403);
        assertThat(creator.post(TRANSFERS + "/" + id + "/post", null).status()).isEqualTo(200);
    }

    @Test
    void anonymousRequestsAreRejected() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get(TRANSFERS)).andExpect(status().isUnauthorized());
    }

    @Test
    void auditFailureUndoesBothSidesOfThePosting() throws Exception {
        var id = create(admin, TRANSFERS, transfer(location, warehouse, direct(piece, 1)));
        failAuditFor("TRANSFER_POSTED");

        ThrowingCallable post = () -> admin.post(TRANSFERS + "/" + id + "/post", null);

        assertThatThrownBy(post).hasMessageContaining("simulated audit failure");
        assertThat(balance(piece, location)).isEqualByComparingTo("500");
        assertThat(balance(piece, warehouse)).isEqualByComparingTo("0");
        assertThat(documentStatus(id)).isEqualTo("DRAFT");
    }

    @Test
    void auditRecordsStoreReadableTimestamps() throws Exception {
        var id = create(admin, TRANSFERS, transfer(location, warehouse, direct(piece, 1)));
        admin.post(TRANSFERS + "/" + id + "/post", null);

        assertThat(auditField("TRANSFER_POSTED", "createdAt")).matches("\\d{4}-\\d{2}-\\d{2}T.*");
        assertThat(auditField("TRANSFER_POSTED", "postedAt")).matches("\\d{4}-\\d{2}-\\d{2}T.*");
    }
}
