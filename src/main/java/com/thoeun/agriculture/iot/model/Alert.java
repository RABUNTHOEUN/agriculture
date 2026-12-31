package com.thoeun.agriculture.iot.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.TenantId;

import java.time.Instant;

/** A rule that fired. At most one unresolved alert exists per rule and device. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "iot_alert", indexes = @Index(name = "idx_alert_rule_device_status", columnList = "alert_rule_id, device_id, status"))
public class Alert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long alertId;

    @TenantId
    @Column(name = "organization_id")
    private Long organizationId;

    // Null for "device offline" alerts, which the system raises without a rule (OfflineMonitor)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "alert_rule_id")
    private AlertRule rule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private IotDevice device;

    @Column(nullable = false, length = 40)
    private String metric;

    // The reading that triggered it, and the latest one while it stays open
    @Column(nullable = false)
    private double triggerValue;

    // "last_value" is reserved in MySQL 8 (window function); H2 tests won't catch that
    @Column(name = "latest_value", nullable = false)
    private double lastValue;

    @Column(nullable = false, length = 255)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private IotEnums.Severity severity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 14)
    @Builder.Default
    private IotEnums.AlertStatus status = IotEnums.AlertStatus.OPEN;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    private Instant acknowledgedAt;

    @Column(length = 50)
    private String acknowledgedBy;

    private Instant resolvedAt;

    @Column(length = 50)
    private String resolvedBy;
}
