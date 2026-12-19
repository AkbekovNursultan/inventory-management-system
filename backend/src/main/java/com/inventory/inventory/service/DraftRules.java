package com.inventory.inventory.service;

import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.domain.UserRole;
import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.entity.StockDocument;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

/** Which documents an endpoint may see, and who may change a draft. */
final class DraftRules {
    private DraftRules() {
    }

    static StockDocument requireType(Optional<StockDocument> found, DocumentType type, String notFoundMessage) {
        return found.filter(document -> document.getDocumentType() == type && !document.isReversal())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, notFoundMessage));
    }

    /** The draft check comes first, so a posted document reports a conflict to every caller. */
    static void requireEditableDraft(StockDocument document, InventoryPrincipal actor, String notDraftMessage) {
        if (document.getStatus() != DocumentStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, notDraftMessage);
        }
        if (actor.role() != UserRole.ADMIN && !document.getCreatedBy().getId().equals(actor.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the creator or an administrator may change this draft");
        }
    }
}
