package com.inventory.inventory.service;

import com.inventory.audit.service.AuditService;
import com.inventory.catalog.entity.Product;
import com.inventory.catalog.repository.ProductPackagingRepository;
import com.inventory.catalog.repository.ProductRepository;
import com.inventory.common.domain.DomainRuleException;
import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.domain.UserRole;
import com.inventory.identity.repository.UserAccountRepository;
import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.dto.TransferLineRequest;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class TransferService {
    private static final String ENTITY_TYPE = "STOCK_DOCUMENT";

    private final StockDocumentRepository documents;
    private final StockDocumentLineRepository documentLines;
    private final StockBalanceRepository balances;
    private final ProductRepository products;
    private final ProductPackagingRepository packagings;
    private final StorageLocationRepository locations;
    private final UserAccountRepository users;
    private final AuditService auditService;

    public TransferService(StockDocumentRepository documents, StockDocumentLineRepository documentLines,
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
        var lockedProducts = lockProducts(request.lines());
        var document = documents.saveAndFlush(new StockDocument(DocumentType.TRANSFER,
                lockedLocations.get(request.sourceLocationId()), lockedLocations.get(request.destinationLocationId()),
                currentUser(actor), null));
        var lines = buildLines(document, request.lines(), lockedProducts);
        documentLines.saveAll(lines);
        documentLines.flush();
        auditService.record(actor.id(), "TRANSFER_DRAFT_CREATED", ENTITY_TYPE, document.getId(), null,
                snapshot(document, lines));
        return toResponse(document, lines);
    }

    @Transactional
    public TransferResponse updateDraft(UUID id, TransferRequest request, InventoryPrincipal actor) {
        var document = lockTransfer(id);
        requireDraft(document);
        requireEditor(document, actor);
        var oldLines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        var before = snapshot(document, oldLines);
        var lockedLocations = lockActiveLocations(request.sourceLocationId(), request.destinationLocationId());
        var lockedProducts = lockProducts(request.lines());
        var newLines = buildLines(document, request.lines(), lockedProducts);

        document.changeTransferLocations(lockedLocations.get(request.sourceLocationId()),
                lockedLocations.get(request.destinationLocationId()));
        documentLines.deleteForDocument(id);
        documentLines.flush();
        documentLines.saveAll(newLines);
        documentLines.flush();
        auditService.record(actor.id(), "TRANSFER_DRAFT_UPDATED", ENTITY_TYPE, id, before,
                snapshot(document, newLines));
        return toResponse(document, newLines);
    }

    @Transactional
    public void deleteDraft(UUID id, InventoryPrincipal actor) {
        var document = lockTransfer(id);
        requireDraft(document);
        requireEditor(document, actor);
        var lines = documentLines.findAllByDocumentIdOrderByLineNumber(id);
        var before = snapshot(document, lines);
        documentLines.deleteAll(lines);
        documentLines.flush();
        documents.delete(document);
        auditService.record(actor.id(), "TRANSFER_DRAFT_DELETED", ENTITY_TYPE, id, before, null);
    }

    @Transactional
    public TransferResponse post(UUID id, InventoryPrincipal actor) {
        var document = lockTransfer(id);
        requireDraft(document);
        requireEditor(document, actor);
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
        for (var productId : productIds) {
            var product = products.findForUpdate(productId).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.CONFLICT, "A transfer product no longer exists"));
            product.ensureAvailableForNewDocuments();
        }

        var before = snapshot(document, lines);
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
        auditService.record(actor.id(), "TRANSFER_POSTED", ENTITY_TYPE, id, before,
                snapshot(document, lines));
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

    private Map<UUID, Product> lockProducts(List<TransferLineRequest> requests) {
        var ids = requests.stream().map(TransferLineRequest::productId).distinct().sorted().toList();
        var locked = new LinkedHashMap<UUID, Product>();
        for (var productId : ids) {
            var product = products.findForUpdate(productId).orElseThrow(() -> notFound("Product not found"));
            product.ensureAvailableForNewDocuments();
            locked.put(productId, product);
        }
        return locked;
    }

    private List<StockDocumentLine> buildLines(StockDocument document, List<TransferLineRequest> requests,
                                               Map<UUID, Product> lockedProducts) {
        var lines = new ArrayList<StockDocumentLine>(requests.size());
        for (int index = 0; index < requests.size(); index++) {
            var request = requests.get(index);
            var product = lockedProducts.get(request.productId());
            if (product == null) throw notFound("Product not found");

            BigDecimal quantity;
            String code = null;
            String name = null;
            BigDecimal packageCount = null;
            BigDecimal sourcePerPackage = null;
            BigDecimal packageBaseQuantity = null;
            if (request.packagingId() == null) {
                if (request.packageCount() != null || request.sourceQuantityPerPackage() != null) {
                    throw new DomainRuleException("Package count and per-package quantity require a packaging selection");
                }
                quantity = request.quantity();
            } else {
                var packaging = packagings.findByIdAndProductIdAndActiveTrue(request.packagingId(), product.getId())
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "The selected packaging is not active for this product"));
                packageCount = request.packageCount();
                if (packageCount == null || packageCount.signum() <= 0
                        || packageCount.stripTrailingZeros().scale() > 0) {
                    throw new DomainRuleException("Package count must be a positive whole number");
                }
                if (request.sourceQuantityPerPackage() != null
                        && request.sourceQuantityPerPackage().compareTo(packaging.getBaseQuantity()) != 0) {
                    throw new DomainRuleException("Source per-package quantity does not match the catalog conversion");
                }
                quantity = packageCount.multiply(packaging.getBaseQuantity());
                if (request.quantity() != null && request.quantity().compareTo(quantity) != 0) {
                    throw new DomainRuleException("Source total quantity does not match package count and conversion");
                }
                sourcePerPackage = request.sourceQuantityPerPackage();
                code = packaging.getCode();
                name = packaging.getName();
                packageBaseQuantity = packaging.getBaseQuantity();
            }
            if (quantity == null || quantity.signum() <= 0) {
                throw new DomainRuleException("Transfer quantity must be positive");
            }
            product.validateQuantity(quantity);
            lines.add(new StockDocumentLine(document, product, index + 1, quantity, quantity,
                    product.getUnit().name(), code, name, packageCount, sourcePerPackage, packageBaseQuantity));
        }
        return lines;
    }

    private StockDocument lockTransfer(UUID id) {
        var document = documents.findForUpdate(id).orElseThrow(() -> notFound("Transfer not found"));
        if (document.getDocumentType() != DocumentType.TRANSFER || document.isReversal()) {
            throw notFound("Transfer not found");
        }
        return document;
    }

    private StockDocument requireTransfer(UUID id) {
        var document = documents.findById(id).orElseThrow(() -> notFound("Transfer not found"));
        if (document.getDocumentType() != DocumentType.TRANSFER || document.isReversal()) {
            throw notFound("Transfer not found");
        }
        return document;
    }

    private void requireDraft(StockDocument document) {
        if (document.getStatus() != DocumentStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only draft transfers can be changed or posted");
        }
    }

    private void requireEditor(StockDocument document, InventoryPrincipal actor) {
        if (actor.role() != UserRole.ADMIN && !document.getCreatedBy().getId().equals(actor.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the creator or an administrator may change this draft");
        }
    }

    private TransferResponse toResponse(StockDocument document) {
        return toResponse(document, documentLines.findAllByDocumentIdOrderByLineNumber(document.getId()));
    }

    private TransferResponse toResponse(StockDocument document, List<StockDocumentLine> lines) {
        return TransferResponse.from(document, lines.stream().map(TransferLineResponse::from).toList());
    }

    private Map<String, Object> snapshot(StockDocument document, List<StockDocumentLine> lines) {
        var lineSnapshots = lines.stream().map(line -> {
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
            return snapshot;
        }).toList();
        var state = new LinkedHashMap<String, Object>();
        state.put("type", document.getDocumentType().name());
        state.put("status", document.getStatus().name());
        state.put("sourceLocationId", document.getSourceLocation().getId());
        state.put("sourceLocationName", document.getSourceLocation().getName());
        state.put("destinationLocationId", document.getDestinationLocation().getId());
        state.put("destinationLocationName", document.getDestinationLocation().getName());
        state.put("createdBy", document.getCreatedBy().getUsername());
        state.put("createdAt", Objects.toString(document.getCreatedAt(), null));
        state.put("postedBy", document.getPostedBy() == null ? null : document.getPostedBy().getUsername());
        state.put("postedAt", Objects.toString(document.getPostedAt(), null));
        state.put("lines", lineSnapshots);
        return state;
    }

    private com.inventory.identity.entity.UserAccount currentUser(InventoryPrincipal actor) {
        return users.findById(actor.id()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unavailable"));
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
