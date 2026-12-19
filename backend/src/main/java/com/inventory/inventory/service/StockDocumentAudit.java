package com.inventory.inventory.service;

import com.inventory.audit.service.AuditService;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.entity.StockDocument;
import com.inventory.inventory.entity.StockDocumentLine;
import com.inventory.locations.entity.StorageLocation;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Snapshots of stock documents and the audit events that carry them. */
@Component
class StockDocumentAudit {
    private final AuditService auditService;

    StockDocumentAudit(AuditService auditService) {
        this.auditService = auditService;
    }

    void record(UUID actorId, String action, UUID documentId, Map<String, Object> before, Map<String, Object> after) {
        auditService.record(actorId, action, "STOCK_DOCUMENT", documentId, before, after);
    }

    /** Takes a copy of the current state, so call it before changing a document to capture "before". */
    Map<String, Object> snapshot(StockDocument document, List<StockDocumentLine> lines) {
        var state = new LinkedHashMap<String, Object>();
        state.put("type", document.getDocumentType().name());
        state.put("status", document.getStatus().name());
        switch (document.getDocumentType()) {
            case RECEIPT -> putLocation(state, "location", document.getDestinationLocation());
            case ISSUE -> putLocation(state, "location", document.getSourceLocation());
            default -> {
                putLocation(state, "sourceLocation", document.getSourceLocation());
                putLocation(state, "destinationLocation", document.getDestinationLocation());
            }
        }
        state.put("createdBy", document.getCreatedBy().getUsername());
        state.put("createdAt", Objects.toString(document.getCreatedAt(), null));
        state.put("postedBy", document.getPostedBy() == null ? null : document.getPostedBy().getUsername());
        state.put("postedAt", Objects.toString(document.getPostedAt(), null));
        var withSource = document.getDocumentType() == DocumentType.RECEIPT;
        state.put("lines", lines.stream().map(line -> lineSnapshot(line, withSource)).toList());
        return state;
    }

    private void putLocation(Map<String, Object> state, String prefix, StorageLocation location) {
        state.put(prefix + "Id", location.getId());
        state.put(prefix + "Name", location.getName());
    }

    private Map<String, Object> lineSnapshot(StockDocumentLine line, boolean withSource) {
        var snapshot = new LinkedHashMap<String, Object>();
        snapshot.put("lineNumber", line.getLineNumber());
        snapshot.put("productId", line.getProduct().getId());
        snapshot.put("sku", line.getProduct().getSku());
        snapshot.put("quantity", line.getQuantity());
        snapshot.put("unit", line.getProduct().getUnit().name());
        snapshot.put("packageCode", line.getPackageCodeSnapshot());
        snapshot.put("packageName", line.getPackageNameSnapshot());
        snapshot.put("packageCount", line.getPackageCount());
        snapshot.put("packageBaseQuantity", line.getPackageBaseQuantity());
        if (withSource) {
            snapshot.put("sourceQuantity", line.getSourceQuantity());
            snapshot.put("sourceUnit", line.getSourceUnit());
            snapshot.put("sourceQuantityPerPackage", line.getSourceQuantityPerPackage());
        }
        return snapshot;
    }
}
