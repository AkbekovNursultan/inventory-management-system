package com.inventory.inventory.repository;

import com.inventory.inventory.entity.StockDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StockDocumentRepository extends JpaRepository<StockDocument, UUID> {
}
