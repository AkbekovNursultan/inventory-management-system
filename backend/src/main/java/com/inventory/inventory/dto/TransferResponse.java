package com.inventory.inventory.dto;

import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.entity.StockDocument;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record TransferResponse(UUID id, DocumentStatus status,
                              UUID sourceLocationId, String sourceLocationName,
                              UUID destinationLocationId, String destinationLocationName,
                              UUID createdById, String createdByUsername, OffsetDateTime createdAt,
                              UUID postedById, String postedByUsername, OffsetDateTime postedAt,
                              List<TransferLineResponse> lines) {
    public static TransferResponse from(StockDocument document, List<TransferLineResponse> lines) {
        var source = document.getSourceLocation();
        var destination = document.getDestinationLocation();
        var creator = document.getCreatedBy();
        var poster = document.getPostedBy();
        return new TransferResponse(document.getId(), document.getStatus(), source.getId(), source.getName(),
                destination.getId(), destination.getName(), creator.getId(), creator.getUsername(),
                document.getCreatedAt(), poster == null ? null : poster.getId(),
                poster == null ? null : poster.getUsername(), document.getPostedAt(), lines);
    }
}
