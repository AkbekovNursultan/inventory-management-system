package com.inventory.catalog.repository;

import com.inventory.catalog.entity.ProductCost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductCostRepository extends JpaRepository<ProductCost, UUID> {
    List<ProductCost> findAllByProductIdOrderByCreatedAtDesc(UUID productId);

    Optional<ProductCost> findFirstByProductIdOrderByCreatedAtDesc(UUID productId);

    /** The current cost of every product that has one. */
    @Query(value = "SELECT DISTINCT ON (product_id) * FROM product_cost ORDER BY product_id, created_at DESC",
            nativeQuery = true)
    List<ProductCost> findCurrent();
}
