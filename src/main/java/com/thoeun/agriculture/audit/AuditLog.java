package com.thoeun.agriculture.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * One audited event. Rows are written by {@link AuditWriter} over JDBC (inside the
 * transaction of the change they describe) and only read through JPA. Not a
 * {@code @TenantId} entity: platform events have no organization, so
 * {@link AuditService} scopes reads by {@code organizationId} itself.
 */
@Entity
@Table(name = "audit_log", indexes = {
        @Index(name = "idx_audit_org_time", columnList = "organization_id, occurred_at"),
        @Index(name = "idx_audit_entity", columnList = "resource_type, entity_id")
})
@Getter
@NoArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long auditLogId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    // Null for platform-level events (super admins, organizations, unknown sign-in names)
    @Column(name = "organization_id")
    private Long organizationId;

    private Long actorId;

    @Column(length = 100)
    private String actorUsername;

    @Column(nullable = false, length = 40)
    private String action;

    // Permission catalog key, e.g. "farms" or "users"
    @Column(name = "resource_type", nullable = false, length = 40)
    private String resource;

    @Column(name = "entity_id")
    private Long entityId;

    @Column(length = 255)
    private String summary;

    // JSON: {"field": {"from": …, "to": …}} for data changes, or event details
    @Column(columnDefinition = "TEXT")
    private String changes;

    @Column(length = 64)
    private String ipAddress;

    @Column(length = 255)
    private String userAgent;
}
