package com.inventory.catalog.service;

import com.inventory.audit.service.AuditService;
import com.inventory.catalog.domain.ProductUnit;
import com.inventory.catalog.dto.ProductPackagingInput;
import com.inventory.catalog.dto.ProductRequest;
import com.inventory.catalog.dto.ProductResponse;
import com.inventory.catalog.entity.Product;
import com.inventory.catalog.entity.ProductPackaging;
import com.inventory.catalog.repository.ProductPackagingRepository;
import com.inventory.catalog.repository.ProductRepository;
import com.inventory.common.domain.DomainRuleException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProductService {
    private static final String ENTITY_TYPE = "PRODUCT";

    private final ProductRepository products;
    private final ProductPackagingRepository packagings;
    private final ProductHistoryGuard historyGuard;
    private final ProductStockGuard stockGuard;
    private final AuditService auditService;

    public ProductService(ProductRepository products, ProductPackagingRepository packagings,
                          ProductHistoryGuard historyGuard, ProductStockGuard stockGuard,
                          AuditService auditService) {
        this.products = products;
        this.packagings = packagings;
        this.historyGuard = historyGuard;
        this.stockGuard = stockGuard;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> list(boolean includeArchived, String category, String query) {
        var normalizedCategory = cleanFilter(category);
        var normalizedQuery = cleanFilter(query);
        return products.search(includeArchived, normalizedCategory, normalizedQuery).stream()
                .map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse get(UUID id) {
        return toResponse(requireProduct(id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request, UUID actorId) {
        var sku = request.sku().trim();
        if (products.existsBySku(sku)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SKU is already in use");
        }
        ensureUniquePackagingCodes(request.packagings());

        var product = products.saveAndFlush(new Product(sku, request.name().trim(), request.category().trim(),
                request.unit(), request.specification(), request.minimumQuantity()));
        syncPackagings(product, request.packagings());
        var currentPackagings = packagings.findAllByProductIdOrderByCode(product.getId());
        auditService.record(actorId, "PRODUCT_CREATED", ENTITY_TYPE, product.getId(), null,
                snapshot(product, currentPackagings));
        return toResponse(product, currentPackagings);
    }

    @Transactional
    public ProductResponse update(UUID id, ProductRequest request, UUID actorId) {
        var product = products.findForUpdate(id).orElseThrow(() -> notFound("Product not found"));
        var beforePackagings = packagings.findAllByProductIdOrderByCode(product.getId());
        var before = snapshot(product, beforePackagings);
        var sku = request.sku().trim();
        if (products.existsBySkuAndIdNot(sku, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SKU is already in use");
        }
        ensureUniquePackagingCodes(request.packagings());
        if (product.getUnit() != request.unit() && historyGuard.hasDocumentLines(id)) {
            throw new DomainRuleException("The base unit cannot change after the product appears in a stock document");
        }

        product.updateDetails(sku, request.name().trim(), request.category().trim(), request.unit(),
                request.specification(), request.minimumQuantity());
        syncPackagings(product, request.packagings());
        var afterPackagings = packagings.findAllByProductIdOrderByCode(product.getId());
        auditService.record(actorId, "PRODUCT_UPDATED", ENTITY_TYPE, product.getId(), before,
                snapshot(product, afterPackagings));
        return toResponse(product, afterPackagings);
    }

    @Transactional
    public ProductResponse setArchived(UUID id, boolean archived, UUID actorId) {
        var product = products.findForUpdate(id).orElseThrow(() -> notFound("Product not found"));
        if (product.isArchived() == archived) return toResponse(product);
        // The product lock is held: no posting can change this product's stock until we commit.
        if (archived && stockGuard.hasPositiveStock(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A product with positive stock cannot be archived");
        }
        var before = snapshot(product, packagings.findAllByProductIdOrderByCode(id));
        if (archived) product.archive(); else product.restore();
        var after = snapshot(product, packagings.findAllByProductIdOrderByCode(id));
        auditService.record(actorId, archived ? "PRODUCT_ARCHIVED" : "PRODUCT_RESTORED",
                ENTITY_TYPE, id, before, after);
        return toResponse(product);
    }

    private void syncPackagings(Product product, List<ProductPackagingInput> inputs) {
        var existing = packagings.findAllByProductIdOrderByCode(product.getId()).stream()
                .collect(Collectors.toMap(p -> normalizeCode(p.getCode()), Function.identity(),
                        this::preferPackaging));
        var retainedCodes = inputs.stream().map(input -> normalizeCode(input.code())).collect(Collectors.toSet());

        for (var input : inputs) {
            var code = normalizeCode(input.code());
            var packaging = existing.get(code);
            if (packaging == null) {
                packagings.save(new ProductPackaging(product, code, input.name().trim(), input.baseQuantity()));
            } else {
                packaging.update(code, input.name().trim(), input.baseQuantity());
            }
        }
        existing.values().stream()
                .filter(ProductPackaging::isActive)
                .filter(packaging -> !retainedCodes.contains(normalizeCode(packaging.getCode())))
                .forEach(ProductPackaging::deactivate);
    }

    private void ensureUniquePackagingCodes(List<ProductPackagingInput> inputs) {
        var seen = new HashMap<String, Boolean>();
        for (var input : inputs) {
            if (seen.putIfAbsent(normalizeCode(input.code()), true) != null) {
                throw new DomainRuleException("Packaging codes must be unique within a product");
            }
        }
    }

    private ProductResponse toResponse(Product product) {
        return toResponse(product, packagings.findAllByProductIdOrderByCode(product.getId()));
    }

    private ProductResponse toResponse(Product product, List<ProductPackaging> productPackagings) {
        return ProductResponse.from(product, productPackagings);
    }

    private Map<String, Object> snapshot(Product product, List<ProductPackaging> productPackagings) {
        var packageSnapshot = productPackagings.stream().map(packaging -> Map.<String, Object>of(
                "code", packaging.getCode(), "name", packaging.getName(),
                "baseQuantity", packaging.getBaseQuantity(), "active", packaging.isActive())).toList();
        return Map.of("sku", product.getSku(), "name", product.getName(), "category", product.getCategory(),
                "unit", product.getUnit().name(), "specification", product.getSpecification(),
                "minimumQuantity", product.getMinimumQuantity(), "archived", product.isArchived(),
                "packagings", packageSnapshot);
    }

    private Product requireProduct(UUID id) {
        return products.findById(id).orElseThrow(() -> notFound("Product not found"));
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private String cleanFilter(String value) {
        if (value == null) return "";
        return value.trim();
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private ProductPackaging preferPackaging(ProductPackaging first, ProductPackaging second) {
        if (first.isActive() != second.isActive()) return first.isActive() ? first : second;
        if (first.getCreatedAt() == null || second.getCreatedAt() == null) return first;
        return first.getCreatedAt().isAfter(second.getCreatedAt()) ? first : second;
    }
}
