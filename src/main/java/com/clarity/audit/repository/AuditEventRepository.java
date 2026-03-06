package com.clarity.audit.repository;

import com.clarity.audit.entity.AuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/**
 * Repository for {@link AuditEvent} entities.
 * Primarily used for INSERT operations during transactional flows.
 */
@Repository
public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {
}
