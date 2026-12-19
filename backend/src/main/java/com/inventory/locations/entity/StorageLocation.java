package com.inventory.locations.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "location")
public class StorageLocation {
    @Id
    private UUID id;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected StorageLocation() {
    }

    public StorageLocation(String name) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.active = true;
    }

    public void deactivate() { this.active = false; }
    public void activate() { this.active = true; }
    public void rename(String name) { this.name = name; }
    public UUID getId() { return id; }
    public String getName() { return name; }
    public boolean isActive() { return active; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
