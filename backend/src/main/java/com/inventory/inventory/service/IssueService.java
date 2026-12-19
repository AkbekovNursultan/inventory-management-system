package com.inventory.inventory.service;

import com.inventory.common.domain.DomainRuleException;
import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.repository.UserAccountRepository;
import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.dto.IssueLineResponse;
import com.inventory.inventory.dto.IssueRequest;
import com.inventory.inventory.dto.IssueResponse;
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
public class IssueService {
    private static final String NOT_DRAFT = "Only draft issues can be changed or posted";
    private final StockDocumentRepository documents;
    private final StockDocumentLineRepository documentLines;
    private final StockBalanceRepository balances;
    private final StockLineFactory lineFactory;
    private final StorageLocationRepository locations;
    private final UserAccountRepository users;
    private final StockDocumentAudit audit;

    public IssueService(StockDocumentRepository documents, StockDocumentLineRepository documentLines,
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
    public List<IssueResponse> list(DocumentStatus status) {
        var found = status == null
                ? documents.findAllByDocumentTypeOrderByCreatedAtDesc(DocumentType.ISSUE)
                : documents.findAllByDocumentTypeAndStatusOrderByCreatedAtDesc(DocumentType.ISSUE, status);
        return found.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public IssueResponse get(UUID id) {
        return toResponse(requireIssue(id));
    }

    @Transactional
    public IssueResponse createDraft(IssueRequest request, InventoryPrincipal actor) {
        var location = lockActiveLocation(request.locationId());
        var creator = currentUser(actor);
        var lockedProducts = lineFactory.lockProducts(request.lines());
        var document = documents.saveAndFlush(new StockDocument(DocumentType.ISSUE, location, null, creator, null));
        var lines = lineFactory.build(document, request.lines(), lockedProducts);
        documentLines.saveAll(lines);
        documentLines.flush();
        audit.record(actor.id(), "ISSUE_DRAFT_CREATED", document.getId(), null,
                audit.snapshot(document, lines));
        return toResponse(document, lines);
    }

    @Transactional
    public IssueResponse updateDraft(UUID id, IssueRequest request, InventoryPrincipal actor) {
        var document = lockIssue(id);
        DraftRules.requireEditableDraft(document, actor, NOT_DRAFT);
        var beforeLines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        var before = audit.snapshot(document, beforeLines);
        var location = lockActiveLocation(request.locationId());
        var lockedProducts = lineFactory.lockProducts(request.lines());
        var newLines = lineFactory.build(document, request.lines(), lockedProducts);

        document.changeIssueSource(location);
        documentLines.deleteForDocument(id);
        documentLines.flush();
        documentLines.saveAll(newLines);
        documentLines.flush();
        audit.record(actor.id(), "ISSUE_DRAFT_UPDATED", id, before,
                audit.snapshot(document, newLines));
        return toResponse(document, newLines);
    }

    @Transactional
    public void deleteDraft(UUID id, InventoryPrincipal actor) {
        var document = lockIssue(id);
        DraftRules.requireEditableDraft(document, actor, NOT_DRAFT);
        var lines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        var before = audit.snapshot(document, lines);
        documentLines.deleteAll(lines);
        documentLines.flush();
        documents.delete(document);
        audit.record(actor.id(), "ISSUE_DRAFT_DELETED", id, before, null);
    }

    @Transactional
    public IssueResponse post(UUID id, InventoryPrincipal actor) {
        var document = lockIssue(id);
        DraftRules.requireEditableDraft(document, actor, NOT_DRAFT);
        var location = locations.findActiveForUpdate(document.getSourceLocation().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "The issue location is inactive"));
        var lines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        if (lines.isEmpty()) throw new DomainRuleException("An issue must contain at least one line");

        var quantitiesByProduct = new LinkedHashMap<UUID, BigDecimal>();
        for (var line : lines) {
            if (line.getQuantity().signum() <= 0) {
                throw new DomainRuleException("Issue quantities must be positive");
            }
            quantitiesByProduct.merge(line.getProduct().getId(), line.getQuantity(), BigDecimal::add);
        }

        var productIds = quantitiesByProduct.keySet().stream().sorted().toList();
        lineFactory.lockProductsForPosting(productIds, "An issue product no longer exists");

        var before = audit.snapshot(document, lines);
        for (var productId : productIds) {
            var balance = balances.findForUpdate(productId, location.getId()).orElseThrow(() ->
                    new DomainRuleException("Insufficient stock for product " + productId));
            var requested = quantitiesByProduct.get(productId);
            if (balance.getQuantity().compareTo(requested) < 0) {
                throw new DomainRuleException("Insufficient stock for product " + productId);
            }
            balance.changeBy(requested.negate());
            balances.save(balance);
        }

        document.markPosted(currentUser(actor), OffsetDateTime.now(ZoneOffset.UTC));
        audit.record(actor.id(), "ISSUE_POSTED", id, before,
                audit.snapshot(document, lines));
        return toResponse(document, lines);
    }

    /** Creates and posts a one-line issue as one atomic quick-form operation. */
    @Transactional
    public IssueResponse quickPost(IssueRequest request, InventoryPrincipal actor) {
        if (request.lines().size() != 1) {
            throw new DomainRuleException("Quick issue requires exactly one line");
        }
        var draft = createDraft(request, actor);
        return post(draft.id(), actor);
    }

    private StorageLocation lockActiveLocation(UUID id) {
        return locations.findActiveForUpdate(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select an active storage location"));
    }

    private StockDocument lockIssue(UUID id) {
        return DraftRules.requireType(documents.findForUpdate(id), DocumentType.ISSUE, "Issue not found");
    }

    private StockDocument requireIssue(UUID id) {
        return DraftRules.requireType(documents.findById(id), DocumentType.ISSUE, "Issue not found");
    }

    private IssueResponse toResponse(StockDocument document) {
        return toResponse(document, documentLines.findAllByDocumentIdOrderByLineNumber(document.getId()));
    }

    private IssueResponse toResponse(StockDocument document, List<StockDocumentLine> lines) {
        return IssueResponse.from(document, lines.stream().map(IssueLineResponse::from).toList());
    }

    private com.inventory.identity.entity.UserAccount currentUser(InventoryPrincipal actor) {
        return users.findById(actor.id()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unavailable"));
    }
}
