package com.inventory.inventory;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransactionRollbackTest extends ReceiptTestSupport {

    @BeforeEach
    void setUp() throws Exception {
        createCatalog();
    }

    /** MockMvc rethrows what a running server would turn into a 500. */
    private static void assertAuditFailure(ThrowingCallable request) {
        assertThatThrownBy(request).hasMessageContaining("simulated audit failure");
    }

    @Test
    void auditFailureDuringPostingLeavesTheDraftAndStockUntouched() throws Exception {
        var id = draft(admin, receipt(location, cartons(1), direct(cable, 2)));
        failAuditFor("RECEIPT_POSTED");

        assertAuditFailure(() -> admin.post(RECEIPTS + "/" + id + "/post", null));

        assertThat(count("stock_balance")).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM stock_document", String.class)).isEqualTo("DRAFT");
        assertThat(jdbc.queryForObject("SELECT posted_by IS NULL AND posted_at IS NULL FROM stock_document",
                Boolean.class)).isTrue();
        assertThat(auditCount("RECEIPT_POSTED")).isZero();
    }

    @Test
    void failureOnALaterProductUndoesBalancesAlreadyUpdated() throws Exception {
        // Posting updates balances in product id order, so make the last one overflow.
        var ordered = Stream.of(piece, cable).sorted().toList();
        UUID first = ordered.get(0);
        UUID last = ordered.get(1);
        var id = draft(admin, receipt(location, direct(first, 1), direct(last, 1)));
        jdbc.update("INSERT INTO stock_balance VALUES (?, ?, 99999999999)", last, location);

        var response = admin.post(RECEIPTS + "/" + id + "/post", null);

        assertThat(response.status()).isEqualTo(400);
        assertThat(balance(first, location)).isEqualByComparingTo("0");
        assertThat(balance(last, location)).isEqualByComparingTo("99999999999");
        assertThat(jdbc.queryForObject("SELECT status FROM stock_document", String.class)).isEqualTo("DRAFT");
    }

    @Test
    void auditFailureDuringDraftCreationStoresNoDocumentOrLines() throws Exception {
        failAuditFor("RECEIPT_DRAFT_CREATED");

        assertAuditFailure(() -> admin.post(RECEIPTS, receipt(location, cartons(1))));

        assertThat(count("stock_document")).isZero();
        assertThat(count("stock_document_line")).isZero();
    }

    @Test
    void auditFailureDuringDraftEditKeepsTheOriginalLines() throws Exception {
        var id = draft(admin, receipt(location, cartons(1)));
        failAuditFor("RECEIPT_DRAFT_UPDATED");

        assertAuditFailure(() -> admin.put(RECEIPTS + "/" + id, receipt(location, direct(cable, 5))));

        assertThat(jdbc.queryForList("SELECT product_id FROM stock_document_line", UUID.class))
                .isEqualTo(List.of(piece));
    }

    @Test
    void auditFailureDuringDraftDeletionKeepsTheDraft() throws Exception {
        var id = draft(admin, receipt(location, cartons(1)));
        failAuditFor("RECEIPT_DRAFT_DELETED");

        assertAuditFailure(() -> admin.delete(RECEIPTS + "/" + id));

        assertThat(count("stock_document")).isEqualTo(1);
        assertThat(count("stock_document_line")).isEqualTo(1);
    }
}
