package com.inventory.inventory.service;

import com.inventory.common.domain.DomainRuleException;
import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.repository.UserAccountRepository;
import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.dto.TransferLineResponse;
import com.inventory.inventory.dto.TransferRequest;
import com.inventory.inventory.dto.TransferResponse;
import com.inventory.inventory.entity.StockBalance;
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
import java.util.Map;
import java.util.UUID;

@Service
public class TransferService {
    private static final String NOT_DRAFT = "Only draft transfers can be changed or posted";
    private final StockDocumentRepository documents;
    private final StockDocumentLineRepository documentLines;
    private final StockBalanceRepository balances;
    private final StockLineFactory lineFactory;
    private final StorageLocationRepository locations;
    private final UserAccountRepository users;
    private final StockDocumentAudit audit;

    public TransferService(StockDocumentRepository documents, StockDocumentLineRepository documentLines,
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
    public List<TransferResponse> list(DocumentStatus status) {
        var found = status == null
                ? documents.findAllByDocumentTypeOrderByCreatedAtDesc(DocumentType.TRANSFER)
                : documents.findAllByDocumentTypeAndStatusOrderByCreatedAtDesc(DocumentType.TRANSFER, status);
        return found.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public TransferResponse get(UUID id) {
        return toResponse(requireTransfer(id));
    }

    @Transactional
    public TransferResponse createDraft(TransferRequest request, InventoryPrincipal actor) {
        var lockedLocations = lockActiveLocations(request.sourceLocationId(), request.destinationLocationId());
        var lockedProducts = lineFactory.lockProducts(request.lines());
        var document = documents.saveAndFlush(new StockDocument(DocumentType.TRANSFER,
                lockedLocations.get(request.sourceLocationId()), lockedLocations.get(request.destinationLocationId()),
                currentUser(actor), null));
        var lines = lineFactory.build(document, request.lines(), lockedProducts);
        documentLines.saveAll(lines);
        documentLines.flush();
        audit.record(actor.id(), "TRANSFER_DRAFT_CREATED", document.getId(), null,
                audit.snapshot(document, lines));
        return toResponse(document, lines);
    }

    @Transactional
    public TransferResponse updateDraft(UUID id, TransferRequest request, InventoryPrincipal actor) {
        var document = lockTransfer(id);
        DraftRules.requireEditableDraft(document, actor, NOT_DRAFT);
        var oldLines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        var before = audit.snapshot(document, oldLines);
        var lockedLocations = lockActiveLocations(request.sourceLocationId(), request.destinationLocationId());
        var lockedProducts = lineFactory.lockProducts(request.lines());
        var newLines = lineFactory.build(document, request.lines(), lockedProducts);

        document.changeTransferLocations(lockedLocations.get(request.sourceLocationId()),
                lockedLocations.get(request.destinationLocationId()));
        documentLines.deleteForDocument(id);
        documentLines.flush();
        documentLines.saveAll(newLines);
        documentLines.flush();
        audit.record(actor.id(), "TRANSFER_DRAFT_UPDATED", id, before,
                audit.snapshot(document, newLines));
        return toResponse(document, newLines);
    }

    @Transactional
    public void deleteDraft(UUID id, InventoryPrincipal actor) {
        var document = lockTransfer(id);
        DraftRules.requireEditableDraft(document, actor, NOT_DRAFT);
        var lines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        var before = audit.snapshot(document, lines);
        documentLines.deleteAll(lines);
        documentLines.flush();
        documents.delete(document);
        audit.record(actor.id(), "TRANSFER_DRAFT_DELETED", id, before, null);
    }

    @Transactional
    public TransferResponse post(UUID id, InventoryPrincipal actor) {
        var document = lockTransfer(id);
        DraftRules.requireEditableDraft(document, actor, NOT_DRAFT);
        var sourceId = document.getSourceLocation().getId();
        var destinationId = document.getDestinationLocation().getId();
        var lockedLocations = lockActiveLocations(sourceId, destinationId);
        var lines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        if (lines.isEmpty()) throw new DomainRuleException("A transfer must contain at least one line");

        var quantitiesByProduct = new LinkedHashMap<UUID, BigDecimal>();
        for (var line : lines) {
            if (line.getQuantity().signum() <= 0) {
                throw new DomainRuleException("Transfer quantities must be positive");
            }
            quantitiesByProduct.merge(line.getProduct().getId(), line.getQuantity(), BigDecimal::add);
        }

        var productIds = quantitiesByProduct.keySet().stream().sorted().toList();
        lineFactory.lockProductsForPosting(productIds, "A transfer product no longer exists");

        var before = audit.snapshot(document, lines);
        for (var productId : productIds) balances.insertIfAbsent(productId, destinationId);

        var sourceBalances = new LinkedHashMap<UUID, StockBalance>();
        var destinationBalances = new LinkedHashMap<UUID, StockBalance>();
        for (var productId : productIds) {
            for (var locationId : List.of(sourceId, destinationId).stream().sorted().toList()) {
                var balance = balances.findForUpdate(productId, locationId).orElseThrow(() ->
                        new DomainRuleException("Insufficient stock for product " + productId));
                if (locationId.equals(sourceId)) sourceBalances.put(productId, balance);
                else destinationBalances.put(productId, balance);
            }
        }

        for (var productId : productIds) {
            var requested = quantitiesByProduct.get(productId);
            if (sourceBalances.get(productId).getQuantity().compareTo(requested) < 0) {
                throw new DomainRuleException("Insufficient stock for product " + productId);
            }
        }
        for (var productId : productIds) {
            var quantity = quantitiesByProduct.get(productId);
            sourceBalances.get(productId).changeBy(quantity.negate());
            destinationBalances.get(productId).changeBy(quantity);
            balances.save(sourceBalances.get(productId));
            balances.save(destinationBalances.get(productId));
        }

        document.markPosted(currentUser(actor), OffsetDateTime.now(ZoneOffset.UTC));
        audit.record(actor.id(), "TRANSFER_POSTED", id, before,
                audit.snapshot(document, lines));
        return toResponse(document, lines);
    }

    private Map<UUID, StorageLocation> lockActiveLocations(UUID sourceId, UUID destinationId) {
        if (sourceId.equals(destinationId)) {
            throw new DomainRuleException("Source and destination locations must differ");
        }
        var orderedIds = List.of(sourceId, destinationId).stream().sorted().toList();
        var locked = new LinkedHashMap<UUID, StorageLocation>();
        for (var locationId : orderedIds) {
            var location = locations.findActiveForUpdate(locationId).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select two active storage locations"));
            locked.put(locationId, location);
        }
        return locked;
    }

    private StockDocument lockTransfer(UUID id) {
        return DraftRules.requireType(documents.findForUpdate(id), DocumentType.TRANSFER, "Transfer not found");
    }

    private StockDocument requireTransfer(UUID id) {
        return DraftRules.requireType(documents.findById(id), DocumentType.TRANSFER, "Transfer not found");
    }

    private TransferResponse toResponse(StockDocument document) {
        return toResponse(document, documentLines.findAllByDocumentIdOrderByLineNumber(document.getId()));
    }

    private TransferResponse toResponse(StockDocument document, List<StockDocumentLine> lines) {
        return TransferResponse.from(document, lines.stream().map(TransferLineResponse::from).toList());
    }

    private com.inventory.identity.entity.UserAccount currentUser(InventoryPrincipal actor) {
        return users.findById(actor.id()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unavailable"));
    }
}
