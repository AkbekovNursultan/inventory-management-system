package com.inventory.catalog.repository;

import com.inventory.catalog.entity.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID> {
    Optional<Product> findBySku(String sku);
    boolean existsBySku(String sku);
    boolean existsBySkuAndIdNot(String sku, UUID id);

    @Query("""
            select product from Product product
            where (:includeArchived = true or product.archived = false)
              and (:category is null or lower(product.category) = lower(:category))
              and (:query is null or lower(product.name) like lower(concat('%', :query, '%'))
                   or lower(product.sku) like lower(concat('%', :query, '%')))
            order by product.name asc
            """)
    List<Product> search(@Param("includeArchived") boolean includeArchived,
                         @Param("category") String category,
                         @Param("query") String query);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select product from Product product where product.id = :id")
    Optional<Product> findForUpdate(@Param("id") UUID id);
}
