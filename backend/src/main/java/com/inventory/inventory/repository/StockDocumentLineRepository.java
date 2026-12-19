package com.inventory.inventory.repository;

import com.inventory.inventory.entity.StockDocumentLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface StockDocumentLineRepository extends JpaRepository<StockDocumentLine, UUID> {
    List<StockDocumentLine> findAllByDocumentId(UUID documentId);
    List<StockDocumentLine> findAllByDocumentIdOrderByLineNumber(UUID documentId);
    boolean existsByProductId(UUID productId);

    @Modifying
    @Query("delete from StockDocumentLine line where line.document.id = :documentId")
    int deleteForDocument(@Param("documentId") UUID documentId);
}
