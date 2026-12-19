package com.inventory.inventory.dto;

import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.entity.StockDocument;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record IssueResponse(UUID id, DocumentStatus status, UUID locationId, String locationName,
                            UUID createdById, String createdByUsername, OffsetDateTime createdAt,
                            UUID postedById, String postedByUsername, OffsetDateTime postedAt,
                            List<IssueLineResponse> lines) {
    public static IssueResponse from(StockDocument document, List<IssueLineResponse> lines) {
        var location = document.getSourceLocation();
        var creator = document.getCreatedBy();
        var poster = document.getPostedBy();
        return new IssueResponse(document.getId(), document.getStatus(), location.getId(), location.getName(),
                creator.getId(), creator.getUsername(), document.getCreatedAt(),
                poster == null ? null : poster.getId(), poster == null ? null : poster.getUsername(),
                document.getPostedAt(), lines);
    }
}
