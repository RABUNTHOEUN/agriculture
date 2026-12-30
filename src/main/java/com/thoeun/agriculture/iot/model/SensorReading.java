package com.thoeun.agriculture.iot.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.TenantId;

import java.time.Instant;

/** One measurement, e.g. soil_moisture = 31.5 (%) at a point in time. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "sensor_reading", indexes = @Index(name = "idx_reading_device_metric_time", columnList = "device_id, metric, recordedAt"))
public class SensorReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long readingId;

    @TenantId
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private IotDevice device;

    // Lowercase snake_case, e.g. soil_moisture, temperature, humidity
    @Column(nullable = false, length = 40)
    private String metric;

    @Column(name = "reading_value", nullable = false)
    private double value;

    @Column(length = 16)
    private String unit;

    // When the device measured it (falls back to receivedAt)
    @Column(nullable = false)
    private Instant recordedAt;

    @Column(nullable = false)
    @Builder.Default
    private Instant receivedAt = Instant.now();
}
