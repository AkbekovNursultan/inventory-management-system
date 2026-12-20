package com.inventory.catalog.service;

import com.inventory.audit.service.AuditService;
import com.inventory.catalog.dto.ProductCostRequest;
import com.inventory.catalog.dto.ProductCostResponse;
import com.inventory.catalog.entity.ProductCost;
import com.inventory.catalog.repository.ProductCostRepository;
import com.inventory.catalog.repository.ProductRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ProductCostService {
    private final ProductCostRepository costs;
    private final ProductRepository products;
    private final AuditService auditService;

    public ProductCostService(ProductCostRepository costs, ProductRepository products, AuditService auditService) {
        this.costs = costs;
        this.products = products;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ProductCostResponse> current() {
        return costs.findCurrent().stream().map(ProductCostResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ProductCostResponse> history(UUID productId) {
        if (!products.existsById(productId)) throw productNotFound();
        return costs.findAllByProductIdOrderByCreatedAtDesc(productId).stream()
                .map(ProductCostResponse::from).toList();
    }

    @Transactional
    public ProductCostResponse record(UUID productId, ProductCostRequest request, UUID actorId) {
        // locking the product keeps the audit "before" value correct when two costs are saved at once
        products.findForUpdate(productId).orElseThrow(this::productNotFound);
        var before = costs.findFirstByProductIdOrderByCreatedAtDesc(productId).map(this::snapshot).orElse(null);
        var cost = costs.saveAndFlush(new ProductCost(productId,
                request.originalAmount(), request.originalCurrency(), request.originalRate(),
                request.massKg(), request.freightCoefficient(), request.freightCurrency(), request.freightRate(),
                actorId));
        auditService.record(actorId, "PRODUCT_COST_RECORDED", "PRODUCT", productId, before, snapshot(cost));
        return ProductCostResponse.from(cost);
    }

    private Map<String, Object> snapshot(ProductCost cost) {
        return Map.of("originalAmount", cost.getOriginalAmount(),
                "originalCurrency", cost.getOriginalCurrency().name(), "originalRate", cost.getOriginalRate(),
                "massKg", cost.getMassKg(), "freightCoefficient", cost.getFreightCoefficient(),
                "freightCurrency", cost.getFreightCurrency().name(), "freightRate", cost.getFreightRate(),
                "totalCostKgs", cost.getTotalCostKgs());
    }

    private ResponseStatusException productNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
    }
}
