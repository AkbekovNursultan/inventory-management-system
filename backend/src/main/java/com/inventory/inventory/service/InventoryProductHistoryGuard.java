package com.inventory.inventory.service;

import com.inventory.catalog.service.ProductHistoryGuard;
import com.inventory.inventory.repository.StockDocumentLineRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class InventoryProductHistoryGuard implements ProductHistoryGuard {
    private final StockDocumentLineRepository documentLines;

    public InventoryProductHistoryGuard(StockDocumentLineRepository documentLines) {
        this.documentLines = documentLines;
    }

    @Override
    public boolean hasDocumentLines(UUID productId) {
        return documentLines.existsByProductId(productId);
    }
}
