package com.inventory.inventory.service;

import com.inventory.catalog.entity.Product;
import com.inventory.catalog.repository.ProductRepository;
import com.inventory.inventory.dto.StockLocationBalanceResponse;
import com.inventory.inventory.dto.StockProductResponse;
import com.inventory.inventory.repository.StockBalanceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class StockQueryService {
    private final ProductRepository products;
    private final StockBalanceRepository balances;

    public StockQueryService(ProductRepository products, StockBalanceRepository balances) {
        this.products = products;
        this.balances = balances;
    }

    @Transactional(readOnly = true)
    public List<StockProductResponse> list(String query, String category, UUID locationId, boolean belowMinimum) {
        var matchingProducts = products.search(false, clean(category), clean(query));
        if (matchingProducts.isEmpty()) return List.of();

        var productIds = matchingProducts.stream().map(Product::getId).toList();
        var byProduct = new HashMap<UUID, List<StockLocationBalanceResponse>>();
        var totals = new HashMap<UUID, BigDecimal>();
        for (var balance : balances.findAllByProductIdIn(productIds)) {
            var productId = balance.getProduct().getId();
            totals.merge(productId, balance.getQuantity(), BigDecimal::add);
            if (locationId == null || balance.getLocation().getId().equals(locationId)) {
                byProduct.computeIfAbsent(productId, ignored -> new ArrayList<>())
                        .add(StockLocationBalanceResponse.from(balance));
            }
        }

        return matchingProducts.stream().map(product -> {
                    var total = totals.getOrDefault(product.getId(), BigDecimal.ZERO);
                    var locations = byProduct.getOrDefault(product.getId(), List.of());
                    return StockProductResponse.from(product, total, locations);
                })
                .filter(stock -> !belowMinimum || stock.belowMinimum())
                .toList();
    }

    private String clean(String filter) {
        return filter == null ? "" : filter.trim();
    }
}
