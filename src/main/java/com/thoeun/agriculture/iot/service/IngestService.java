package com.thoeun.agriculture.iot.service;

import com.thoeun.agriculture.iot.IotProperties;
import com.thoeun.agriculture.iot.dto.IotDtos.IngestRequest;
import com.thoeun.agriculture.iot.dto.IotDtos.IngestResponse;
import com.thoeun.agriculture.iot.dto.IotDtos.ReadingInput;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.model.IotEnums.CommandStatus;
import com.thoeun.agriculture.iot.model.SensorReading;
import com.thoeun.agriculture.iot.repository.DeviceCommandRepository;
import com.thoeun.agriculture.iot.repository.IotDeviceRepository;
import com.thoeun.agriculture.iot.repository.SensorReadingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** Receives readings from devices and runs them through alert and automation rules. */
@Slf4j
@Service
@RequiredArgsConstructor
public class IngestService {

    // Device clocks drift; readings "from the future" beyond this are stamped with the server time
    private static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(5);

    private final IotDeviceRepository devices;
    private final SensorReadingRepository readings;
    private final DeviceCommandRepository commands;
    private final AlertService alerts;
    private final AutomationService automations;
    private final IotProperties properties;
    private final OfflineMonitor offlineMonitor;

    @Transactional
    public IngestResponse ingest(IotDevice device, IngestRequest request) {
        Instant now = Instant.now();
        Instant lastSeen = device.getLastSeenAt();
        if (lastSeen == null || lastSeen.isBefore(now.minus(device.onlineWindow(properties.onlineWindow())))) {
            log.info("Device connected: {} (#{}){}", device.getName(), device.getDeviceId(),
                    lastSeen == null ? ", first time" : ", back after " + humanize(Duration.between(lastSeen, now)));
        }
        device.setLastSeenAt(now);
        offlineMonitor.resolveOnReport(device);
        if (request.battery() != null) {
            device.setBatteryLevel(request.battery());
        }
        if (request.rssi() != null) {
            device.setSignalStrength(request.rssi());
        }
        if (request.firmware() != null && !request.firmware().isBlank()) {
            device.setFirmwareVersion(request.firmware().trim());
        }
        devices.save(device);

        List<SensorReading> saved = new ArrayList<>();
        for (ReadingInput input : request.readings()) {
            Instant at = input.recordedAt() == null || input.recordedAt().isAfter(now.plus(MAX_CLOCK_SKEW)) ? now : input.recordedAt();
            saved.add(readings.save(SensorReading.builder()
                    .device(device)
                    .metric(input.metric())
                    .value(input.value())
                    .unit(input.unit() == null || input.unit().isBlank() ? null : input.unit().trim())
                    .recordedAt(at)
                    .receivedAt(now)
                    .build()));
        }

        // Oldest first, so rules see readings in the order they happened
        int opened = 0;
        int queued = 0;
        for (SensorReading r : saved.stream().sorted(Comparator.comparing(SensorReading::getRecordedAt)).toList()) {
            opened += alerts.evaluate(device, r.getMetric(), r.getValue());
            queued += automations.evaluate(device, r.getMetric(), r.getValue());
        }
        int pending = commands.findByDeviceAndStatusOrderByCreatedAtAsc(device, CommandStatus.PENDING).size();
        log.info("Readings from {} (#{}): {}{}{}{}", device.getName(), device.getDeviceId(),
                saved.stream().map(r -> r.getMetric() + "=" + r.getValue() + (r.getUnit() == null ? "" : r.getUnit()))
                        .collect(Collectors.joining(", ")),
                request.rssi() == null ? "" : ", rssi " + request.rssi() + " dBm",
                opened > 0 ? ", " + opened + " alert(s) opened" : "",
                queued > 0 ? ", " + queued + " command(s) queued" : "");
        return new IngestResponse(saved.size(), opened, queued, pending);
    }

    static String humanize(Duration d) {
        if (d.toDays() > 0) return d.toDays() + " d";
        if (d.toHours() > 0) return d.toHours() + " h";
        return d.toMinutes() + " min";
    }

    // Daily at 02:30; scheduled tasks run as root, so this covers every organization
    @Scheduled(cron = "0 30 2 * * *")
    @Transactional
    public void purgeOldReadings() {
        int deleted = readings.deleteOlderThan(Instant.now().minus(Duration.ofDays(properties.retentionDays())));
        if (deleted > 0) {
            log.info("Purged {} sensor readings older than {} days", deleted, properties.retentionDays());
        }
    }
}
