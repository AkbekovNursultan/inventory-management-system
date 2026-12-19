package com.inventory.inventory.service;

import com.inventory.inventory.repository.StockBalanceRepository;
import com.inventory.locations.service.LocationStockGuard;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class InventoryLocationStockGuard implements LocationStockGuard {
    private final StockBalanceRepository balances;

    public InventoryLocationStockGuard(StockBalanceRepository balances) {
        this.balances = balances;
    }

    @Override
    public boolean hasPositiveStock(UUID locationId) {
        return balances.hasPositiveBalanceAt(locationId, BigDecimal.ZERO);
    }
}
