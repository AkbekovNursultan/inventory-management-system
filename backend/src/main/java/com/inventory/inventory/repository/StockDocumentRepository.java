package com.inventory.inventory.repository;

import com.inventory.inventory.entity.StockDocument;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.domain.DocumentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

import java.util.UUID;

public interface StockDocumentRepository extends JpaRepository<StockDocument, UUID> {
    List<StockDocument> findAllByDocumentTypeOrderByCreatedAtDesc(DocumentType documentType);
    List<StockDocument> findAllByDocumentTypeAndStatusOrderByCreatedAtDesc(DocumentType documentType,
                                                                            DocumentStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select document from StockDocument document where document.id = :id")
    Optional<StockDocument> findForUpdate(@Param("id") UUID id);
}
