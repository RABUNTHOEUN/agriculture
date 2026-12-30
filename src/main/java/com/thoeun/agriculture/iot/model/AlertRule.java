package com.thoeun.agriculture.iot.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.TenantId;

import java.time.Instant;

/** "When <metric> <operator> <threshold> on <device or any device>, raise an alert." */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "alert_rule")
public class AlertRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long alertRuleId;

    @TenantId
    @Column(name = "organization_id")
    private Long organizationId;

    @Column(nullable = false, length = 100)
    private String name;

    // Null = applies to every device of the organization
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "device_id")
    private IotDevice device;

    @Column(nullable = false, length = 40)
    private String metric;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private IotEnums.Operator operator;

    @Column(nullable = false)
    private double threshold;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Builder.Default
    private IotEnums.Severity severity = IotEnums.Severity.WARNING;

    // Resolve the open alert automatically once readings are back to normal
    @Column(nullable = false)
    @Builder.Default
    private boolean autoResolve = true;

    @Column(nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
