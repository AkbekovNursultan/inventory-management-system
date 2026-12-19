package com.inventory.inventory.dto;

import com.inventory.inventory.entity.StockDocumentLine;

import java.math.BigDecimal;
import java.util.UUID;

public record ReceiptLineResponse(int lineNumber, UUID productId, String sku, String productName,
                                  String baseUnit, BigDecimal quantity,
                                  BigDecimal sourceQuantity, String sourceUnit,
                                  String packageCode, String packageName, BigDecimal packageCount,
                                  BigDecimal sourceQuantityPerPackage, BigDecimal packageBaseQuantity) {
    public static ReceiptLineResponse from(StockDocumentLine line) {
        var product = line.getProduct();
        return new ReceiptLineResponse(line.getLineNumber(), product.getId(), product.getSku(), product.getName(),
                product.getUnit().name(), line.getQuantity(), line.getSourceQuantity(), line.getSourceUnit(),
                line.getPackageCodeSnapshot(), line.getPackageNameSnapshot(), line.getPackageCount(),
                line.getSourceQuantityPerPackage(), line.getPackageBaseQuantity());
    }
}
