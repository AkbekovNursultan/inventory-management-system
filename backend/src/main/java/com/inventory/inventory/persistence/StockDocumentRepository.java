package com.inventory.inventory.persistence;

import com.inventory.inventory.domain.StockDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StockDocumentRepository extends JpaRepository<StockDocument, UUID> {
}
