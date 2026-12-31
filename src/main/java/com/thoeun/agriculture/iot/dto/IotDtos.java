package com.thoeun.agriculture.iot.dto;

import com.thoeun.agriculture.iot.model.Alert;
import com.thoeun.agriculture.iot.model.AlertRule;
import com.thoeun.agriculture.iot.model.AutomationRule;
import com.thoeun.agriculture.iot.model.DeviceCommand;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.model.IotEnums;
import com.thoeun.agriculture.iot.model.SensorReading;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Request and response shapes of the IoT API, grouped in one place. */
public final class IotDtos {

    private IotDtos() {
    }

    public static final String METRIC = "^[a-z][a-z0-9_]{1,39}$";
    public static final String METRIC_MESSAGE = "Metric must be lowercase snake_case, e.g. soil_moisture";
    public static final String ACTION = "^[A-Z][A-Z0-9_]{1,39}$";
    public static final String ACTION_MESSAGE = "Action must be UPPER_SNAKE_CASE, e.g. IRRIGATE";

    // ---------- devices ----------

    public record DeviceRequest(
            @NotBlank(message = "Name is required") @Size(min = 2, max = 100) String name,
            @NotNull(message = "Kind is required") IotEnums.DeviceKind kind,
            @Size(max = 255) String description,
            @NotNull(message = "farmId is required") Long farmId,
            Long fieldId,
            Boolean enabled,
            // Null = on
            Boolean offlineAlerts,
            // Null = the default online window (app.iot.online-window); up to a week
            @Min(value = 1, message = "Offline after must be at least 1 minute") @Max(value = 10080, message = "Offline after can be at most 10080 minutes (a week)")
            Integer offlineAfterMinutes) {
    }

    public record DeviceResponse(Long deviceId, String name, IotEnums.DeviceKind kind, String description,
                                 Long farmId, String farmName, Long fieldId, String fieldName, boolean enabled,
                                 boolean online, Instant lastSeenAt, Double batteryLevel, Integer signalStrength,
                                 String firmwareVersion, String apiKeyPrefix, Instant createdAt,
                                 boolean offlineAlerts, Integer offlineAfterMinutes) {
        public static DeviceResponse from(IotDevice d, Duration onlineWindow) {
            boolean online = d.isEnabled() && d.getLastSeenAt() != null
                    && d.getLastSeenAt().isAfter(Instant.now().minus(d.onlineWindow(onlineWindow)));
            return new DeviceResponse(d.getDeviceId(), d.getName(), d.getKind(), d.getDescription(),
                    d.getFarm().getFarmId(), d.getFarm().getName(),
                    d.getField() == null ? null : d.getField().getFieldId(),
                    d.getField() == null ? null : d.getField().getFieldName(),
                    d.isEnabled(), online, d.getLastSeenAt(), d.getBatteryLevel(), d.getSignalStrength(),
                    d.getFirmwareVersion(), d.getApiKeyPrefix(), d.getCreatedAt(),
                    d.offlineAlertsEnabled(), d.getOfflineAfterMinutes());
        }
    }

    /** Returned on create and key rotation only: the plain key is never shown again. */
    public record DeviceWithKey(DeviceResponse device, String apiKey) {
    }

    public record ReadingResponse(String metric, double value, String unit, Instant recordedAt) {
        public static ReadingResponse from(SensorReading r) {
            return new ReadingResponse(r.getMetric(), r.getValue(), r.getUnit(), r.getRecordedAt());
        }
    }

    // ---------- device API (called by the hardware) ----------

    public record ReadingInput(
            @NotBlank @Pattern(regexp = METRIC, message = METRIC_MESSAGE) String metric,
            @NotNull(message = "value is required") Double value,
            @Size(max = 16) String unit,
            // Optional; defaults to the time the server receives it
            Instant recordedAt) {
    }

    public record IngestRequest(
            @NotEmpty(message = "At least one reading is required") @Size(max = 100, message = "At most 100 readings per request")
            List<@Valid ReadingInput> readings,
            @DecimalMin("0") @DecimalMax("100") Double battery,
            @Min(-200) @Max(50) Integer rssi,
            @Size(max = 50) String firmware) {
    }

    public record IngestResponse(int accepted, int alertsOpened, int commandsQueued, int pendingCommands) {
    }

    /** What a device sees when it fetches its commands. */
    public record PendingCommand(Long commandId, String action, Map<String, Object> payload, Instant expiresAt) {
        public static PendingCommand from(DeviceCommand c) {
            return new PendingCommand(c.getCommandId(), c.getAction(), c.getPayload(), c.getExpiresAt());
        }
    }

    public record CommandResultRequest(
            @NotNull(message = "status is required") @Pattern(regexp = "SUCCEEDED|FAILED", message = "status must be SUCCEEDED or FAILED") String status,
            @Size(max = 255) String message,
            // e.g. {waterUsed: 420, moistureBefore: 21, moistureAfter: 38}
            Map<String, Object> data) {
    }

    // ---------- commands (dashboard) ----------

    public record CommandRequest(
            @NotNull(message = "deviceId is required") Long deviceId,
            @NotBlank @Pattern(regexp = ACTION, message = ACTION_MESSAGE) String action,
            Map<String, Object> payload) {
    }

    public record CommandResponse(Long commandId, Long deviceId, String deviceName, String action, Map<String, Object> payload,
                                  IotEnums.CommandStatus status, IotEnums.CommandSource source, Long automationRuleId,
                                  String requestedBy, Instant createdAt, Instant expiresAt, Instant sentAt, Instant completedAt,
                                  String resultMessage, Map<String, Object> resultData, Long irrigationId) {
        public static CommandResponse from(DeviceCommand c) {
            return new CommandResponse(c.getCommandId(), c.getDevice().getDeviceId(), c.getDevice().getName(), c.getAction(),
                    c.getPayload(), c.getStatus(), c.getSource(), c.getAutomationRuleId(), c.getRequestedBy(), c.getCreatedAt(),
                    c.getExpiresAt(), c.getSentAt(), c.getCompletedAt(), c.getResultMessage(), c.getResultData(), c.getIrrigationId());
        }
    }

    // ---------- alerts ----------

    public record AlertRuleRequest(
            @NotBlank(message = "Name is required") @Size(max = 100) String name,
            // Null = every device
            Long deviceId,
            @NotBlank @Pattern(regexp = METRIC, message = METRIC_MESSAGE) String metric,
            @NotNull(message = "operator is required") IotEnums.Operator operator,
            @NotNull(message = "threshold is required") Double threshold,
            @NotNull(message = "severity is required") IotEnums.Severity severity,
            Boolean autoResolve,
            Boolean enabled) {
    }

    public record AlertRuleResponse(Long alertRuleId, String name, Long deviceId, String deviceName, String metric,
                                    IotEnums.Operator operator, double threshold, IotEnums.Severity severity,
                                    boolean autoResolve, boolean enabled, Instant createdAt) {
        public static AlertRuleResponse from(AlertRule r) {
            return new AlertRuleResponse(r.getAlertRuleId(), r.getName(),
                    r.getDevice() == null ? null : r.getDevice().getDeviceId(),
                    r.getDevice() == null ? null : r.getDevice().getName(),
                    r.getMetric(), r.getOperator(), r.getThreshold(), r.getSeverity(), r.isAutoResolve(), r.isEnabled(), r.getCreatedAt());
        }
    }

    public record AlertResponse(Long alertId, Long alertRuleId, String ruleName, Long deviceId, String deviceName,
                                String metric, double triggerValue, double lastValue, String message,
                                IotEnums.Severity severity, IotEnums.AlertStatus status, Instant createdAt,
                                Instant acknowledgedAt, String acknowledgedBy, Instant resolvedAt, String resolvedBy) {
        public static AlertResponse from(Alert a) {
            AlertRule rule = a.getRule();
            return new AlertResponse(a.getAlertId(), rule == null ? null : rule.getAlertRuleId(),
                    rule == null ? "Device offline" : rule.getName(),
                    a.getDevice().getDeviceId(), a.getDevice().getName(), a.getMetric(), a.getTriggerValue(), a.getLastValue(),
                    a.getMessage(), a.getSeverity(), a.getStatus(), a.getCreatedAt(), a.getAcknowledgedAt(),
                    a.getAcknowledgedBy(), a.getResolvedAt(), a.getResolvedBy());
        }
    }

    // ---------- automations ----------

    public record AutomationRuleRequest(
            @NotBlank(message = "Name is required") @Size(max = 100) String name,
            // Null = a reading from any device
            Long sourceDeviceId,
            @NotBlank @Pattern(regexp = METRIC, message = METRIC_MESSAGE) String metric,
            @NotNull(message = "operator is required") IotEnums.Operator operator,
            @NotNull(message = "threshold is required") Double threshold,
            @NotNull(message = "targetDeviceId is required") Long targetDeviceId,
            @NotBlank @Pattern(regexp = ACTION, message = ACTION_MESSAGE) String action,
            Map<String, Object> payload,
            @NotNull(message = "cooldownMinutes is required") @Min(1) @Max(10080) Integer cooldownMinutes,
            Boolean enabled) {
    }

    public record AutomationRuleResponse(Long automationRuleId, String name, Long sourceDeviceId, String sourceDeviceName,
                                         String metric, IotEnums.Operator operator, double threshold, Long targetDeviceId,
                                         String targetDeviceName, String action, Map<String, Object> payload, int cooldownMinutes,
                                         boolean enabled, Instant lastTriggeredAt, int triggerCount, Instant createdAt) {
        public static AutomationRuleResponse from(AutomationRule r) {
            return new AutomationRuleResponse(r.getAutomationRuleId(), r.getName(),
                    r.getSourceDevice() == null ? null : r.getSourceDevice().getDeviceId(),
                    r.getSourceDevice() == null ? null : r.getSourceDevice().getName(),
                    r.getMetric(), r.getOperator(), r.getThreshold(), r.getTargetDevice().getDeviceId(),
                    r.getTargetDevice().getName(), r.getAction(), r.getPayload(), r.getCooldownMinutes(), r.isEnabled(),
                    r.getLastTriggeredAt(), r.getTriggerCount(), r.getCreatedAt());
        }
    }

    // ---------- overview ----------

    public record IotSummary(long devices, long online, long openAlerts, long criticalAlerts, long pendingCommands) {
    }
}
