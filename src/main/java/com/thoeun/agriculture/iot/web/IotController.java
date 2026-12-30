package com.thoeun.agriculture.iot.web;

import com.thoeun.agriculture.iot.dto.IotDtos.AlertRuleRequest;
import com.thoeun.agriculture.iot.dto.IotDtos.AutomationRuleRequest;
import com.thoeun.agriculture.iot.dto.IotDtos.CommandRequest;
import com.thoeun.agriculture.iot.dto.IotDtos.DeviceRequest;
import com.thoeun.agriculture.iot.model.IotEnums.AlertStatus;
import com.thoeun.agriculture.iot.service.AlertService;
import com.thoeun.agriculture.iot.service.AutomationService;
import com.thoeun.agriculture.iot.service.CommandService;
import com.thoeun.agriculture.iot.service.DeviceService;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.security.UserDetailsImpl;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;

import static org.springframework.http.HttpStatus.CREATED;

/**
 * Dashboard side of IoT. Each top-level path is its own permission resource
 * (devices, alerts, alertRules, deviceCommands, automations), checked by
 * PermissionAuthorizationManager; data is organization-scoped like all farm data.
 */
@RestController
@RequestMapping("${api.prefix}")
@AllArgsConstructor
public class IotController {

    private final DeviceService devices;
    private final AlertService alerts;
    private final CommandService commands;
    private final AutomationService automations;

    // ---------- devices ----------

    @GetMapping("/devices")
    public ResponseEntity<ApiResponse> listDevices() {
        return ResponseEntity.ok(new ApiResponse("Success", devices.list()));
    }

    @GetMapping("/devices/summary")
    public ResponseEntity<ApiResponse> summary() {
        return ResponseEntity.ok(new ApiResponse("Success", devices.summary()));
    }

    @GetMapping("/devices/{deviceId}")
    public ResponseEntity<ApiResponse> getDevice(@PathVariable Long deviceId) {
        return ResponseEntity.ok(new ApiResponse("Found", devices.get(deviceId)));
    }

    @PostMapping("/devices")
    public ResponseEntity<ApiResponse> createDevice(@Valid @RequestBody DeviceRequest request) {
        return ResponseEntity.status(CREATED).body(new ApiResponse("Device created. Copy its key now: it won't be shown again.",
                devices.create(request)));
    }

    @PutMapping("/devices/{deviceId}")
    public ResponseEntity<ApiResponse> updateDevice(@PathVariable Long deviceId, @Valid @RequestBody DeviceRequest request) {
        return ResponseEntity.ok(new ApiResponse("Device updated", devices.update(deviceId, request)));
    }

    @PostMapping("/devices/{deviceId}/rotate-key")
    public ResponseEntity<ApiResponse> rotateKey(@PathVariable Long deviceId) {
        return ResponseEntity.ok(new ApiResponse("New key issued; the old one no longer works", devices.rotateKey(deviceId)));
    }

    @DeleteMapping("/devices/{deviceId}")
    public ResponseEntity<ApiResponse> deleteDevice(@PathVariable Long deviceId) {
        devices.delete(deviceId);
        return ResponseEntity.ok(new ApiResponse("Device deleted", null));
    }

    @GetMapping("/devices/{deviceId}/readings/latest")
    public ResponseEntity<ApiResponse> latest(@PathVariable Long deviceId) {
        return ResponseEntity.ok(new ApiResponse("Success", devices.latest(deviceId)));
    }

    @GetMapping("/devices/{deviceId}/readings")
    public ResponseEntity<ApiResponse> history(@PathVariable Long deviceId, @RequestParam String metric,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                               @RequestParam(required = false) Integer limit) {
        return ResponseEntity.ok(new ApiResponse("Success", devices.history(deviceId, metric, from, to, limit)));
    }

    @GetMapping("/devices/{deviceId}/alerts")
    public ResponseEntity<ApiResponse> deviceAlerts(@PathVariable Long deviceId) {
        return ResponseEntity.ok(new ApiResponse("Success", alerts.forDevice(deviceId)));
    }

    // ---------- alerts ----------

    @GetMapping("/alerts")
    public ResponseEntity<ApiResponse> listAlerts(@RequestParam(required = false) List<AlertStatus> status) {
        return ResponseEntity.ok(new ApiResponse("Success",
                alerts.list(status == null || status.isEmpty() ? EnumSet.noneOf(AlertStatus.class) : EnumSet.copyOf(status))));
    }

    @PostMapping("/alerts/{alertId}/acknowledge")
    public ResponseEntity<ApiResponse> acknowledge(@AuthenticationPrincipal UserDetailsImpl principal, @PathVariable Long alertId) {
        return ResponseEntity.ok(new ApiResponse("Alert acknowledged", alerts.acknowledge(alertId, principal.getUsername())));
    }

    @PostMapping("/alerts/{alertId}/resolve")
    public ResponseEntity<ApiResponse> resolve(@AuthenticationPrincipal UserDetailsImpl principal, @PathVariable Long alertId) {
        return ResponseEntity.ok(new ApiResponse("Alert resolved", alerts.resolve(alertId, principal.getUsername())));
    }

    @GetMapping("/alertRules")
    public ResponseEntity<ApiResponse> listAlertRules() {
        return ResponseEntity.ok(new ApiResponse("Success", alerts.listRules()));
    }

    @PostMapping("/alertRules")
    public ResponseEntity<ApiResponse> createAlertRule(@Valid @RequestBody AlertRuleRequest request) {
        return ResponseEntity.status(CREATED).body(new ApiResponse("Alert rule created", alerts.createRule(request)));
    }

    @PutMapping("/alertRules/{ruleId}")
    public ResponseEntity<ApiResponse> updateAlertRule(@PathVariable Long ruleId, @Valid @RequestBody AlertRuleRequest request) {
        return ResponseEntity.ok(new ApiResponse("Alert rule updated", alerts.updateRule(ruleId, request)));
    }

    @DeleteMapping("/alertRules/{ruleId}")
    public ResponseEntity<ApiResponse> deleteAlertRule(@PathVariable Long ruleId) {
        alerts.deleteRule(ruleId);
        return ResponseEntity.ok(new ApiResponse("Alert rule deleted", null));
    }

    // ---------- commands ----------

    @GetMapping("/deviceCommands")
    public ResponseEntity<ApiResponse> listCommands(@RequestParam(required = false) Long deviceId) {
        return ResponseEntity.ok(new ApiResponse("Success", commands.list(deviceId)));
    }

    @PostMapping("/deviceCommands")
    public ResponseEntity<ApiResponse> sendCommand(@AuthenticationPrincipal UserDetailsImpl principal,
                                                   @Valid @RequestBody CommandRequest request) {
        return ResponseEntity.status(CREATED).body(new ApiResponse("Command queued", commands.create(request, principal.getUsername())));
    }

    @PostMapping("/deviceCommands/{commandId}/cancel")
    public ResponseEntity<ApiResponse> cancel(@PathVariable Long commandId) {
        return ResponseEntity.ok(new ApiResponse("Command cancelled", commands.cancel(commandId)));
    }

    // ---------- automations ----------

    @GetMapping("/automations")
    public ResponseEntity<ApiResponse> listAutomations() {
        return ResponseEntity.ok(new ApiResponse("Success", automations.list()));
    }

    @PostMapping("/automations")
    public ResponseEntity<ApiResponse> createAutomation(@Valid @RequestBody AutomationRuleRequest request) {
        return ResponseEntity.status(CREATED).body(new ApiResponse("Automation created", automations.create(request)));
    }

    @PutMapping("/automations/{ruleId}")
    public ResponseEntity<ApiResponse> updateAutomation(@PathVariable Long ruleId, @Valid @RequestBody AutomationRuleRequest request) {
        return ResponseEntity.ok(new ApiResponse("Automation updated", automations.update(ruleId, request)));
    }

    @DeleteMapping("/automations/{ruleId}")
    public ResponseEntity<ApiResponse> deleteAutomation(@PathVariable Long ruleId) {
        automations.delete(ruleId);
        return ResponseEntity.ok(new ApiResponse("Automation deleted", null));
    }
}
