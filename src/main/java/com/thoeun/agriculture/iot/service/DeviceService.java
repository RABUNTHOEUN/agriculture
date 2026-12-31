package com.thoeun.agriculture.iot.service;

import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.iot.IotProperties;
import com.thoeun.agriculture.iot.dto.IotDtos.DeviceRequest;
import com.thoeun.agriculture.iot.dto.IotDtos.DeviceResponse;
import com.thoeun.agriculture.iot.dto.IotDtos.DeviceWithKey;
import com.thoeun.agriculture.iot.dto.IotDtos.IotSummary;
import com.thoeun.agriculture.iot.dto.IotDtos.ReadingResponse;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.model.IotEnums;
import com.thoeun.agriculture.iot.repository.*;
import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.models.Field;
import com.thoeun.agriculture.repository.FarmRepository;
import com.thoeun.agriculture.repository.FieldRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Device registry for the dashboard. Everything here is scoped to the current organization. */
@Service
@RequiredArgsConstructor
public class DeviceService {

    private static final int MAX_HISTORY = 5000;

    private final IotDeviceRepository devices;
    private final SensorReadingRepository readings;
    private final AlertRepository alerts;
    private final AlertRuleRepository alertRules;
    private final DeviceCommandRepository commands;
    private final AutomationRuleRepository automations;
    private final FarmRepository farms;
    private final FieldRepository fields;
    private final IotProperties properties;

    @Transactional(readOnly = true)
    public List<DeviceResponse> list() {
        return devices.findAllByOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public DeviceResponse get(Long deviceId) {
        return toResponse(getDevice(deviceId));
    }

    @Transactional
    public DeviceWithKey create(DeviceRequest request) {
        String key = DeviceKeys.generate();
        IotDevice device = IotDevice.builder()
                .name(request.name().trim())
                .kind(request.kind())
                .description(trimToNull(request.description()))
                .apiKeyHash(DeviceKeys.hash(key))
                .apiKeyPrefix(DeviceKeys.displayPrefix(key))
                .enabled(request.enabled() == null || request.enabled())
                .offlineAlerts(request.offlineAlerts())
                .offlineAfterMinutes(request.offlineAfterMinutes())
                .build();
        applyLocation(device, request.farmId(), request.fieldId());
        return new DeviceWithKey(toResponse(devices.save(device)), key);
    }

    @Transactional
    public DeviceResponse update(Long deviceId, DeviceRequest request) {
        IotDevice device = getDevice(deviceId);
        device.setName(request.name().trim());
        device.setKind(request.kind());
        device.setDescription(trimToNull(request.description()));
        if (request.enabled() != null) {
            device.setEnabled(request.enabled());
        }
        device.setOfflineAlerts(request.offlineAlerts());
        device.setOfflineAfterMinutes(request.offlineAfterMinutes());
        applyLocation(device, request.farmId(), request.fieldId());
        return toResponse(devices.save(device));
    }

    /** Issues a new key; the old one stops working immediately. */
    @Transactional
    public DeviceWithKey rotateKey(Long deviceId) {
        IotDevice device = getDevice(deviceId);
        String key = DeviceKeys.generate();
        device.setApiKeyHash(DeviceKeys.hash(key));
        device.setApiKeyPrefix(DeviceKeys.displayPrefix(key));
        return new DeviceWithKey(toResponse(devices.save(device)), key);
    }

    @Transactional
    public void delete(Long deviceId) {
        IotDevice device = getDevice(deviceId);
        // Alerts first: rules bound to this device only ever alert about this device
        alerts.deleteByDevice(device);
        alertRules.deleteByDevice(device);
        commands.deleteByDevice(device);
        automations.deleteByDevice(device);
        readings.deleteByDevice(device);
        devices.delete(device);
    }

    @Transactional(readOnly = true)
    public List<ReadingResponse> latest(Long deviceId) {
        return readings.latestPerMetric(getDevice(deviceId)).stream().map(ReadingResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ReadingResponse> history(Long deviceId, String metric, Instant from, Instant to, Integer limit) {
        Instant end = to == null ? Instant.now() : to;
        Instant start = from == null ? end.minus(Duration.ofDays(1)) : from;
        if (!start.isBefore(end)) {
            throw new BadRequestException("'from' must be before 'to'");
        }
        int size = limit == null ? 1000 : Math.min(Math.max(limit, 1), MAX_HISTORY);
        return readings.history(getDevice(deviceId), metric, start, end, Pageable.ofSize(size)).stream()
                .map(ReadingResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public IotSummary summary() {
        List<DeviceResponse> all = list();
        return new IotSummary(all.size(), all.stream().filter(DeviceResponse::online).count(),
                alerts.countByStatus(IotEnums.AlertStatus.OPEN),
                alerts.findByStatusInOrderByCreatedAtDesc(List.of(IotEnums.AlertStatus.OPEN)).stream()
                        .filter(a -> a.getSeverity() == IotEnums.Severity.CRITICAL).count(),
                commands.findAllByOrderByCreatedAtDesc().stream().filter(c -> c.getStatus().isOpen()).count());
    }

    public IotDevice getDevice(Long deviceId) {
        return devices.findById(deviceId).orElseThrow(() -> new ResourceNotFoundException("Device not found"));
    }

    public DeviceResponse toResponse(IotDevice device) {
        return DeviceResponse.from(device, properties.onlineWindow());
    }

    // Farm and field lookups are organization-filtered, so other organizations' IDs are 404
    private void applyLocation(IotDevice device, Long farmId, Long fieldId) {
        Farm farm = farms.findById(farmId).orElseThrow(() -> new ResourceNotFoundException("Farm not found"));
        device.setFarm(farm);
        if (fieldId == null) {
            device.setField(null);
            return;
        }
        Field field = fields.findById(fieldId).orElseThrow(() -> new ResourceNotFoundException("Field not found"));
        if (!field.getFarm().getFarmId().equals(farm.getFarmId())) {
            throw new BadRequestException("That field belongs to a different farm");
        }
        device.setField(field);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
