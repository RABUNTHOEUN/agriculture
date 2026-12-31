package com.thoeun.agriculture.iot.service;

import com.thoeun.agriculture.iot.IotProperties;
import com.thoeun.agriculture.iot.model.Alert;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.model.IotEnums.AlertStatus;
import com.thoeun.agriculture.iot.model.IotEnums.Severity;
import com.thoeun.agriculture.iot.repository.AlertRepository;
import com.thoeun.agriculture.iot.repository.IotDeviceRepository;
import com.thoeun.agriculture.models.Organization;
import com.thoeun.agriculture.repository.OrganizationRepository;
import com.thoeun.agriculture.tenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Raises a "device offline" alert (an alert without a rule, metric {@value #METRIC}) when a
 * device that has reported before stays silent longer than its online window, and resolves it
 * when the device reports again. A powered-off device can't say so itself; only the silence shows.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OfflineMonitor {

    public static final String METRIC = "offline";
    private static final Set<AlertStatus> UNRESOLVED = EnumSet.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED);

    private final IotDeviceRepository devices;
    private final AlertRepository alerts;
    private final OrganizationRepository organizations;
    private final IotProperties properties;
    private final PlatformTransactionManager transactionManager;

    private record Silent(Long deviceId, Long organizationId, long minutes) {
    }

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    public void scheduledCheck() {
        check(Instant.now());
    }

    /**
     * Runs as root, across all organizations. Each new alert is saved in a transaction opened
     * inside its device's organization, because Hibernate stamps the tenant on insert.
     * Returns how many alerts were opened.
     */
    public int check(Instant now) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        List<Silent> silent = tx.execute(status -> findSilent(now));
        int opened = 0;
        Long previous = TenantContext.current();
        for (Silent s : silent) {
            TenantContext.set(s.organizationId());
            try {
                Boolean created = tx.execute(status -> open(s, now));
                if (Boolean.TRUE.equals(created)) {
                    opened++;
                }
            } finally {
                TenantContext.set(previous);
            }
        }
        return opened;
    }

    /** Called for every report: the device is back, so its offline alert resolves. */
    public void resolveOnReport(IotDevice device) {
        for (Alert alert : alerts.findByDeviceAndRuleIsNullAndStatusIn(device, UNRESOLVED)) {
            resolve(alert);
            log.info("Device back online: {} (#{}), offline alert #{} resolved", device.getName(), device.getDeviceId(), alert.getAlertId());
        }
    }

    // Devices that should have an offline alert and don't yet. Also keeps the open ones current:
    // updates how long they've been silent, and resolves those whose device no longer qualifies.
    private List<Silent> findSilent(Instant now) {
        Set<Long> activeOrgs = organizations.findAll().stream()
                .filter(Organization::isActive).map(Organization::getOrganizationId).collect(Collectors.toSet());
        Map<Long, Alert> openByDevice = alerts.findByRuleIsNullAndStatusIn(UNRESOLVED).stream()
                .collect(Collectors.toMap(a -> a.getDevice().getDeviceId(), Function.identity(), (a, b) -> a));

        List<Silent> silent = new ArrayList<>();
        for (IotDevice device : devices.findAll()) {
            boolean watched = device.isEnabled() && device.offlineAlertsEnabled() && device.getLastSeenAt() != null
                    && activeOrgs.contains(device.getOrganizationId());
            boolean isSilent = watched
                    && device.getLastSeenAt().isBefore(now.minus(device.onlineWindow(properties.onlineWindow())));
            Alert open = openByDevice.get(device.getDeviceId());
            long minutes = device.getLastSeenAt() == null ? 0 : Duration.between(device.getLastSeenAt(), now).toMinutes();
            if (open != null) {
                if (isSilent) {
                    open.setLastValue(minutes);
                } else {
                    // Disabled, offline alerts turned off, or a longer window set since
                    resolve(open);
                }
            } else if (isSilent) {
                silent.add(new Silent(device.getDeviceId(), device.getOrganizationId(), minutes));
            }
        }
        return silent;
    }

    private boolean open(Silent s, Instant now) {
        IotDevice device = devices.findById(s.deviceId()).orElse(null);
        // Re-checked in the organization's own session: it may have reported in the meantime
        if (device == null || device.getLastSeenAt() == null
                || !device.getLastSeenAt().isBefore(now.minus(device.onlineWindow(properties.onlineWindow())))
                || !alerts.findByDeviceAndRuleIsNullAndStatusIn(device, UNRESOLVED).isEmpty()) {
            return false;
        }
        String silentFor = IngestService.humanize(Duration.between(device.getLastSeenAt(), now));
        Alert alert = alerts.save(Alert.builder()
                .device(device)
                .metric(METRIC)
                .triggerValue(s.minutes())
                .lastValue(s.minutes())
                .severity(Severity.WARNING)
                .message(String.format("%s is offline: no data for %s", device.getName(), silentFor))
                .build());
        log.warn("Device offline: {} (#{}), last seen {} ago. Opened alert #{}", device.getName(), device.getDeviceId(),
                silentFor, alert.getAlertId());
        return true;
    }

    private static void resolve(Alert alert) {
        alert.setStatus(AlertStatus.RESOLVED);
        alert.setResolvedAt(Instant.now());
        alert.setResolvedBy("system");
    }
}
