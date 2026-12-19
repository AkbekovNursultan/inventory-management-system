package com.inventory.audit.service;

import com.inventory.audit.entity.AuditEvent;
import com.inventory.audit.repository.AuditEventRepository;
import com.inventory.identity.entity.UserAccount;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {
    private final AuditEventRepository auditEvents;
    private final EntityManager entityManager;

    public AuditService(AuditEventRepository auditEvents, EntityManager entityManager) {
        this.auditEvents = auditEvents;
        this.entityManager = entityManager;
    }

    /** Must run inside the transaction of the change it records, so both commit or neither does. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID actorId, String action, String entityType, UUID entityId,
                       Map<String, Object> before, Map<String, Object> after) {
        var actor = entityManager.getReference(UserAccount.class, actorId);
        auditEvents.save(new AuditEvent(actor, action, entityType, entityId, before, after));
    }
}
