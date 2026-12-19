package com.inventory.inventory;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IssueApiTest extends StockTestSupport {

    @BeforeEach
    void setUp() throws Exception {
        createStockCatalog();
        stock(piece, location, 500);
        stock(cable, location, 10);
    }

    @Test
    void draftsDoNotChangeStockWhenCreatedEditedOrDeleted() throws Exception {
        var id = create(admin, ISSUES, issue(location, cartons(1)));
        assertThat(admin.put(ISSUES + "/" + id, issue(location, direct(cable, 4), direct(piece, 7))).status())
                .isEqualTo(200);
        assertThat(balance(piece, location)).isEqualByComparingTo("500");
        assertThat(balance(cable, location)).isEqualByComparingTo("10");

        assertThat(admin.delete(ISSUES + "/" + id).status()).isEqualTo(204);

        assertThat(admin.get(ISSUES + "/" + id).status()).isEqualTo(404);
        assertThat(balance(piece, location)).isEqualByComparingTo("500");
        assertThat(auditCount("ISSUE_DRAFT_DELETED")).isEqualTo(1);
    }

    @Test
    void postingConvertsPackagesAndSubtractsStock() throws Exception {
        var id = create(admin, ISSUES, issue(location, cartons(2), direct(cable, 2.5)));

        var posted = admin.post(ISSUES + "/" + id + "/post", null);

        assertThat(posted.status()).isEqualTo(200);
        var line = posted.body().get("lines").get(0);
        assertThat(line.get("quantity").decimalValue()).isEqualByComparingTo("360");
        assertThat(line.get("packageCode").asText()).isEqualTo("CTN");
        assertThat(line.get("packageCount").decimalValue()).isEqualByComparingTo("2");
        assertThat(line.get("packageBaseQuantity").decimalValue()).isEqualByComparingTo("180");
        assertThat(balance(piece, location)).isEqualByComparingTo("140");
        assertThat(balance(cable, location)).isEqualByComparingTo("7.5");
        assertThat(auditCount("ISSUE_POSTED")).isEqualTo(1);
    }

    @Test
    void theExactBalanceCanBeIssued() throws Exception {
        var id = create(admin, ISSUES, issue(location, direct(cable, 10)));

        assertThat(admin.post(ISSUES + "/" + id + "/post", null).status()).isEqualTo(200);

        assertThat(balance(cable, location)).isEqualByComparingTo("0");
    }

    @Test
    void shortageOnOneLineLeavesEveryBalanceAndTheDraftUnchanged() throws Exception {
        var id = create(admin, ISSUES, issue(location, direct(piece, 100), direct(cable, 10.001)));

        var response = admin.post(ISSUES + "/" + id + "/post", null);

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.detail()).contains("Insufficient stock");
        assertThat(balance(piece, location)).isEqualByComparingTo("500");
        assertThat(balance(cable, location)).isEqualByComparingTo("10");
        assertThat(documentStatus(id)).isEqualTo("DRAFT");
        assertThat(auditCount("ISSUE_POSTED")).isZero();
    }

    @Test
    void repeatedLinesForOneProductAreCheckedTogether() throws Exception {
        var id = create(admin, ISSUES, issue(location, direct(cable, 6), direct(cable, 6)));

        assertThat(admin.post(ISSUES + "/" + id + "/post", null).status()).isEqualTo(400);

        assertThat(balance(cable, location)).isEqualByComparingTo("10");
    }

    @Test
    void issuingFromALocationThatNeverHeldTheProductIsRefused() throws Exception {
        var id = create(admin, ISSUES, issue(warehouse, direct(piece, 1)));

        assertThat(admin.post(ISSUES + "/" + id + "/post", null).status()).isEqualTo(400);

        assertThat(balance(piece, warehouse)).isEqualByComparingTo("0");
    }

    @Test
    void aPostedIssueCannotBeChangedAgain() throws Exception {
        var id = create(admin, ISSUES, issue(location, direct(piece, 1)));
        admin.post(ISSUES + "/" + id + "/post", null);

        assertThat(admin.post(ISSUES + "/" + id + "/post", null).status()).isEqualTo(409);
        assertThat(admin.put(ISSUES + "/" + id, issue(location, direct(piece, 2))).status()).isEqualTo(409);
        assertThat(admin.delete(ISSUES + "/" + id).status()).isEqualTo(409);
        assertThat(balance(piece, location)).isEqualByComparingTo("499");
    }

    @Test
    void quickIssuePostsOneLineImmediately() throws Exception {
        var response = manager("maria").post(ISSUES + "/quick", issue(location, direct(piece, 20)));

        assertThat(response.status()).isEqualTo(201);
        assertThat(response.body().get("status").asText()).isEqualTo("POSTED");
        assertThat(balance(piece, location)).isEqualByComparingTo("480");
    }

    @Test
    void failedQuickIssueLeavesNoDraftBehind() throws Exception {
        var documents = count("stock_document");

        assertThat(admin.post(ISSUES + "/quick", issue(location, direct(piece, 501))).status()).isEqualTo(400);
        assertThat(admin.post(ISSUES + "/quick", issue(location, direct(piece, 1), direct(cable, 1))).status())
                .isEqualTo(400);

        assertThat(count("stock_document")).isEqualTo(documents);
        assertThat(auditCount("ISSUE_DRAFT_CREATED")).isZero();
        assertThat(balance(piece, location)).isEqualByComparingTo("500");
    }

    @Test
    void onlyTheCreatorOrAnAdministratorMayChangeADraft() throws Exception {
        var creator = manager("creator");
        var other = manager("other");
        var id = create(creator, ISSUES, issue(location, direct(piece, 1)));

        assertThat(other.put(ISSUES + "/" + id, issue(location, direct(piece, 2))).status()).isEqualTo(403);
        assertThat(other.delete(ISSUES + "/" + id).status()).isEqualTo(403);
        assertThat(other.post(ISSUES + "/" + id + "/post", null).status()).isEqualTo(403);
        assertThat(admin.post(ISSUES + "/" + id + "/post", null).status()).isEqualTo(200);
    }

    @Test
    void invalidLinesAreRejected() throws Exception {
        List<Map<String, Object>> invalid = List.of(
                direct(piece, 1.5), direct(piece, 0), direct(piece, -1), Map.of("productId", piece),
                Map.of("productId", piece, "packagingId", carton, "packageCount", 1, "quantity", 181),
                Map.of("productId", cable, "packagingId", carton, "packageCount", 1),
                Map.of("productId", piece, "packageCount", 1, "quantity", 1));

        for (var line : invalid) {
            assertThat(admin.post(ISSUES, issue(location, line)).status()).as("line %s", line).isEqualTo(400);
        }
        assertThat(admin.post(ISSUES, issue(location)).status()).isEqualTo(400);
    }

    @Test
    void documentsAreOnlyVisibleThroughTheirOwnEndpoint() throws Exception {
        var id = create(admin, ISSUES, issue(location, direct(piece, 1)));

        assertThat(admin.get(RECEIPTS + "/" + id).status()).isEqualTo(404);
        assertThat(admin.post(RECEIPTS + "/" + id + "/post", null).status()).isEqualTo(404);
        assertThat(admin.get(TRANSFERS + "/" + id).status()).isEqualTo(404);
        assertThat(admin.get(ISSUES).body().size()).isEqualTo(1);
    }

    @Test
    void anonymousRequestsAreRejected() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get(ISSUES)).andExpect(status().isUnauthorized());
    }

    @Test
    void auditFailureUndoesThePosting() throws Exception {
        var id = create(admin, ISSUES, issue(location, direct(piece, 1)));
        failAuditFor("ISSUE_POSTED");

        ThrowingCallable post = () -> admin.post(ISSUES + "/" + id + "/post", null);

        assertThatThrownBy(post).hasMessageContaining("simulated audit failure");
        assertThat(balance(piece, location)).isEqualByComparingTo("500");
        assertThat(documentStatus(id)).isEqualTo("DRAFT");
    }

    @Test
    void auditRecordsStoreReadableTimestamps() throws Exception {
        UUID id = create(admin, ISSUES, issue(location, direct(piece, 1)));
        admin.post(ISSUES + "/" + id + "/post", null);

        assertThat(auditField("ISSUE_POSTED", "createdAt")).matches("\\d{4}-\\d{2}-\\d{2}T.*");
        assertThat(auditField("ISSUE_POSTED", "postedAt")).matches("\\d{4}-\\d{2}-\\d{2}T.*");
    }
}
