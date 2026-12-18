package com.inventory.inventory.persistence;

import com.inventory.inventory.domain.StockDocumentLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StockDocumentLineRepository extends JpaRepository<StockDocumentLine, UUID> {
    List<StockDocumentLine> findAllByDocumentId(UUID documentId);
}
