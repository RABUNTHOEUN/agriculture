package com.thoeun.agriculture.iot.repository;

import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.model.SensorReading;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SensorReadingRepository extends JpaRepository<SensorReading, Long> {

    @Query("""
            select r from SensorReading r where r.device = :device and r.metric = :metric
            and r.recordedAt >= :from and r.recordedAt <= :to order by r.recordedAt asc""")
    List<SensorReading> history(@Param("device") IotDevice device, @Param("metric") String metric,
                                @Param("from") Instant from, @Param("to") Instant to, Pageable limit);

    // Latest reading of each metric for a device
    @Query("""
            select r from SensorReading r where r.device = :device and r.recordedAt = (
              select max(r2.recordedAt) from SensorReading r2 where r2.device = r.device and r2.metric = r.metric)
            order by r.metric""")
    List<SensorReading> latestPerMetric(@Param("device") IotDevice device);

    // Latest value of a metric among a field's devices before a moment (soil moisture before irrigating)
    @Query("""
            select r from SensorReading r where r.device.field.fieldId = :fieldId and r.metric = :metric
            and r.recordedAt <= :before order by r.recordedAt desc""")
    List<SensorReading> latestForField(@Param("fieldId") Long fieldId, @Param("metric") String metric,
                                       @Param("before") Instant before, Pageable limit);

    default Optional<SensorReading> lastForField(Long fieldId, String metric, Instant before) {
        return latestForField(fieldId, metric, before, Pageable.ofSize(1)).stream().findFirst();
    }

    @Modifying
    @Query("delete from SensorReading r where r.device = :device")
    void deleteByDevice(@Param("device") IotDevice device);

    // Retention cleanup; runs as root so it covers every organization
    @Modifying
    @Query("delete from SensorReading r where r.recordedAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
