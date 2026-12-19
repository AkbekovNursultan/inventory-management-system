package com.inventory.inventory;

import com.inventory.catalog.service.ProductService;
import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.domain.UserRole;
import com.inventory.inventory.service.IssueService;
import com.inventory.inventory.service.ReceiptService;
import com.inventory.inventory.service.TransferService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductArchiveTest extends StockTestSupport {
    private static final String PRODUCTS = "/api/v1/catalog/products/";
    private static final String STRANDED = """
            SELECT p.sku FROM product p JOIN stock_balance b ON b.product_id = p.id
            WHERE p.archived AND b.quantity > 0""";

    enum Movement { RECEIPT, ISSUE, TRANSFER }

    @Autowired ProductService productService;
    @Autowired ReceiptService receipts;
    @Autowired IssueService issues;
    @Autowired TransferService transfers;
    @Autowired PlatformTransactionManager transactions;

    private ExecutorService executor;
    private InventoryPrincipal actor;

    @BeforeEach
    void setUp() throws Exception {
        createStockCatalog();
        actor = principal(account("direct", UserRole.ADMIN));
        executor = Executors.newFixedThreadPool(2);
    }

    @AfterEach
    void stopThreads() {
        executor.shutdownNow();
    }

    @Test
    void stockAtAnyLocationPreventsArchiving() throws Exception {
        stock(piece, warehouse, 1);

        var response = admin.patch(PRODUCTS + piece + "/archive", null);

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.detail()).isEqualTo("A product with positive stock cannot be archived");
        assertThat(archived(piece)).isFalse();
        assertThat(auditCount("PRODUCT_ARCHIVED")).isZero();
    }

    @Test
    void aProductWhoseStockWasIssuedToZeroCanBeArchived() throws Exception {
        stock(piece, location, 5);
        assertThat(admin.post(ISSUES + "/quick", issue(location, direct(piece, 5))).status()).isEqualTo(201);

        assertThat(admin.patch(PRODUCTS + piece + "/archive", null).status()).isEqualTo(200);
        assertThat(archived(piece)).isTrue();
    }

    @Test
    void unpostedDraftsDoNotPreventArchivingAndCannotBePostedAfterwards() throws Exception {
        var id = draft(admin, receipt(location, direct(piece, 5)));

        assertThat(admin.patch(PRODUCTS + piece + "/archive", null).status()).isEqualTo(200);

        assertThat(admin.post(RECEIPTS + "/" + id + "/post", null).status()).isEqualTo(400);
        assertThat(balance(piece, location)).isEqualByComparingTo("0");
    }

    @Test
    void aProductArchivedWithStockBeforeThisRuleCanBeFoundRestoredAndEmptied() throws Exception {
        stock(piece, location, 5);
        jdbc.update("UPDATE product SET archived = TRUE WHERE id = ?", piece);
        assertThat(jdbc.queryForList(STRANDED, String.class)).containsExactly("PCS");

        assertThat(admin.patch(PRODUCTS + piece + "/restore", null).status()).isEqualTo(200);
        assertThat(admin.post(ISSUES + "/quick", issue(location, direct(piece, 5))).status()).isEqualTo(201);
        assertThat(admin.patch(PRODUCTS + piece + "/archive", null).status()).isEqualTo(200);

        assertThat(jdbc.queryForList(STRANDED, String.class)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(Movement.class)
    void archivingWaitsForAnOpenPostingAndThenSeesItsStock(Movement movement) throws Exception {
        // a receipt starts from nothing; issue and transfer leave some stock behind
        if (movement != Movement.RECEIPT) stock(piece, location, 5);
        var id = draftOf(movement);

        Future<?> archive = new TransactionTemplate(transactions).execute(status -> {
            post(movement, id);
            var pending = executor.submit(() -> productService.setArchived(piece, true, actor.id()));
            assertStillWaiting(pending);
            return pending;
        });

        assertThatThrownBy(() -> archive.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("A product with positive stock cannot be archived");
        assertThat(archived(piece)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(Movement.class)
    void postingWaitsForAnOpenArchiveAndIsThenRefused(Movement movement) throws Exception {
        var id = draftOf(movement);

        Future<?> posting = new TransactionTemplate(transactions).execute(status -> {
            productService.setArchived(piece, true, actor.id());
            var pending = executor.submit(() -> post(movement, id));
            assertStillWaiting(pending);
            return pending;
        });

        assertThatThrownBy(() -> posting.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Archived products cannot be added");
        assertThat(count("stock_balance")).isZero();
    }

    @RepeatedTest(5)
    void racingArchiveAgainstMovementsNeverStrandsStock() throws Exception {
        stock(piece, location, 5);
        // empties the source, so the archive can legitimately win once this has committed
        var issueAll = create(admin, ISSUES, issue(location, direct(piece, 5)));
        var barrier = new CyclicBarrier(2);

        var tasks = List.<Future<?>>of(
                executor.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return issues.post(issueAll, actor);
                }),
                executor.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return productService.setArchived(piece, true, actor.id());
                }));
        for (var task : tasks) {
            try {
                task.get(30, TimeUnit.SECONDS);
            } catch (ExecutionException refused) {
                assertThat(refused).hasMessageContaining("A product with positive stock cannot be archived");
            }
        }

        assertThat(documentStatus(issueAll)).isEqualTo("POSTED");
        assertThat(jdbc.queryForList(STRANDED, String.class)).isEmpty();
    }

    private UUID draftOf(Movement movement) throws Exception {
        return switch (movement) {
            case RECEIPT -> draft(admin, receipt(location, direct(piece, 2)));
            case ISSUE -> create(admin, ISSUES, issue(location, direct(piece, 2)));
            case TRANSFER -> create(admin, TRANSFERS, transfer(location, warehouse, direct(piece, 2)));
        };
    }

    private Object post(Movement movement, UUID id) {
        return switch (movement) {
            case RECEIPT -> receipts.post(id, actor);
            case ISSUE -> issues.post(id, actor);
            case TRANSFER -> transfers.post(id, actor);
        };
    }

    private static void assertStillWaiting(Future<?> task) {
        assertThatThrownBy(() -> task.get(700, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
    }

    private boolean archived(UUID product) {
        return jdbc.queryForObject("SELECT archived FROM product WHERE id = ?", Boolean.class, product);
    }
}
