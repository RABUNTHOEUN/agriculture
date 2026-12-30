package com.thoeun.agriculture.iot.service;

import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.iot.dto.IotDtos.AlertResponse;
import com.thoeun.agriculture.iot.dto.IotDtos.AlertRuleRequest;
import com.thoeun.agriculture.iot.dto.IotDtos.AlertRuleResponse;
import com.thoeun.agriculture.iot.model.Alert;
import com.thoeun.agriculture.iot.model.AlertRule;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.model.IotEnums.AlertStatus;
import com.thoeun.agriculture.iot.repository.AlertRepository;
import com.thoeun.agriculture.iot.repository.AlertRuleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Threshold rules, the alerts they raise, and evaluating new readings against them. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlertService {

    private static final Set<AlertStatus> UNRESOLVED = EnumSet.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED);

    private final AlertRuleRepository rules;
    private final AlertRepository alerts;
    private final DeviceService devices;

    // ---------- rules ----------

    @Transactional(readOnly = true)
    public List<AlertRuleResponse> listRules() {
        return rules.findAllByOrderByNameAsc().stream().map(AlertRuleResponse::from).toList();
    }

    @Transactional
    public AlertRuleResponse createRule(AlertRuleRequest request) {
        AlertRule rule = new AlertRule();
        apply(rule, request);
        return AlertRuleResponse.from(rules.save(rule));
    }

    @Transactional
    public AlertRuleResponse updateRule(Long ruleId, AlertRuleRequest request) {
        AlertRule rule = getRule(ruleId);
        apply(rule, request);
        return AlertRuleResponse.from(rules.save(rule));
    }

    @Transactional
    public void deleteRule(Long ruleId) {
        AlertRule rule = getRule(ruleId);
        alerts.deleteByRule(rule);
        rules.delete(rule);
    }

    private void apply(AlertRule rule, AlertRuleRequest r) {
        rule.setName(r.name().trim());
        rule.setDevice(r.deviceId() == null ? null : devices.getDevice(r.deviceId()));
        rule.setMetric(r.metric());
        rule.setOperator(r.operator());
        rule.setThreshold(r.threshold());
        rule.setSeverity(r.severity());
        rule.setAutoResolve(r.autoResolve() == null || r.autoResolve());
        rule.setEnabled(r.enabled() == null || r.enabled());
    }

    // ---------- alerts ----------

    @Transactional(readOnly = true)
    public List<AlertResponse> list(Set<AlertStatus> statuses) {
        return alerts.findByStatusInOrderByCreatedAtDesc(statuses.isEmpty() ? EnumSet.allOf(AlertStatus.class) : statuses)
                .stream().map(AlertResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<AlertResponse> forDevice(Long deviceId) {
        return alerts.findByDeviceOrderByCreatedAtDesc(devices.getDevice(deviceId)).stream().map(AlertResponse::from).toList();
    }

    @Transactional
    public AlertResponse acknowledge(Long alertId, String username) {
        Alert alert = getAlert(alertId);
        if (alert.getStatus() != AlertStatus.OPEN) {
            throw new BadRequestException("Only open alerts can be acknowledged");
        }
        alert.setStatus(AlertStatus.ACKNOWLEDGED);
        alert.setAcknowledgedAt(Instant.now());
        alert.setAcknowledgedBy(username);
        return AlertResponse.from(alerts.save(alert));
    }

    @Transactional
    public AlertResponse resolve(Long alertId, String username) {
        Alert alert = getAlert(alertId);
        if (alert.getStatus() == AlertStatus.RESOLVED) {
            throw new BadRequestException("This alert is already resolved");
        }
        markResolved(alert, username);
        return AlertResponse.from(alerts.save(alert));
    }

    // ---------- evaluation (called for every incoming reading) ----------

    /**
     * Opens an alert when a rule's condition is met and none is unresolved for that rule and
     * device; while one is unresolved, only its latest value is updated. When the condition
     * clears, auto-resolving rules resolve their alert. Returns how many alerts were opened.
     */
    @Transactional
    public int evaluate(IotDevice device, String metric, double value) {
        int opened = 0;
        for (AlertRule rule : rules.findApplicable(device, metric)) {
            boolean breached = rule.getOperator().test(value, rule.getThreshold());
            Alert existing = alerts.findFirstByRuleAndDeviceAndStatusIn(rule, device, UNRESOLVED).orElse(null);
            if (breached && existing == null) {
                alerts.save(Alert.builder()
                        .rule(rule)
                        .device(device)
                        .metric(metric)
                        .triggerValue(value)
                        .lastValue(value)
                        .severity(rule.getSeverity())
                        .message(String.format("%s: %s is %s (%s %s)", device.getName(), metric.replace('_', ' '),
                                format(value), rule.getOperator().symbol, format(rule.getThreshold())))
                        .build());
                opened++;
                log.info("Alert opened: rule={} device={} {}={}", rule.getAlertRuleId(), device.getDeviceId(), metric, value);
            } else if (existing != null) {
                existing.setLastValue(value);
                if (!breached && rule.isAutoResolve()) {
                    markResolved(existing, "system");
                }
            }
        }
        return opened;
    }

    // Stateless (DecimalFormat isn't thread-safe): up to 2 decimals, no trailing zeros
    static String format(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static void markResolved(Alert alert, String by) {
        alert.setStatus(AlertStatus.RESOLVED);
        alert.setResolvedAt(Instant.now());
        alert.setResolvedBy(by);
    }

    private AlertRule getRule(Long id) {
        return rules.findById(id).orElseThrow(() -> new ResourceNotFoundException("Alert rule not found"));
    }

    private Alert getAlert(Long id) {
        return alerts.findById(id).orElseThrow(() -> new ResourceNotFoundException("Alert not found"));
    }
}
