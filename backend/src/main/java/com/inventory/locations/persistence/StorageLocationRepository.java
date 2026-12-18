package com.inventory.locations.persistence;

import com.inventory.locations.domain.StorageLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StorageLocationRepository extends JpaRepository<StorageLocation, UUID> {
    List<StorageLocation> findAllByActiveTrueOrderByNameAsc();
    boolean existsByNameIgnoreCaseAndActiveTrue(String name);
}
