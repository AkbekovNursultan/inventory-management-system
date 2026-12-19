package com.inventory.catalog.service;

import java.util.UUID;

public interface ProductHistoryGuard {
    boolean hasDocumentLines(UUID productId);
}
