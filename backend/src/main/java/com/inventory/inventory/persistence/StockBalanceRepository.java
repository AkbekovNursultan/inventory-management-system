package com.inventory.inventory.persistence;

import com.inventory.inventory.domain.StockBalance;
import com.inventory.inventory.domain.StockBalanceKey;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockBalanceRepository extends JpaRepository<StockBalance, StockBalanceKey> {
    List<StockBalance> findAllByLocationId(UUID locationId);
    List<StockBalance> findAllByProductId(UUID productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select balance from StockBalance balance where balance.product.id = :productId and balance.location.id = :locationId")
    Optional<StockBalance> findForUpdate(@Param("productId") UUID productId,
                                        @Param("locationId") UUID locationId);
}
