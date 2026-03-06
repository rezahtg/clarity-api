package com.clarity.audit.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable audit event record.
 *
 * <p>
 * Every state-changing operation (transaction creation, recurring rule trigger,
 * config change, etc.) is logged here. INSERT-ONLY – events are never modified
 * or deleted. Payload is stored as a JSON string for flexible schema evolution.
 * </p>
 *
 * <p>
 * Audit events are written <strong>inside the same DB transaction</strong>
 * as the operation they record. If the transaction rolls back, the audit
 * event is also rolled back – maintaining consistency.
 * </p>
 */
@Entity
@Table(name = "audit_event")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "household_id")
    private UUID householdId;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "action", nullable = false, length = 50)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 50)
    private String entityType;

    @Column(name = "entity_id")
    private UUID entityId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", columnDefinition = "jsonb")
    private String payload;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "created_at", updatable = false, nullable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }

    // ── Factory Method ──────────────────────────────────────

    /**
     * Creates an audit event for a financial operation.
     *
     * @param householdId the household scope
     * @param actorId     the user who performed the action
     * @param action      action name (e.g., "QUICK_ADD", "RECURRING_TRIGGER")
     * @param entityType  entity type (e.g., "TRANSACTION", "RECURRING_RULE")
     * @param entityId    the affected entity's ID
     * @param payload     JSON payload with operation details
     * @return a new, unsaved AuditEvent
     */
    public static AuditEvent create(UUID householdId, UUID actorId, String action,
            String entityType, UUID entityId, String payload) {
        AuditEvent event = new AuditEvent();
        event.householdId = householdId;
        event.actorId = actorId;
        event.action = action;
        event.entityType = entityType;
        event.entityId = entityId;
        event.payload = payload;
        return event;
    }

    // ── Getters (no setters – immutable) ────────────────────

    public UUID getId() {
        return id;
    }

    public UUID getHouseholdId() {
        return householdId;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public String getPayload() {
        return payload;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }
}
