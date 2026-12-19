package com.inventory.inventory;

import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.domain.UserRole;
import com.inventory.inventory.dto.ReceiptLineRequest;
import com.inventory.inventory.dto.ReceiptRequest;
import com.inventory.inventory.service.ReceiptService;
import com.inventory.locations.service.LocationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Each scenario is repeated because the interleaving differs between runs; the assertions hold for all of them. */
class ReceiptConcurrencyTest extends ReceiptTestSupport {
    private static final int THREADS = 8;

    @Autowired ReceiptService receipts;
    @Autowired LocationService locations;

    private InventoryPrincipal actor;

    @BeforeEach
    void setUp() throws Exception {
        createCatalog();
        actor = principal(account("concurrent", UserRole.ADMIN));
    }

    @RepeatedTest(3)
    void simultaneousFirstReceiptsAreAllCounted() throws Exception {
        var posts = new ArrayList<Callable<Object>>();
        for (int i = 0; i < THREADS; i++) {
            // half of the drafts list the products in reverse order to provoke lock-order problems
            var lines = i % 2 == 0 ? List.of(line(piece), line(cable)) : List.of(line(cable), line(piece));
            var id = receipts.createDraft(new ReceiptRequest(location, lines), actor).id();
            posts.add(() -> receipts.post(id, actor));
        }

        var failures = runTogether(posts);

        assertThat(failures).isEmpty();
        assertThat(balance(piece, location)).isEqualByComparingTo("8");
        assertThat(balance(cable, location)).isEqualByComparingTo("8");
    }

    @RepeatedTest(3)
    void postingOneDraftManyTimesAtOnceCountsItOnce() throws Exception {
        var id = receipts.createDraft(new ReceiptRequest(location, List.of(line(piece))), actor).id();
        var posts = new ArrayList<Callable<Object>>();
        for (int i = 0; i < THREADS; i++) posts.add(() -> receipts.post(id, actor));

        var failures = runTogether(posts);

        assertThat(failures).hasSize(THREADS - 1)
                .allSatisfy(failure -> assertThat(failure).hasMessageContaining("Only draft receipts"));
        assertThat(balance(piece, location)).isEqualByComparingTo("1");
        assertThat(auditCount("RECEIPT_POSTED")).isEqualTo(1);
    }

    @RepeatedTest(5)
    void stockNeverEndsUpInALocationDeactivatedDuringPosting() throws Exception {
        var id = receipts.createDraft(new ReceiptRequest(location, List.of(line(piece))), actor).id();

        var failures = runTogether(List.of(
                () -> receipts.post(id, actor),
                () -> locations.setActive(location, false, actor.id())));

        // exactly one of the two wins
        assertThat(failures).hasSize(1);
        var active = jdbc.queryForObject("SELECT active FROM location WHERE id = ?", Boolean.class, location);
        assertThat(balance(piece, location)).isEqualByComparingTo(active ? BigDecimal.ONE : BigDecimal.ZERO);
    }

    private ReceiptLineRequest line(UUID product) {
        return new ReceiptLineRequest(product, null, null, null, BigDecimal.ONE);
    }

    private List<Throwable> runTogether(List<Callable<Object>> tasks) throws Exception {
        var executor = Executors.newFixedThreadPool(tasks.size());
        try {
            var barrier = new CyclicBarrier(tasks.size());
            var futures = tasks.stream().map(task -> executor.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return task.call();
            })).toList();
            var failures = new ArrayList<Throwable>();
            for (var future : futures) {
                try {
                    future.get(30, TimeUnit.SECONDS);
                } catch (ExecutionException e) {
                    failures.add(e.getCause());
                }
            }
            return failures;
        } finally {
            executor.shutdownNow();
        }
    }
}
