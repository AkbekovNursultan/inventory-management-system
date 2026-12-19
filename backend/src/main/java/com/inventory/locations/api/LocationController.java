package com.inventory.locations.api;

import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.locations.dto.LocationRequest;
import com.inventory.locations.dto.LocationResponse;
import com.inventory.locations.dto.LocationStatusRequest;
import com.inventory.locations.service.LocationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/locations")
public class LocationController {
    private final LocationService locationService;

    public LocationController(LocationService locationService) {
        this.locationService = locationService;
    }

    @GetMapping
    public List<LocationResponse> list(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return locationService.list(includeInactive);
    }

    @GetMapping("/{locationId}")
    public LocationResponse get(@PathVariable UUID locationId) {
        return locationService.get(locationId);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public LocationResponse create(@Valid @RequestBody LocationRequest request,
                                   @AuthenticationPrincipal InventoryPrincipal actor) {
        return locationService.create(request, actor.id());
    }

    @PutMapping("/{locationId}")
    @PreAuthorize("hasRole('ADMIN')")
    public LocationResponse rename(@PathVariable UUID locationId, @Valid @RequestBody LocationRequest request,
                                   @AuthenticationPrincipal InventoryPrincipal actor) {
        return locationService.rename(locationId, request, actor.id());
    }

    @PatchMapping("/{locationId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public LocationResponse changeStatus(@PathVariable UUID locationId,
                                         @Valid @RequestBody LocationStatusRequest request,
                                         @AuthenticationPrincipal InventoryPrincipal actor) {
        return locationService.setActive(locationId, request.active(), actor.id());
    }
}
