package com.thoeun.agriculture.iot.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.models.Field;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.TenantId;

import java.time.Duration;
import java.time.Instant;

/** A sensor or controller in the field. Authenticates to the device API with a secret key. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "iot_device", indexes = @Index(name = "idx_iot_device_key", columnList = "apiKeyHash", unique = true))
public class IotDevice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long deviceId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IotEnums.DeviceKind kind;

    @Column(length = 255)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "farm_id", nullable = false)
    private Farm farm;

    // Optional: where in the farm it is (used to log irrigation per field)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "field_id")
    private Field field;

    // SHA-256 of the device key; the key itself is shown once and never stored
    @Column(nullable = false, length = 64)
    private String apiKeyHash;

    // First characters of the key, so people can tell keys apart
    @Column(nullable = false, length = 16)
    private String apiKeyPrefix;

    @Column(nullable = false)
    @Builder.Default
    private boolean enabled = true;

    private Instant lastSeenAt;

    // Last reported battery (%) and signal strength (dBm), if the device sends them
    private Double batteryLevel;

    private Integer signalStrength;

    @Column(length = 50)
    private String firmwareVersion;

    // Offline alerts: null = on. A boxed Boolean because adding a NOT NULL column to existing
    // MySQL rows fills in false, which would silently turn them off
    private Boolean offlineAlerts;

    // Minutes without data before the device counts as offline; null = app.iot.online-window
    private Integer offlineAfterMinutes;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    public boolean offlineAlertsEnabled() {
        return offlineAlerts == null || offlineAlerts;
    }

    /** How long this device may stay silent before it counts as offline. */
    public Duration onlineWindow(Duration fallback) {
        return offlineAfterMinutes == null ? fallback : Duration.ofMinutes(offlineAfterMinutes);
    }

    @JsonProperty("farmId")
    public Long getFarmId() {
        return farm == null ? null : farm.getFarmId();
    }

    @JsonProperty("fieldId")
    public Long getFieldId() {
        return field == null ? null : field.getFieldId();
    }
}
