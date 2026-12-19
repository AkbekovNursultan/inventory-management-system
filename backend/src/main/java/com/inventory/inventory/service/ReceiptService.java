package com.inventory.inventory.service;

import com.inventory.common.domain.DomainRuleException;
import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.repository.UserAccountRepository;
import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.dto.ReceiptLineResponse;
import com.inventory.inventory.dto.ReceiptRequest;
import com.inventory.inventory.dto.ReceiptResponse;
import com.inventory.inventory.entity.StockDocument;
import com.inventory.inventory.entity.StockDocumentLine;
import com.inventory.inventory.repository.StockBalanceRepository;
import com.inventory.inventory.repository.StockDocumentLineRepository;
import com.inventory.inventory.repository.StockDocumentRepository;
import com.inventory.locations.entity.StorageLocation;
import com.inventory.locations.repository.StorageLocationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

@Service
public class ReceiptService {
    private static final String NOT_DRAFT = "Only draft receipts can be changed or posted";
    private final StockDocumentRepository documents;
    private final StockDocumentLineRepository documentLines;
    private final StockBalanceRepository balances;
    private final StockLineFactory lineFactory;
    private final StorageLocationRepository locations;
    private final UserAccountRepository users;
    private final StockDocumentAudit audit;

    public ReceiptService(StockDocumentRepository documents, StockDocumentLineRepository documentLines,
                          StockBalanceRepository balances, StockLineFactory lineFactory, StorageLocationRepository locations,
                          UserAccountRepository users, StockDocumentAudit audit) {
        this.documents = documents;
        this.documentLines = documentLines;
        this.balances = balances;
        this.lineFactory = lineFactory;
        this.locations = locations;
        this.users = users;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ReceiptResponse> list(DocumentStatus status) {
        var results = status == null
                ? documents.findAllByDocumentTypeOrderByCreatedAtDesc(DocumentType.RECEIPT)
                : documents.findAllByDocumentTypeAndStatusOrderByCreatedAtDesc(DocumentType.RECEIPT, status);
        return results.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ReceiptResponse get(UUID id) {
        return toResponse(requireReceipt(id));
    }

    @Transactional
    public ReceiptResponse createDraft(ReceiptRequest request, InventoryPrincipal actor) {
        var location = lockActiveLocation(request.locationId());
        var creator = users.findById(actor.id()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unavailable"));
        var lockedProducts = lineFactory.lockProducts(request.lines());
        var document = documents.saveAndFlush(new StockDocument(DocumentType.RECEIPT, null, location, creator, null));
        var lines = lineFactory.build(document, request.lines(), lockedProducts);
        documentLines.saveAll(lines);
        documentLines.flush();
        audit.record(actor.id(), "RECEIPT_DRAFT_CREATED", document.getId(), null,
                audit.snapshot(document, lines));
        return toResponse(document, lines);
    }

    @Transactional
    public ReceiptResponse updateDraft(UUID id, ReceiptRequest request, InventoryPrincipal actor) {
        var document = lockReceipt(id);
        DraftRules.requireEditableDraft(document, actor, NOT_DRAFT);
        var beforeLines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        var before = audit.snapshot(document, beforeLines);
        var location = lockActiveLocation(request.locationId());
        var lockedProducts = lineFactory.lockProducts(request.lines());
        var newLines = lineFactory.build(document, request.lines(), lockedProducts);

        document.changeReceiptDestination(location);
        documentLines.deleteForDocument(id);
        documentLines.flush();
        documentLines.saveAll(newLines);
        documentLines.flush();
        audit.record(actor.id(), "RECEIPT_DRAFT_UPDATED", document.getId(), before,
                audit.snapshot(document, newLines));
        return toResponse(document, newLines);
    }

    @Transactional
    public void deleteDraft(UUID id, InventoryPrincipal actor) {
        var document = lockReceipt(id);
        DraftRules.requireEditableDraft(document, actor, NOT_DRAFT);
        var lines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        var before = audit.snapshot(document, lines);
        // Remove the loaded lines first: Hibernate rejects managed lines that point at a deleted document.
        documentLines.deleteAll(lines);
        documentLines.flush();
        documents.delete(document);
        audit.record(actor.id(), "RECEIPT_DRAFT_DELETED", id, before, null);
    }

    @Transactional
    public ReceiptResponse post(UUID id, InventoryPrincipal actor) {
        var document = lockReceipt(id);
        DraftRules.requireEditableDraft(document, actor, NOT_DRAFT);
        var location = locations.findActiveForUpdate(document.getDestinationLocation().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "The receipt location is inactive"));
        var lines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        if (lines.isEmpty()) throw new DomainRuleException("A receipt must contain at least one line");

        var quantitiesByProduct = new LinkedHashMap<UUID, BigDecimal>();
        for (var line : lines) {
            if (line.getQuantity().signum() <= 0) {
                throw new DomainRuleException("Receipt quantities must be positive");
            }
            quantitiesByProduct.merge(line.getProduct().getId(), line.getQuantity(), BigDecimal::add);
        }

        var productIds = quantitiesByProduct.keySet().stream().sorted().toList();
        lineFactory.lockProductsForPosting(productIds, "A receipt product no longer exists");

        var before = audit.snapshot(document, lines);
        for (var productId : productIds) {
            balances.insertIfAbsent(productId, location.getId());
        }
        for (var productId : productIds) {
            var balance = balances.findForUpdate(productId, location.getId()).orElseThrow(() ->
                    new IllegalStateException("Balance row was not created"));
            balance.changeBy(quantitiesByProduct.get(productId));
            balances.save(balance);
        }

        document.markPosted(users.findById(actor.id()).orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unavailable")),
                OffsetDateTime.now(ZoneOffset.UTC));
        audit.record(actor.id(), "RECEIPT_POSTED", document.getId(), before,
                audit.snapshot(document, lines));
        return toResponse(document, lines);
    }

    private StorageLocation lockActiveLocation(UUID id) {
        return locations.findActiveForUpdate(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select an active storage location"));
    }

    private StockDocument lockReceipt(UUID id) {
        return DraftRules.requireType(documents.findForUpdate(id), DocumentType.RECEIPT, "Receipt not found");
    }

    private StockDocument requireReceipt(UUID id) {
        return DraftRules.requireType(documents.findById(id), DocumentType.RECEIPT, "Receipt not found");
    }

    private ReceiptResponse toResponse(StockDocument document) {
        return toResponse(document, documentLines.findAllByDocumentIdOrderByLineNumber(document.getId()));
    }

    private ReceiptResponse toResponse(StockDocument document, List<StockDocumentLine> lines) {
        return ReceiptResponse.from(document, lines.stream().map(ReceiptLineResponse::from).toList());
    }
}
