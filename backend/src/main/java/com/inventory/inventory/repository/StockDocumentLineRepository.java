package com.inventory.inventory.repository;

import com.inventory.inventory.entity.StockDocumentLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StockDocumentLineRepository extends JpaRepository<StockDocumentLine, UUID> {
    List<StockDocumentLine> findAllByDocumentId(UUID documentId);
    boolean existsByProductId(UUID productId);
}
