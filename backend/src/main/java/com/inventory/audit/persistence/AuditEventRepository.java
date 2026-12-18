package com.inventory.audit.persistence;

import com.inventory.audit.domain.AuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {
    List<AuditEvent> findAllByEntityTypeAndEntityIdOrderByOccurredAtDesc(String entityType, UUID entityId);
}
