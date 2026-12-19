package com.inventory.inventory.dto;

import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.entity.StockDocument;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record ReceiptResponse(UUID id, DocumentStatus status, UUID locationId, String locationName,
                              UUID createdById, String createdByUsername, OffsetDateTime createdAt,
                              UUID postedById, String postedByUsername, OffsetDateTime postedAt,
                              List<ReceiptLineResponse> lines) {
    public static ReceiptResponse from(StockDocument document, List<ReceiptLineResponse> lines) {
        var location = document.getDestinationLocation();
        var creator = document.getCreatedBy();
        var poster = document.getPostedBy();
        return new ReceiptResponse(document.getId(), document.getStatus(), location.getId(), location.getName(),
                creator.getId(), creator.getUsername(), document.getCreatedAt(),
                poster == null ? null : poster.getId(), poster == null ? null : poster.getUsername(),
                document.getPostedAt(), lines);
    }
}
