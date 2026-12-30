package com.thoeun.agriculture.iot.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.TenantId;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * "When <metric> <operator> <threshold> (from a device, or any), send <action> to
 * <target device>", at most once per cooldown and never while a previous run is open.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "automation_rule")
public class AutomationRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long automationRuleId;

    @TenantId
    @Column(name = "organization_id")
    private Long organizationId;

    @Column(nullable = false, length = 100)
    private String name;

    // Null = a reading from any device triggers it
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_device_id")
    private IotDevice sourceDevice;

    @Column(nullable = false, length = 40)
    private String metric;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private IotEnums.Operator operator;

    @Column(nullable = false)
    private double threshold;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_device_id", nullable = false)
    private IotDevice targetDevice;

    @Column(nullable = false, length = 40)
    private String action;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    @Builder.Default
    private Map<String, Object> payload = new HashMap<>();

    @Column(nullable = false)
    @Builder.Default
    private int cooldownMinutes = 60;

    @Column(nullable = false)
    @Builder.Default
    private boolean enabled = true;

    private Instant lastTriggeredAt;

    @Column(nullable = false)
    @Builder.Default
    private int triggerCount = 0;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
