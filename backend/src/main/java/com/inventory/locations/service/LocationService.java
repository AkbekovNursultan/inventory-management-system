package com.inventory.locations.service;

import com.inventory.audit.service.AuditService;
import com.inventory.locations.dto.LocationRequest;
import com.inventory.locations.dto.LocationResponse;
import com.inventory.locations.entity.StorageLocation;
import com.inventory.locations.repository.StorageLocationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class LocationService {
    private static final String ENTITY_TYPE = "LOCATION";

    private final StorageLocationRepository locations;
    private final LocationStockGuard stockGuard;
    private final AuditService auditService;

    public LocationService(StorageLocationRepository locations, LocationStockGuard stockGuard,
                           AuditService auditService) {
        this.locations = locations;
        this.stockGuard = stockGuard;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<LocationResponse> list(boolean includeInactive) {
        var results = includeInactive ? locations.findAllByOrderByNameAsc()
                : locations.findAllByActiveTrueOrderByNameAsc();
        return results.stream().map(LocationResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public LocationResponse get(UUID id) {
        return LocationResponse.from(requireLocation(id));
    }

    @Transactional
    public LocationResponse create(LocationRequest request, UUID actorId) {
        var name = request.name().trim();
        if (locations.existsByNameIgnoreCaseAndActiveTrue(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An active location already uses this name");
        }
        var created = locations.saveAndFlush(new StorageLocation(name));
        auditService.record(actorId, "LOCATION_CREATED", ENTITY_TYPE, created.getId(), null, snapshot(created));
        return LocationResponse.from(created);
    }

    @Transactional
    public LocationResponse rename(UUID id, LocationRequest request, UUID actorId) {
        var location = locations.findForUpdate(id).orElseThrow(() -> notFound());
        var name = request.name().trim();
        if (location.isActive() && locations.existsByNameIgnoreCaseAndActiveTrueAndIdNot(name, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An active location already uses this name");
        }
        if (location.getName().equals(name)) return LocationResponse.from(location);
        var before = snapshot(location);
        location.rename(name);
        auditService.record(actorId, "LOCATION_RENAMED", ENTITY_TYPE, id, before, snapshot(location));
        return LocationResponse.from(location);
    }

    @Transactional
    public LocationResponse setActive(UUID id, boolean active, UUID actorId) {
        var location = locations.findForUpdate(id).orElseThrow(() -> notFound());
        if (location.isActive() == active) return LocationResponse.from(location);

        if (active && locations.existsByNameIgnoreCaseAndActiveTrueAndIdNot(location.getName(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An active location already uses this name");
        }
        if (!active && stockGuard.hasPositiveStock(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A location with positive stock cannot be deactivated");
        }

        var before = snapshot(location);
        if (active) location.activate(); else location.deactivate();
        auditService.record(actorId, active ? "LOCATION_ACTIVATED" : "LOCATION_DEACTIVATED",
                ENTITY_TYPE, id, before, snapshot(location));
        return LocationResponse.from(location);
    }

    private StorageLocation requireLocation(UUID id) {
        return locations.findById(id).orElseThrow(() -> notFound());
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Location not found");
    }

    private Map<String, Object> snapshot(StorageLocation location) {
        return Map.of("name", location.getName(), "active", location.isActive());
    }
}
