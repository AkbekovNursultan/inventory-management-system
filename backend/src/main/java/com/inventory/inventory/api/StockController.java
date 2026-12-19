package com.inventory.inventory.api;

import com.inventory.inventory.dto.StockProductResponse;
import com.inventory.inventory.service.StockQueryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/stock")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class StockController {
    private final StockQueryService stockQueryService;

    public StockController(StockQueryService stockQueryService) {
        this.stockQueryService = stockQueryService;
    }

    @GetMapping
    public List<StockProductResponse> list(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) UUID locationId,
            @RequestParam(defaultValue = "false") boolean belowMinimum) {
        return stockQueryService.list(query, category, locationId, belowMinimum);
    }
}
