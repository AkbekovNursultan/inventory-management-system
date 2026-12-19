package com.inventory.catalog.api;

import com.inventory.catalog.dto.ProductRequest;
import com.inventory.catalog.dto.ProductResponse;
import com.inventory.catalog.service.ProductService;
import com.inventory.identity.domain.InventoryPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/products")
public class ProductController {
    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    public List<ProductResponse> list(@RequestParam(defaultValue = "false") boolean includeArchived,
                                      @RequestParam(required = false) String category,
                                      @RequestParam(required = false, name = "q") String query) {
        return productService.list(includeArchived, category, query);
    }

    @GetMapping("/{productId}")
    public ProductResponse get(@PathVariable UUID productId) {
        return productService.get(productId);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse create(@Valid @RequestBody ProductRequest request,
                                  @AuthenticationPrincipal InventoryPrincipal actor) {
        return productService.create(request, actor.id());
    }

    @PutMapping("/{productId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse update(@PathVariable UUID productId, @Valid @RequestBody ProductRequest request,
                                  @AuthenticationPrincipal InventoryPrincipal actor) {
        return productService.update(productId, request, actor.id());
    }

    @PatchMapping("/{productId}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse archive(@PathVariable UUID productId,
                                   @AuthenticationPrincipal InventoryPrincipal actor) {
        return productService.setArchived(productId, true, actor.id());
    }

    @PatchMapping("/{productId}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse restore(@PathVariable UUID productId,
                                   @AuthenticationPrincipal InventoryPrincipal actor) {
        return productService.setArchived(productId, false, actor.id());
    }
}
