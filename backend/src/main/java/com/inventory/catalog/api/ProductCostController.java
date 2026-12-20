package com.inventory.catalog.api;

import com.inventory.catalog.dto.ProductCostRequest;
import com.inventory.catalog.dto.ProductCostResponse;
import com.inventory.catalog.service.ProductCostService;
import com.inventory.identity.domain.InventoryPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog")
public class ProductCostController {
    private final ProductCostService costService;

    public ProductCostController(ProductCostService costService) {
        this.costService = costService;
    }

    @GetMapping("/product-costs")
    public List<ProductCostResponse> current() {
        return costService.current();
    }

    @GetMapping("/products/{productId}/costs")
    public List<ProductCostResponse> history(@PathVariable UUID productId) {
        return costService.history(productId);
    }

    @PostMapping("/products/{productId}/costs")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductCostResponse record(@PathVariable UUID productId, @Valid @RequestBody ProductCostRequest request,
                                      @AuthenticationPrincipal InventoryPrincipal actor) {
        return costService.record(productId, request, actor.id());
    }
}
