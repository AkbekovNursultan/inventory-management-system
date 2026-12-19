package com.inventory.locations.repository;

import com.inventory.locations.entity.StorageLocation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface StorageLocationRepository extends JpaRepository<StorageLocation, UUID> {
    List<StorageLocation> findAllByActiveTrueOrderByNameAsc();
    List<StorageLocation> findAllByOrderByNameAsc();
    java.util.Optional<StorageLocation> findByIdAndActiveTrue(UUID id);
    boolean existsByNameIgnoreCaseAndActiveTrue(String name);
    boolean existsByNameIgnoreCaseAndActiveTrueAndIdNot(String name, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select location from StorageLocation location where location.id = :id")
    java.util.Optional<StorageLocation> findForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select location from StorageLocation location where location.id = :id and location.active = true")
    java.util.Optional<StorageLocation> findActiveForUpdate(@Param("id") UUID id);
}
