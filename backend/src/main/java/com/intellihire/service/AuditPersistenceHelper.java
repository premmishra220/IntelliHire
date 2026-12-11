package com.intellihire.service;

import com.intellihire.entity.AuditLog;
import com.intellihire.repository.AuditLogRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Separate Spring bean isolating {@link AuditLog} persistence in a {@code REQUIRES_NEW}
 * transaction so audit persistence failures never mark the caller's business transaction rollback-only.
 */
@Component
public class AuditPersistenceHelper {

    private final AuditLogRepository auditLogRepository;

    public AuditPersistenceHelper(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog saveInNewTransaction(AuditLog entry) {
        return auditLogRepository.save(entry);
    }
}
