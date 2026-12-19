package com.inventory.inventory.service;

import com.inventory.audit.service.AuditService;
import com.inventory.catalog.entity.Product;
import com.inventory.catalog.entity.ProductPackaging;
import com.inventory.catalog.repository.ProductPackagingRepository;
import com.inventory.catalog.repository.ProductRepository;
import com.inventory.common.domain.DomainRuleException;
import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.domain.UserRole;
import com.inventory.identity.repository.UserAccountRepository;
import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.dto.ReceiptLineRequest;
import com.inventory.inventory.dto.ReceiptLineResponse;
import com.inventory.inventory.dto.ReceiptRequest;
import com.inventory.inventory.dto.ReceiptResponse;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class ReceiptService {
    private static final String ENTITY_TYPE = "STOCK_DOCUMENT";

    private final StockDocumentRepository documents;
    private final StockDocumentLineRepository documentLines;
    private final StockBalanceRepository balances;
    private final ProductRepository products;
    private final ProductPackagingRepository packagings;
    private final StorageLocationRepository locations;
    private final UserAccountRepository users;
    private final AuditService auditService;

    public ReceiptService(StockDocumentRepository documents, StockDocumentLineRepository documentLines,
                          StockBalanceRepository balances, ProductRepository products,
                          ProductPackagingRepository packagings, StorageLocationRepository locations,
                          UserAccountRepository users, AuditService auditService) {
        this.documents = documents;
        this.documentLines = documentLines;
        this.balances = balances;
        this.products = products;
        this.packagings = packagings;
        this.locations = locations;
        this.users = users;
        this.auditService = auditService;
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
        var lockedProducts = lockProducts(request.lines());
        var document = documents.saveAndFlush(new StockDocument(DocumentType.RECEIPT, null, location, creator, null));
        var lines = buildLines(document, request.lines(), lockedProducts);
        documentLines.saveAll(lines);
        documentLines.flush();
        auditService.record(actor.id(), "RECEIPT_DRAFT_CREATED", ENTITY_TYPE, document.getId(), null,
                snapshot(document, lines));
        return toResponse(document, lines);
    }

    @Transactional
    public ReceiptResponse updateDraft(UUID id, ReceiptRequest request, InventoryPrincipal actor) {
        var document = lockReceipt(id);
        requireDraft(document);
        requireEditor(document, actor);
        var beforeLines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        var before = snapshot(document, beforeLines);
        var location = lockActiveLocation(request.locationId());
        var lockedProducts = lockProducts(request.lines());
        var newLines = buildLines(document, request.lines(), lockedProducts);

        document.changeReceiptDestination(location);
        documentLines.deleteForDocument(id);
        documentLines.flush();
        documentLines.saveAll(newLines);
        documentLines.flush();
        auditService.record(actor.id(), "RECEIPT_DRAFT_UPDATED", ENTITY_TYPE, document.getId(), before,
                snapshot(document, newLines));
        return toResponse(document, newLines);
    }

    @Transactional
    public void deleteDraft(UUID id, InventoryPrincipal actor) {
        var document = lockReceipt(id);
        requireDraft(document);
        requireEditor(document, actor);
        var lines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        var before = snapshot(document, lines);
        // Remove the loaded lines first: Hibernate rejects managed lines that point at a deleted document.
        documentLines.deleteAll(lines);
        documentLines.flush();
        documents.delete(document);
        auditService.record(actor.id(), "RECEIPT_DRAFT_DELETED", ENTITY_TYPE, id, before, null);
    }

    @Transactional
    public ReceiptResponse post(UUID id, InventoryPrincipal actor) {
        var document = lockReceipt(id);
        requireDraft(document);
        requireEditor(document, actor);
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
        for (var productId : productIds) {
            var product = products.findForUpdate(productId).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.CONFLICT, "A receipt product no longer exists"));
            product.ensureAvailableForNewDocuments();
        }

        var before = snapshot(document, lines);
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
        auditService.record(actor.id(), "RECEIPT_POSTED", ENTITY_TYPE, document.getId(), before,
                snapshot(document, lines));
        return toResponse(document, lines);
    }

    private Map<UUID, Product> lockProducts(List<ReceiptLineRequest> requests) {
        var ids = requests.stream().map(ReceiptLineRequest::productId).distinct().sorted().toList();
        var locked = new LinkedHashMap<UUID, Product>();
        for (var id : ids) {
            var product = products.findForUpdate(id).orElseThrow(() -> notFound("Product not found"));
            product.ensureAvailableForNewDocuments();
            locked.put(id, product);
        }
        return locked;
    }

    private List<StockDocumentLine> buildLines(StockDocument document, List<ReceiptLineRequest> requests,
                                               Map<UUID, Product> lockedProducts) {
        var lines = new ArrayList<StockDocumentLine>(requests.size());
        for (int index = 0; index < requests.size(); index++) {
            var request = requests.get(index);
            var product = lockedProducts.get(request.productId());
            if (product == null) throw notFound("Product not found");
            product.ensureAvailableForNewDocuments();

            if (request.packagingId() == null) {
                if (request.packageCount() != null || request.sourceQuantityPerPackage() != null) {
                    throw new DomainRuleException("Package count and per-package quantity require a packaging selection");
                }
                var quantity = requirePositiveQuantity(request.quantity(), product);
                lines.add(new StockDocumentLine(document, product, index + 1, quantity, quantity,
                        product.getUnit().name(), null, null, null, null, null));
                continue;
            }

            var packaging = packagings.findByIdAndProductIdAndActiveTrue(request.packagingId(), product.getId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "The selected packaging is not active for this product"));
            var packageCount = request.packageCount();
            if (packageCount == null || packageCount.signum() <= 0
                    || packageCount.stripTrailingZeros().scale() > 0) {
                throw new DomainRuleException("Package count must be a positive whole number");
            }
            if (request.sourceQuantityPerPackage() != null
                    && request.sourceQuantityPerPackage().compareTo(packaging.getBaseQuantity()) != 0) {
                throw new DomainRuleException("Source per-package quantity does not match the catalog conversion");
            }

            var convertedQuantity = packageCount.multiply(packaging.getBaseQuantity());
            product.validateQuantity(convertedQuantity);
            if (request.quantity() != null && request.quantity().compareTo(convertedQuantity) != 0) {
                throw new DomainRuleException("Source total quantity does not match package count and conversion");
            }
            var sourceQuantity = request.quantity() == null ? convertedQuantity : request.quantity();
            lines.add(new StockDocumentLine(document, product, index + 1, convertedQuantity, sourceQuantity,
                    product.getUnit().name(), packaging.getCode(), packaging.getName(), packageCount,
                    request.sourceQuantityPerPackage(), packaging.getBaseQuantity()));
        }
        return lines;
    }

    private BigDecimal requirePositiveQuantity(BigDecimal quantity, Product product) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new DomainRuleException("Receipt quantity must be positive");
        }
        product.validateQuantity(quantity);
        return quantity;
    }

    private StorageLocation lockActiveLocation(UUID id) {
        return locations.findActiveForUpdate(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select an active storage location"));
    }

    private StockDocument lockReceipt(UUID id) {
        var document = documents.findForUpdate(id).orElseThrow(() -> notFound("Receipt not found"));
        if (document.getDocumentType() != DocumentType.RECEIPT || document.isReversal()) {
            throw notFound("Receipt not found");
        }
        return document;
    }

    private StockDocument requireReceipt(UUID id) {
        var document = documents.findById(id).orElseThrow(() -> notFound("Receipt not found"));
        if (document.getDocumentType() != DocumentType.RECEIPT || document.isReversal()) {
            throw notFound("Receipt not found");
        }
        return document;
    }

    private void requireDraft(StockDocument document) {
        if (document.getStatus() != DocumentStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only draft receipts can be changed or posted");
        }
    }

    private void requireEditor(StockDocument document, InventoryPrincipal actor) {
        if (actor.role() != UserRole.ADMIN && !document.getCreatedBy().getId().equals(actor.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the creator or an administrator may change this draft");
        }
    }

    private ReceiptResponse toResponse(StockDocument document) {
        return toResponse(document, documentLines.findAllByDocumentIdOrderByLineNumber(document.getId()));
    }

    private ReceiptResponse toResponse(StockDocument document, List<StockDocumentLine> lines) {
        return ReceiptResponse.from(document, lines.stream().map(ReceiptLineResponse::from).toList());
    }

    private Map<String, Object> snapshot(StockDocument document, List<StockDocumentLine> lines) {
        var lineSnapshots = lines.stream().map(line -> {
            var snapshot = new LinkedHashMap<String, Object>();
            snapshot.put("lineNumber", line.getLineNumber());
            snapshot.put("productId", line.getProduct().getId());
            snapshot.put("sku", line.getProduct().getSku());
            snapshot.put("quantity", line.getQuantity());
            snapshot.put("unit", line.getProduct().getUnit().name());
            snapshot.put("sourceQuantity", line.getSourceQuantity());
            snapshot.put("sourceUnit", line.getSourceUnit());
            snapshot.put("packageCode", line.getPackageCodeSnapshot());
            snapshot.put("packageName", line.getPackageNameSnapshot());
            snapshot.put("packageCount", line.getPackageCount());
            snapshot.put("sourceQuantityPerPackage", line.getSourceQuantityPerPackage());
            snapshot.put("packageBaseQuantity", line.getPackageBaseQuantity());
            return snapshot;
        }).toList();
        var state = new LinkedHashMap<String, Object>();
        state.put("type", document.getDocumentType().name());
        state.put("status", document.getStatus().name());
        state.put("locationId", document.getDestinationLocation().getId());
        state.put("locationName", document.getDestinationLocation().getName());
        state.put("createdBy", document.getCreatedBy().getUsername());
        state.put("createdAt", Objects.toString(document.getCreatedAt(), null));
        state.put("postedBy", document.getPostedBy() == null ? null : document.getPostedBy().getUsername());
        state.put("postedAt", Objects.toString(document.getPostedAt(), null));
        state.put("lines", lineSnapshots);
        return state;
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
