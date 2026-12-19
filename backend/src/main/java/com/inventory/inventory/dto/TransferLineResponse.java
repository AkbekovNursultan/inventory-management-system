package com.inventory.inventory.dto;

import com.inventory.inventory.entity.StockDocumentLine;

import java.math.BigDecimal;
import java.util.UUID;

public record TransferLineResponse(int lineNumber, UUID productId, String sku, String productName,
                                   String baseUnit, BigDecimal quantity,
                                   String packageCode, String packageName, BigDecimal packageCount,
                                   BigDecimal packageBaseQuantity) {
    public static TransferLineResponse from(StockDocumentLine line) {
        var product = line.getProduct();
        return new TransferLineResponse(line.getLineNumber(), product.getId(), product.getSku(), product.getName(),
                product.getUnit().name(), line.getQuantity(), line.getPackageCodeSnapshot(),
                line.getPackageNameSnapshot(), line.getPackageCount(), line.getPackageBaseQuantity());
    }
}
