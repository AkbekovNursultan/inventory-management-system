package com.inventory.inventory.entity;

import com.inventory.common.domain.DomainRuleException;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.identity.entity.UserAccount;
import com.inventory.locations.entity.StorageLocation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "stock_document")
public class StockDocument {
    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 20)
    private DocumentType documentType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DocumentStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_location_id")
    private StorageLocation sourceLocation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_location_id")
    private StorageLocation destinationLocation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancels_id")
    private StockDocument cancels;

    @Column(columnDefinition = "text")
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private UserAccount createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "posted_by")
    private UserAccount postedBy;

    @Column(name = "posted_at")
    private OffsetDateTime postedAt;

    protected StockDocument() {
    }

    public StockDocument(DocumentType documentType, StorageLocation sourceLocation,
                         StorageLocation destinationLocation, UserAccount createdBy, String reason) {
        if (sourceLocation != null && destinationLocation != null
                && sourceLocation.getId().equals(destinationLocation.getId())) {
            throw new DomainRuleException("Source and destination locations must differ");
        }
        this.id = UUID.randomUUID();
        this.documentType = documentType;
        this.status = DocumentStatus.DRAFT;
        this.sourceLocation = sourceLocation;
        this.destinationLocation = destinationLocation;
        this.createdBy = createdBy;
        this.reason = reason;
    }

    public void markPosted(UserAccount poster, OffsetDateTime postedAt) {
        if (status != DocumentStatus.DRAFT) {
            throw new DomainRuleException("Only draft documents can be posted");
        }
        this.status = DocumentStatus.POSTED;
        this.postedBy = poster;
        this.postedAt = postedAt;
    }

    public void linkAsReversalOf(StockDocument original) {
        if (status != DocumentStatus.DRAFT || original.getStatus() != DocumentStatus.POSTED) {
            throw new DomainRuleException("A reversal must be a draft linked to a posted document");
        }
        this.cancels = original;
    }

    public void changeReceiptDestination(StorageLocation destinationLocation) {
        if (status != DocumentStatus.DRAFT || documentType != DocumentType.RECEIPT || isReversal()) {
            throw new DomainRuleException("Only a draft receipt destination can be changed");
        }
        this.destinationLocation = destinationLocation;
    }

    public void changeIssueSource(StorageLocation sourceLocation) {
        if (status != DocumentStatus.DRAFT || documentType != DocumentType.ISSUE || isReversal()) {
            throw new DomainRuleException("Only a draft issue source can be changed");
        }
        this.sourceLocation = sourceLocation;
    }

    public void changeTransferLocations(StorageLocation sourceLocation, StorageLocation destinationLocation) {
        if (status != DocumentStatus.DRAFT || documentType != DocumentType.TRANSFER || isReversal()) {
            throw new DomainRuleException("Only draft transfer locations can be changed");
        }
        if (sourceLocation.getId().equals(destinationLocation.getId())) {
            throw new DomainRuleException("Source and destination locations must differ");
        }
        this.sourceLocation = sourceLocation;
        this.destinationLocation = destinationLocation;
    }

    public boolean isReversal() { return cancels != null; }

    public UUID getId() { return id; }
    public DocumentType getDocumentType() { return documentType; }
    public DocumentStatus getStatus() { return status; }
    public StorageLocation getSourceLocation() { return sourceLocation; }
    public StorageLocation getDestinationLocation() { return destinationLocation; }
    public StockDocument getCancels() { return cancels; }
    public UserAccount getCreatedBy() { return createdBy; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public UserAccount getPostedBy() { return postedBy; }
    public OffsetDateTime getPostedAt() { return postedAt; }
    public String getReason() { return reason; }
}
