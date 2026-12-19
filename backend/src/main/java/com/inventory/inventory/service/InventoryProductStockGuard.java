package com.inventory.inventory.service;

import com.inventory.catalog.service.ProductStockGuard;
import com.inventory.inventory.repository.StockBalanceRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class InventoryProductStockGuard implements ProductStockGuard {
    private final StockBalanceRepository balances;

    public InventoryProductStockGuard(StockBalanceRepository balances) {
        this.balances = balances;
    }

    @Override
    public boolean hasPositiveStock(UUID productId) {
        return balances.existsByProductIdAndQuantityGreaterThan(productId, BigDecimal.ZERO);
    }
}
