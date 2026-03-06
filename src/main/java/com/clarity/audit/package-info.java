/**
 * Audit module – Immutable event log for all state-changing operations.
 *
 * <p>
 * Every financial mutation, config change, and security event is recorded
 * as an {@code audit_event} with actor, action, entity reference, and
 * JSONB payload. INSERT-ONLY, never update or delete.
 * </p>
 */
package com.clarity.audit;
