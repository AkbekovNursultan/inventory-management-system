package com.inventory.inventory.repository;

import com.inventory.inventory.entity.StockBalance;
import com.inventory.inventory.entity.StockBalanceKey;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockBalanceRepository extends JpaRepository<StockBalance, StockBalanceKey> {
    List<StockBalance> findAllByLocationId(UUID locationId);
    List<StockBalance> findAllByProductId(UUID productId);
    boolean existsByProductIdAndQuantityGreaterThan(UUID productId, BigDecimal quantity);

    @EntityGraph(attributePaths = {"product", "location"})
    List<StockBalance> findAllByProductIdIn(List<UUID> productIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select balance from StockBalance balance where balance.product.id = :productId and balance.location.id = :locationId")
    Optional<StockBalance> findForUpdate(@Param("productId") UUID productId,
                                        @Param("locationId") UUID locationId);

    @Query("select (count(balance) > 0) from StockBalance balance " +
            "where balance.location.id = :locationId and balance.quantity > :zero")
    boolean hasPositiveBalanceAt(@Param("locationId") UUID locationId,
                                @Param("zero") BigDecimal zero);

    @Modifying
    @Query(value = "insert into stock_balance(product_id, location_id, quantity) " +
            "values (:productId, :locationId, 0) on conflict (product_id, location_id) do nothing",
            nativeQuery = true)
    int insertIfAbsent(@Param("productId") UUID productId, @Param("locationId") UUID locationId);
}
