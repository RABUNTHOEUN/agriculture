package com.thoeun.agriculture.iot.service;

import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.iot.dto.IotDtos.AutomationRuleRequest;
import com.thoeun.agriculture.iot.dto.IotDtos.AutomationRuleResponse;
import com.thoeun.agriculture.iot.model.AutomationRule;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.model.IotEnums.CommandStatus;
import com.thoeun.agriculture.iot.model.IotEnums.DeviceKind;
import com.thoeun.agriculture.iot.repository.AutomationRuleRepository;
import com.thoeun.agriculture.iot.repository.DeviceCommandRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

/** If-then rules: a reading meeting a condition queues a command for a controller. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AutomationService {

    private static final Set<CommandStatus> RUNNING = Set.of(CommandStatus.PENDING, CommandStatus.SENT);

    private final AutomationRuleRepository rules;
    private final DeviceCommandRepository commands;
    private final DeviceService devices;
    private final CommandService commandService;

    @Transactional(readOnly = true)
    public List<AutomationRuleResponse> list() {
        return rules.findAllByOrderByNameAsc().stream().map(AutomationRuleResponse::from).toList();
    }

    @Transactional
    public AutomationRuleResponse create(AutomationRuleRequest request) {
        AutomationRule rule = new AutomationRule();
        apply(rule, request);
        return AutomationRuleResponse.from(rules.save(rule));
    }

    @Transactional
    public AutomationRuleResponse update(Long ruleId, AutomationRuleRequest request) {
        AutomationRule rule = getRule(ruleId);
        apply(rule, request);
        return AutomationRuleResponse.from(rules.save(rule));
    }

    @Transactional
    public void delete(Long ruleId) {
        rules.delete(getRule(ruleId));
    }

    private void apply(AutomationRule rule, AutomationRuleRequest r) {
        IotDevice target = devices.getDevice(r.targetDeviceId());
        CommandService.requireControllable(target);
        rule.setName(r.name().trim());
        rule.setSourceDevice(r.sourceDeviceId() == null ? null : devices.getDevice(r.sourceDeviceId()));
        rule.setMetric(r.metric());
        rule.setOperator(r.operator());
        rule.setThreshold(r.threshold());
        rule.setTargetDevice(target);
        rule.setAction(r.action());
        rule.setPayload(r.payload() == null ? new HashMap<>() : new HashMap<>(r.payload()));
        rule.setCooldownMinutes(r.cooldownMinutes());
        rule.setEnabled(r.enabled() == null || r.enabled());
    }

    /**
     * Fires matching rules for a new reading. A rule doesn't fire again within its cooldown,
     * or while its previous command is still pending or running. Returns commands queued.
     */
    @Transactional
    public int evaluate(IotDevice source, String metric, double value) {
        int queued = 0;
        Instant now = Instant.now();
        for (AutomationRule rule : rules.findApplicable(source, metric)) {
            if (!rule.getOperator().test(value, rule.getThreshold())) {
                continue;
            }
            if (rule.getLastTriggeredAt() != null
                    && rule.getLastTriggeredAt().plus(Duration.ofMinutes(rule.getCooldownMinutes())).isAfter(now)) {
                continue;
            }
            if (commands.existsByAutomationRuleIdAndStatusIn(rule.getAutomationRuleId(), RUNNING)) {
                continue;
            }
            IotDevice target = rule.getTargetDevice();
            if (!target.isEnabled() || target.getKind() == DeviceKind.SENSOR) {
                log.warn("Automation {} skipped: target device {} can't take commands", rule.getAutomationRuleId(), target.getDeviceId());
                continue;
            }
            commandService.queueForAutomation(target, rule.getAction(), rule.getPayload(), rule.getAutomationRuleId());
            rule.setLastTriggeredAt(now);
            rule.setTriggerCount(rule.getTriggerCount() + 1);
            queued++;
            log.info("Automation {} fired: {}={} -> {} on device {}", rule.getAutomationRuleId(), metric, value,
                    rule.getAction(), target.getDeviceId());
        }
        return queued;
    }

    private AutomationRule getRule(Long id) {
        return rules.findById(id).orElseThrow(() -> new ResourceNotFoundException("Automation not found"));
    }
}
