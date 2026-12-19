package com.inventory.inventory.service;

import com.inventory.catalog.entity.Product;
import com.inventory.catalog.repository.ProductPackagingRepository;
import com.inventory.catalog.repository.ProductRepository;
import com.inventory.common.domain.DomainRuleException;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.dto.StockLineRequest;
import com.inventory.inventory.entity.StockDocument;
import com.inventory.inventory.entity.StockDocumentLine;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Locks products and turns requested lines into document lines, converting packages to the base unit.
 * Product rows are always locked in id order. Every change of stock holds these locks, which is what
 * makes the "no archiving while stocked" rule safe.
 */
@Component
class StockLineFactory {
    private final ProductRepository products;
    private final ProductPackagingRepository packagings;

    StockLineFactory(ProductRepository products, ProductPackagingRepository packagings) {
        this.products = products;
        this.packagings = packagings;
    }

    Map<UUID, Product> lockProducts(List<? extends StockLineRequest> requests) {
        var ids = requests.stream().map(StockLineRequest::productId).distinct().sorted().toList();
        var locked = new LinkedHashMap<UUID, Product>();
        for (var id : ids) {
            var product = products.findForUpdate(id).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
            product.ensureAvailableForNewDocuments();
            locked.put(id, product);
        }
        return locked;
    }

    /** @param sortedProductIds ids in ascending order */
    void lockProductsForPosting(Collection<UUID> sortedProductIds, String missingMessage) {
        for (var id : sortedProductIds) {
            var product = products.findForUpdate(id).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.CONFLICT, missingMessage));
            product.ensureAvailableForNewDocuments();
        }
    }

    List<StockDocumentLine> build(StockDocument document, List<? extends StockLineRequest> requests,
                                  Map<UUID, Product> lockedProducts) {
        var lines = new ArrayList<StockDocumentLine>(requests.size());
        for (int index = 0; index < requests.size(); index++) {
            var request = requests.get(index);
            var product = lockedProducts.get(request.productId());
            lines.add(request.packagingId() == null
                    ? directLine(document, product, index + 1, request)
                    : packagedLine(document, product, index + 1, request));
        }
        return lines;
    }

    private StockDocumentLine directLine(StockDocument document, Product product, int lineNumber,
                                         StockLineRequest request) {
        if (request.packageCount() != null || request.sourceQuantityPerPackage() != null) {
            throw new DomainRuleException("Package count and per-package quantity require a packaging selection");
        }
        var quantity = request.quantity();
        if (quantity == null || quantity.signum() <= 0) {
            throw new DomainRuleException(label(document.getDocumentType()) + " quantity must be positive");
        }
        product.validateQuantity(quantity);
        return new StockDocumentLine(document, product, lineNumber, quantity, quantity,
                product.getUnit().name(), null, null, null, null, null);
    }

    private StockDocumentLine packagedLine(StockDocument document, Product product, int lineNumber,
                                           StockLineRequest request) {
        var packaging = packagings.findByIdAndProductIdAndActiveTrue(request.packagingId(), product.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "The selected packaging is not active for this product"));
        var packageCount = request.packageCount();
        if (packageCount == null || packageCount.signum() <= 0 || packageCount.stripTrailingZeros().scale() > 0) {
            throw new DomainRuleException("Package count must be a positive whole number");
        }
        if (request.sourceQuantityPerPackage() != null
                && request.sourceQuantityPerPackage().compareTo(packaging.getBaseQuantity()) != 0) {
            throw new DomainRuleException("Source per-package quantity does not match the catalog conversion");
        }
        var converted = packageCount.multiply(packaging.getBaseQuantity());
        // Receipts report an oversize conversion before a total mismatch; issues and transfers the reverse.
        if (document.getDocumentType() == DocumentType.RECEIPT) product.validateQuantity(converted);
        BigDecimal sourceQuantity = converted;
        if (request.quantity() != null) {
            if (request.quantity().compareTo(converted) != 0) {
                throw new DomainRuleException("Source total quantity does not match package count and conversion");
            }
            sourceQuantity = request.quantity();
        }
        product.validateQuantity(converted);
        return new StockDocumentLine(document, product, lineNumber, converted, sourceQuantity,
                product.getUnit().name(), packaging.getCode(), packaging.getName(), packageCount,
                request.sourceQuantityPerPackage(), packaging.getBaseQuantity());
    }

    private static String label(DocumentType type) {
        return switch (type) {
            case RECEIPT -> "Receipt";
            case ISSUE -> "Issue";
            case TRANSFER -> "Transfer";
            case ADJUSTMENT -> "Adjustment";
        };
    }
}
