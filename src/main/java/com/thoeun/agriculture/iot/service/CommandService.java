package com.thoeun.agriculture.iot.service;

import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.iot.IotProperties;
import com.thoeun.agriculture.iot.dto.IotDtos.CommandRequest;
import com.thoeun.agriculture.iot.dto.IotDtos.CommandResponse;
import com.thoeun.agriculture.iot.dto.IotDtos.CommandResultRequest;
import com.thoeun.agriculture.iot.dto.IotDtos.PendingCommand;
import com.thoeun.agriculture.iot.model.DeviceCommand;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.model.IotEnums.CommandSource;
import com.thoeun.agriculture.iot.model.IotEnums.CommandStatus;
import com.thoeun.agriculture.iot.model.IotEnums.DeviceKind;
import com.thoeun.agriculture.iot.repository.DeviceCommandRepository;
import com.thoeun.agriculture.iot.repository.SensorReadingRepository;
import com.thoeun.agriculture.models.Irrigation;
import com.thoeun.agriculture.models.Field;
import com.thoeun.agriculture.repository.IrrigationRepository;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Remote control: commands queued for controller devices (by people or automations),
 * fetched by the device, then reported back. Successful irrigation commands that report
 * the water used are logged as Irrigation records for the device's field.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommandService {

    /** Commands whose successful result is logged as irrigation (when the device reports waterUsed). */
    public static final Set<String> IRRIGATION_ACTIONS = Set.of("IRRIGATE", "PUMP_ON", "VALVE_OPEN");
    private static final String SOIL_MOISTURE = "soil_moisture";

    private final DeviceCommandRepository commands;
    private final DeviceService devices;
    private final SensorReadingRepository readings;
    private final IrrigationRepository irrigations;
    private final IotProperties properties;

    // ---------- dashboard ----------

    @Transactional(readOnly = true)
    public List<CommandResponse> list(Long deviceId) {
        List<DeviceCommand> found = deviceId == null
                ? commands.findAllByOrderByCreatedAtDesc()
                : commands.findByDeviceOrderByCreatedAtDesc(devices.getDevice(deviceId));
        return found.stream().map(CommandResponse::from).toList();
    }

    @Transactional
    public CommandResponse create(CommandRequest request, String username) {
        IotDevice device = devices.getDevice(request.deviceId());
        requireControllable(device);
        return CommandResponse.from(commands.save(DeviceCommand.builder()
                .device(device)
                .action(request.action())
                .payload(request.payload() == null ? new HashMap<>() : new HashMap<>(request.payload()))
                .source(CommandSource.MANUAL)
                .requestedBy(username)
                .expiresAt(Instant.now().plus(properties.commandTtl()))
                .build()));
    }

    /** Queued by an automation rule (no user). */
    @Transactional
    public DeviceCommand queueForAutomation(IotDevice device, String action, Map<String, Object> payload, Long automationRuleId) {
        return commands.save(DeviceCommand.builder()
                .device(device)
                .action(action)
                .payload(payload == null ? new HashMap<>() : new HashMap<>(payload))
                .source(CommandSource.AUTOMATION)
                .automationRuleId(automationRuleId)
                .requestedBy("automation")
                .expiresAt(Instant.now().plus(properties.commandTtl()))
                .build());
    }

    @Transactional
    public CommandResponse cancel(Long commandId) {
        DeviceCommand command = getCommand(commandId);
        if (command.getStatus() != CommandStatus.PENDING) {
            throw new BadRequestException("Only commands the device hasn't fetched yet can be cancelled");
        }
        command.setStatus(CommandStatus.CANCELLED);
        command.setCompletedAt(Instant.now());
        return CommandResponse.from(command);
    }

    public static void requireControllable(IotDevice device) {
        if (device.getKind() == DeviceKind.SENSOR) {
            throw new BadRequestException("Sensors can't receive commands; use a controller device");
        }
        if (!device.isEnabled()) {
            throw new BadRequestException("This device is disabled");
        }
    }

    // ---------- device side ----------

    /** Hands pending commands to the device (oldest first) and marks them SENT; overdue ones expire. */
    @Transactional
    public List<PendingCommand> fetchPending(IotDevice device) {
        Instant now = Instant.now();
        return commands.findByDeviceAndStatusOrderByCreatedAtAsc(device, CommandStatus.PENDING).stream()
                .filter(c -> {
                    if (c.getExpiresAt().isBefore(now)) {
                        c.setStatus(CommandStatus.EXPIRED);
                        c.setCompletedAt(now);
                        return false;
                    }
                    c.setStatus(CommandStatus.SENT);
                    c.setSentAt(now);
                    return true;
                })
                .map(PendingCommand::from)
                .toList();
    }

    @Transactional
    public CommandResponse complete(IotDevice device, Long commandId, CommandResultRequest result) {
        DeviceCommand command = commands.findById(commandId)
                .filter(c -> c.getDevice().getDeviceId().equals(device.getDeviceId()))
                .orElseThrow(() -> new ResourceNotFoundException("Command not found"));
        if (!command.getStatus().isOpen()) {
            throw new BadRequestException("This command is already " + command.getStatus().name().toLowerCase());
        }
        command.setStatus(CommandStatus.valueOf(result.status()));
        command.setCompletedAt(Instant.now());
        command.setResultMessage(result.message());
        command.setResultData(result.data());
        if (command.getStatus() == CommandStatus.SUCCEEDED) {
            logIrrigation(command).ifPresent(command::setIrrigationId);
        }
        return CommandResponse.from(command);
    }

    /**
     * Logs an Irrigation record for the controller's field when an irrigation command reports
     * waterUsed. Moisture before/after come from the result, else from the field's soil
     * moisture sensors; without both, nothing is logged (Irrigation requires them).
     */
    private Optional<Long> logIrrigation(DeviceCommand command) {
        Field field = command.getDevice().getField();
        Map<String, Object> data = command.getResultData();
        if (field == null || data == null || !IRRIGATION_ACTIONS.contains(command.getAction())) {
            return Optional.empty();
        }
        Double waterUsed = number(data.get("waterUsed"));
        if (waterUsed == null || waterUsed <= 0) {
            return Optional.empty();
        }
        Double before = Optional.ofNullable(number(data.get("moistureBefore")))
                .orElseGet(() -> readings.lastForField(field.getFieldId(), SOIL_MOISTURE, command.getCreatedAt())
                        .map(r -> r.getValue()).orElse(null));
        Double after = Optional.ofNullable(number(data.get("moistureAfter")))
                .orElseGet(() -> readings.lastForField(field.getFieldId(), SOIL_MOISTURE, Instant.now())
                        .map(r -> r.getValue()).orElse(null));
        if (!validMoisture(before) || !validMoisture(after)) {
            log.info("Irrigation not logged for command {}: soil moisture before/after unknown", command.getCommandId());
            return Optional.empty();
        }
        Irrigation irrigation = new Irrigation();
        irrigation.setField(field);
        irrigation.setIrrigationDate(LocalDate.now(ZoneId.systemDefault()));
        irrigation.setWaterUsed(BigDecimal.valueOf(waterUsed));
        irrigation.setMoistureLevelBefore(BigDecimal.valueOf(before));
        irrigation.setMoistureLevelAfter(BigDecimal.valueOf(after));
        try {
            return Optional.of(irrigations.save(irrigation).getIrrigationId());
        } catch (ConstraintViolationException e) {
            log.warn("Irrigation not logged for command {}: {}", command.getCommandId(), e.getMessage());
            return Optional.empty();
        }
    }

    // ---------- housekeeping (all organizations: scheduled tasks run as root) ----------

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT1M")
    @Transactional
    public void expireStale() {
        Instant now = Instant.now();
        // A device that fetched a command but never reported back within 6× the TTL has failed
        Instant sentCutoff = now.minus(properties.commandTtl().multipliedBy(6));
        for (DeviceCommand c : commands.findAllByOrderByCreatedAtDesc()) {
            if (c.getStatus() == CommandStatus.PENDING && c.getExpiresAt().isBefore(now)) {
                c.setStatus(CommandStatus.EXPIRED);
                c.setCompletedAt(now);
            } else if (c.getStatus() == CommandStatus.SENT && c.getSentAt() != null && c.getSentAt().isBefore(sentCutoff)) {
                c.setStatus(CommandStatus.FAILED);
                c.setCompletedAt(now);
                c.setResultMessage("No result reported by the device");
            }
        }
    }

    private DeviceCommand getCommand(Long id) {
        return commands.findById(id).orElseThrow(() -> new ResourceNotFoundException("Command not found"));
    }

    private static boolean validMoisture(Double v) {
        return v != null && v > 0 && v <= 100;
    }

    private static Double number(Object value) {
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        if (value instanceof String s) {
            try {
                return Double.valueOf(s);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
