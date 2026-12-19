package com.inventory.catalog.repository;

import com.inventory.catalog.entity.ProductPackaging;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProductPackagingRepository extends JpaRepository<ProductPackaging, UUID> {
    List<ProductPackaging> findAllByProductIdOrderByCode(UUID productId);
}
