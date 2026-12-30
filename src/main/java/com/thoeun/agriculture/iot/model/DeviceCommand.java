package com.thoeun.agriculture.iot.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.TenantId;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** An instruction for a controller device, e.g. IRRIGATE {durationMinutes: 20}. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "device_command", indexes = @Index(name = "idx_command_device_status", columnList = "device_id, status"))
public class DeviceCommand {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long commandId;

    @TenantId
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private IotDevice device;

    // Upper snake_case, e.g. IRRIGATE, PUMP_ON, VALVE_CLOSE
    @Column(nullable = false, length = 40)
    private String action;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    @Builder.Default
    private Map<String, Object> payload = new HashMap<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    @Builder.Default
    private IotEnums.CommandStatus status = IotEnums.CommandStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private IotEnums.CommandSource source;

    // Set when an automation rule created it
    private Long automationRuleId;

    @Column(length = 50)
    private String requestedBy;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant sentAt;

    private Instant completedAt;

    @Column(length = 255)
    private String resultMessage;

    // Whatever the device reported back, e.g. {waterUsed: 420, moistureAfter: 38}
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private Map<String, Object> resultData;

    // The Irrigation record logged from this command's result, if any
    private Long irrigationId;
}
