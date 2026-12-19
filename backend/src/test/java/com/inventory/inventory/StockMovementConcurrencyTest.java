package com.inventory.inventory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class StockMovementConcurrencyTest extends StockTestSupport {

    @BeforeEach
    void setUp() throws Exception {
        createStockCatalog();
        stock(piece, location, 10);
        stock(piece, warehouse, 10);
    }

    @RepeatedTest(3)
    void competingIssuesAndTransfersCannotOversell() throws Exception {
        var requests = new ArrayList<Callable<Integer>>();
        for (int i = 0; i < 3; i++) {
            UUID issueId = create(admin, ISSUES, issue(location, direct(piece, 4)));
            UUID transferId = create(admin, TRANSFERS, transfer(location, warehouse, direct(piece, 4)));
            requests.add(() -> admin.post(ISSUES + "/" + issueId + "/post", null).status());
            requests.add(() -> admin.post(TRANSFERS + "/" + transferId + "/post", null).status());
        }

        var statuses = runTogether(requests);

        // 10 in stock covers exactly two documents of 4
        assertThat(Collections.frequency(statuses, 200)).isEqualTo(2);
        assertThat(Collections.frequency(statuses, 400)).isEqualTo(4);
        assertThat(balance(piece, location)).isEqualByComparingTo("2");
    }

    @RepeatedTest(3)
    void oppositeTransfersDoNotDeadlockOrLoseStock() throws Exception {
        var requests = new ArrayList<Callable<Integer>>();
        for (int i = 0; i < 4; i++) {
            var there = create(admin, TRANSFERS, transfer(location, warehouse, direct(piece, 2)));
            var back = create(admin, TRANSFERS, transfer(warehouse, location, direct(piece, 1)));
            requests.add(() -> admin.post(TRANSFERS + "/" + there + "/post", null).status());
            requests.add(() -> admin.post(TRANSFERS + "/" + back + "/post", null).status());
        }

        var statuses = runTogether(requests);

        assertThat(statuses).containsOnly(200);
        assertThat(balance(piece, location)).isEqualByComparingTo("6");
        assertThat(balance(piece, warehouse)).isEqualByComparingTo("14");
    }

    private List<Integer> runTogether(List<Callable<Integer>> requests) throws Exception {
        var executor = Executors.newFixedThreadPool(requests.size());
        try {
            var barrier = new CyclicBarrier(requests.size());
            var futures = requests.stream().map(request -> executor.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return request.call();
            })).toList();
            var statuses = new ArrayList<Integer>();
            for (var future : futures) statuses.add(future.get(30, TimeUnit.SECONDS));
            return statuses;
        } finally {
            executor.shutdownNow();
        }
    }
}
