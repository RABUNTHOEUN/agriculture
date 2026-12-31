package com.thoeun.agriculture;

import com.thoeun.agriculture.iot.service.OfflineMonitor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The full IoT loop through the real API: devices, readings, alerts, automations, commands. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IotTests {

    private static final String API = "/api/v1";
    private static final String DEVICE_KEY = "X-Device-Key";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OfflineMonitor offlineMonitor;

    private String admin;
    private long farmId;
    private long fieldId;

    @BeforeEach
    void setUp() throws Exception {
        admin = data(mvc.perform(json(post(API + "/auth/login"), Map.of("username", "admin", "password", "AdminPass123")))).get("accessToken").asText();
        farmId = data(mvc.perform(json(auth(post(API + "/farms")), Map.of("name", "IoT farm " + suffix(), "location", "Kampot"))))
                .get("farmId").asLong();
        fieldId = data(mvc.perform(json(auth(post(API + "/fields")), Map.of("farmId", farmId, "fieldName", "Sensor plot"))))
                .get("fieldId").asLong();
    }

    private record Device(long id, String key) {
    }

    @Test
    void sensorsAlertsAutomationsAndCommandsWorkEndToEnd() throws Exception {
        Device sensor = device("Soil probe", "SENSOR");
        Device pump = device("Pump controller", "CONTROLLER");
        assertThat(sensor.key).startsWith("agc_dev_");

        // Rules: alert below 25%, and irrigate below 25%
        long ruleId = data(mvc.perform(json(auth(post(API + "/alertRules")), Map.of("name", "Dry soil", "deviceId", sensor.id,
                "metric", "soil_moisture", "operator", "LT", "threshold", 25, "severity", "CRITICAL"))).andExpect(status().isCreated()))
                .get("alertRuleId").asLong();
        long automationId = data(mvc.perform(json(auth(post(API + "/automations")), Map.of("name", "Water when dry",
                "sourceDeviceId", sensor.id, "metric", "soil_moisture", "operator", "LT", "threshold", 25,
                "targetDeviceId", pump.id, "action", "IRRIGATE", "payload", Map.of("durationMinutes", 20), "cooldownMinutes", 60)))
                .andExpect(status().isCreated())).get("automationRuleId").asLong();

        // Normal reading: nothing fires
        JsonNode ok = data(ingest(sensor, reading("soil_moisture", 40), 87.0).andExpect(status().isAccepted()));
        assertThat(ok.get("accepted").asInt()).isEqualTo(1);
        assertThat(ok.get("alertsOpened").asInt()).isZero();
        assertThat(ok.get("commandsQueued").asInt()).isZero();

        // Dry: one alert, one irrigation command
        JsonNode dry = data(ingest(sensor, reading("soil_moisture", 20), 86.0));
        assertThat(dry.get("alertsOpened").asInt()).isEqualTo(1);
        assertThat(dry.get("commandsQueued").asInt()).isEqualTo(1);
        // Still dry: no duplicate alert, no second command while the first is running
        JsonNode stillDry = data(ingest(sensor, reading("soil_moisture", 18), 86.0));
        assertThat(stillDry.get("alertsOpened").asInt()).isZero();
        assertThat(stillDry.get("commandsQueued").asInt()).isZero();

        JsonNode open = data(mvc.perform(auth(get(API + "/alerts?status=OPEN"))));
        JsonNode alert = find(open, "alertRuleId", ruleId);
        assertThat(alert.get("severity").asText()).isEqualTo("CRITICAL");
        assertThat(alert.get("triggerValue").asDouble()).isEqualTo(20);
        assertThat(alert.get("lastValue").asDouble()).isEqualTo(18);
        assertThat(alert.get("message").asText()).contains("soil moisture is 20 (< 25)");

        // The controller fetches its command once
        JsonNode fetched = data(mvc.perform(get(API + "/device/commands").header(DEVICE_KEY, pump.key)).andExpect(status().isOk()));
        assertThat(fetched).hasSize(1);
        assertThat(fetched.get(0).get("action").asText()).isEqualTo("IRRIGATE");
        assertThat(fetched.get(0).get("payload").get("durationMinutes").asInt()).isEqualTo(20);
        long commandId = fetched.get(0).get("commandId").asLong();
        assertThat(data(mvc.perform(get(API + "/device/commands").header(DEVICE_KEY, pump.key)))).isEmpty();

        // ...and reports success with the water used: an Irrigation record is logged for the field
        JsonNode done = data(mvc.perform(json(post(API + "/device/commands/" + commandId + "/result").header(DEVICE_KEY, pump.key),
                Map.of("status", "SUCCEEDED", "message", "Irrigated 20 min", "data", Map.of("waterUsed", 420, "moistureAfter", 38))))
                .andExpect(status().isOk()));
        assertThat(done.get("status").asText()).isEqualTo("SUCCEEDED");
        long irrigationId = done.get("irrigationId").asLong();
        JsonNode irrigation = data(mvc.perform(auth(get(API + "/irrigation/" + irrigationId))).andExpect(status().isOk()));
        assertThat(irrigation.get("fieldId").asLong()).isEqualTo(fieldId);
        assertThat(irrigation.get("waterUsed").asDouble()).isEqualTo(420);
        assertThat(irrigation.get("moistureLevelBefore").asDouble()).isEqualTo(20);
        assertThat(irrigation.get("moistureLevelAfter").asDouble()).isEqualTo(38);
        // Reporting twice is refused
        mvc.perform(json(post(API + "/device/commands/" + commandId + "/result").header(DEVICE_KEY, pump.key), Map.of("status", "FAILED")))
                .andExpect(status().isBadRequest());

        // Dry again within the cooldown: no new command
        assertThat(data(ingest(sensor, reading("soil_moisture", 15), null)).get("commandsQueued").asInt()).isZero();
        JsonNode automation = find(data(mvc.perform(auth(get(API + "/automations")))), "automationRuleId", automationId);
        assertThat(automation.get("triggerCount").asInt()).isEqualTo(1);

        // Back to normal: the alert resolves itself
        ingest(sensor, reading("soil_moisture", 35), null);
        assertThat(data(mvc.perform(auth(get(API + "/alerts?status=OPEN")))).findValues("alertRuleId").stream()
                .map(JsonNode::asLong)).doesNotContain(ruleId);
        JsonNode resolved = find(data(mvc.perform(auth(get(API + "/alerts?status=RESOLVED")))), "alertRuleId", ruleId);
        assertThat(resolved.get("resolvedBy").asText()).isEqualTo("system");

        // Device status, latest values and history
        JsonNode dev = data(mvc.perform(auth(get(API + "/devices/" + sensor.id))));
        assertThat(dev.get("online").asBoolean()).isTrue();
        assertThat(dev.get("batteryLevel").asDouble()).isEqualTo(86);
        assertThat(dev.get("fieldName").asText()).isEqualTo("Sensor plot");
        assertThat(data(mvc.perform(auth(get(API + "/devices/" + sensor.id + "/readings/latest")))).get(0).get("value").asDouble()).isEqualTo(35);
        JsonNode history = data(mvc.perform(auth(get(API + "/devices/" + sensor.id + "/readings?metric=soil_moisture"))));
        assertThat(history.findValues("value").stream().map(JsonNode::asDouble)).containsExactly(40.0, 20.0, 18.0, 15.0, 35.0);
        // The device API key is never exposed by the dashboard API
        assertThat(dev.toString()).doesNotContain(sensor.key).contains(sensor.key.substring(0, 12));
    }

    @Test
    void manualCommandsCanBeCancelledAndSensorsTakeNone() throws Exception {
        Device sensor = device("Probe", "SENSOR");
        Device valve = device("Valve", "CONTROLLER");
        mvc.perform(json(auth(post(API + "/deviceCommands")), Map.of("deviceId", sensor.id, "action", "PUMP_ON")))
                .andExpect(status().isBadRequest());
        mvc.perform(json(auth(post(API + "/deviceCommands")), Map.of("deviceId", valve.id, "action", "pump on")))
                .andExpect(status().isBadRequest());

        long commandId = data(mvc.perform(json(auth(post(API + "/deviceCommands")), Map.of("deviceId", valve.id, "action", "VALVE_OPEN")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("PENDING"))).get("commandId").asLong();
        mvc.perform(auth(post(API + "/deviceCommands/" + commandId + "/cancel")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELLED"));
        mvc.perform(auth(post(API + "/deviceCommands/" + commandId + "/cancel"))).andExpect(status().isBadRequest());
        assertThat(data(mvc.perform(get(API + "/device/commands").header(DEVICE_KEY, valve.key)))).isEmpty();
        // A device can't report on another device's command
        long other = data(mvc.perform(json(auth(post(API + "/deviceCommands")), Map.of("deviceId", valve.id, "action", "VALVE_CLOSE"))))
                .get("commandId").asLong();
        mvc.perform(json(post(API + "/device/commands/" + other + "/result").header(DEVICE_KEY, sensor.key), Map.of("status", "SUCCEEDED")))
                .andExpect(status().isNotFound());
    }

    @Test
    void deviceKeysAuthenticateAndCanBeRotatedOrDisabled() throws Exception {
        Device sensor = device("Weather mast", "SENSOR");
        mvc.perform(json(post(API + "/device/readings"), body(reading("temperature", 30)))).andExpect(status().isUnauthorized());
        mvc.perform(json(post(API + "/device/readings").header(DEVICE_KEY, "agc_dev_wrong"), body(reading("temperature", 30))))
                .andExpect(status().isUnauthorized());
        // A user's JWT is not a device key
        mvc.perform(json(auth(post(API + "/device/readings")), body(reading("temperature", 30)))).andExpect(status().isUnauthorized());
        // Validation
        mvc.perform(json(post(API + "/device/readings").header(DEVICE_KEY, sensor.key), body(reading("Bad Metric", 1))))
                .andExpect(status().isBadRequest());

        String newKey = data(mvc.perform(auth(post(API + "/devices/" + sensor.id + "/rotate-key")))).get("apiKey").asText();
        ingest(sensor, reading("temperature", 30), null).andExpect(status().isUnauthorized());
        ingest(new Device(sensor.id, newKey), reading("temperature", 30), null).andExpect(status().isAccepted());

        mvc.perform(json(auth(put(API + "/devices/" + sensor.id)), Map.of("name", "Weather mast", "kind", "SENSOR", "farmId", farmId, "enabled", false)))
                .andExpect(status().isOk());
        ingest(new Device(sensor.id, newKey), reading("temperature", 31), null).andExpect(status().isUnauthorized());
    }

    @Test
    void devicesAreScopedToTheirOrganizationAndPermissions() throws Exception {
        Device sensor = device("Private probe", "SENSOR");
        String u = "o" + suffix();
        String other = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", u, "email", u + "@example.com",
                "password", "Password123")))).get("accessToken").asText();
        mvc.perform(auth(get(API + "/devices/" + sensor.id), other)).andExpect(status().isNotFound());
        assertThat(data(mvc.perform(auth(get(API + "/devices"), other))).findValues("deviceId").stream().map(JsonNode::asLong))
                .doesNotContain(sensor.id);
        // Another organization's farm can't host my device
        mvc.perform(json(auth(post(API + "/devices"), other), Map.of("name", "Sneaky", "kind", "SENSOR", "farmId", farmId)))
                .andExpect(status().isNotFound());

        // VIEWERs can watch but not manage devices
        String viewerName = "v" + suffix();
        mvc.perform(json(auth(post(API + "/users")), Map.of("username", viewerName, "email", viewerName + "@example.com",
                "password", "Password123", "roles", List.of("VIEWER")))).andExpect(status().isCreated());
        String viewer = data(mvc.perform(json(post(API + "/auth/login"), Map.of("username", viewerName, "password", "Password123"))))
                .get("accessToken").asText();
        mvc.perform(auth(get(API + "/devices"), viewer)).andExpect(status().isOk());
        mvc.perform(auth(get(API + "/alerts"), viewer)).andExpect(status().isOk());
        mvc.perform(json(auth(post(API + "/devices"), viewer), Map.of("name", "Nope", "kind", "SENSOR", "farmId", farmId)))
                .andExpect(status().isForbidden());
        mvc.perform(json(auth(post(API + "/deviceCommands"), viewer), Map.of("deviceId", sensor.id, "action", "PUMP_ON")))
                .andExpect(status().isForbidden());
    }

    @Test
    void deletingADeviceRemovesItsData() throws Exception {
        Device sensor = device("Temporary", "SENSOR");
        Device pump = device("Temporary pump", "CONTROLLER");
        mvc.perform(json(auth(post(API + "/alertRules")), Map.of("name", "Hot", "deviceId", sensor.id, "metric", "temperature",
                "operator", "GT", "threshold", 40, "severity", "WARNING"))).andExpect(status().isCreated());
        mvc.perform(json(auth(post(API + "/automations")), Map.of("name", "Cool", "sourceDeviceId", sensor.id, "metric", "temperature",
                "operator", "GT", "threshold", 40, "targetDeviceId", pump.id, "action", "PUMP_ON", "cooldownMinutes", 5))).andExpect(status().isCreated());
        ingest(sensor, reading("temperature", 45), null).andExpect(jsonPath("$.data.alertsOpened").value(1));

        mvc.perform(auth(delete(API + "/devices/" + sensor.id))).andExpect(status().isOk());
        mvc.perform(auth(delete(API + "/devices/" + pump.id))).andExpect(status().isOk());
        mvc.perform(auth(get(API + "/devices/" + sensor.id))).andExpect(status().isNotFound());
        ingest(sensor, reading("temperature", 45), null).andExpect(status().isUnauthorized());
    }

    // ---------- helpers ----------

    @Test
    void silentDevicesRaiseAnOfflineAlertThatResolvesWhenTheyReport() throws Exception {
        Device probe = device("Tank probe", "SENSOR");
        Device quiet = device("Quiet probe", "SENSOR");
        Device never = device("Unplugged probe", "SENSOR");
        mvc.perform(json(auth(put(API + "/devices/" + probe.id)), Map.of("name", "Tank probe", "kind", "SENSOR",
                        "farmId", farmId, "offlineAfterMinutes", 5)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.offlineAfterMinutes").value(5))
                .andExpect(jsonPath("$.data.offlineAlerts").value(true));
        mvc.perform(json(auth(put(API + "/devices/" + quiet.id)), Map.of("name", "Quiet probe", "kind", "SENSOR",
                        "farmId", farmId, "offlineAfterMinutes", 5, "offlineAlerts", false)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.offlineAlerts").value(false));
        mvc.perform(json(auth(put(API + "/devices/" + probe.id)), Map.of("name", "Tank probe", "kind", "SENSOR",
                "farmId", farmId, "offlineAfterMinutes", 0))).andExpect(status().isBadRequest());
        ingest(probe, reading("water_level", 70), null).andExpect(status().isAccepted());
        ingest(quiet, reading("water_level", 70), null).andExpect(status().isAccepted());

        // Within its 5 minutes: still online, no alert
        offlineMonitor.check(Instant.now().plus(Duration.ofMinutes(3)));
        assertThat(data(mvc.perform(auth(get(API + "/devices/" + probe.id + "/alerts"))))).isEmpty();

        // Silent for 6 minutes: one WARNING alert, raised once however often the check runs
        offlineMonitor.check(Instant.now().plus(Duration.ofMinutes(6)));
        offlineMonitor.check(Instant.now().plus(Duration.ofMinutes(7)));
        JsonNode alerts = data(mvc.perform(auth(get(API + "/devices/" + probe.id + "/alerts"))));
        assertThat(alerts).hasSize(1);
        assertThat(alerts.get(0).get("metric").asText()).isEqualTo("offline");
        assertThat(alerts.get(0).get("status").asText()).isEqualTo("OPEN");
        assertThat(alerts.get(0).get("severity").asText()).isEqualTo("WARNING");
        assertThat(alerts.get(0).get("alertRuleId").isNull()).isTrue();
        assertThat(alerts.get(0).get("ruleName").asText()).isEqualTo("Device offline");
        assertThat(alerts.get(0).get("message").asText()).startsWith("Tank probe is offline: no data for");
        assertThat(alerts.get(0).get("lastValue").asDouble()).isEqualTo(7);
        // Offline alerts turned off, and never-seen devices, raise nothing
        assertThat(data(mvc.perform(auth(get(API + "/devices/" + quiet.id + "/alerts"))))).isEmpty();
        assertThat(data(mvc.perform(auth(get(API + "/devices/" + never.id + "/alerts"))))).isEmpty();

        // Reporting again resolves it
        ingest(probe, reading("water_level", 68), null).andExpect(status().isAccepted());
        JsonNode after = data(mvc.perform(auth(get(API + "/devices/" + probe.id + "/alerts"))));
        assertThat(after.get(0).get("status").asText()).isEqualTo("RESOLVED");
        assertThat(after.get(0).get("resolvedBy").asText()).isEqualTo("system");
    }

    private Device device(String name, String kind) throws Exception {
        JsonNode created = data(mvc.perform(json(auth(post(API + "/devices")),
                        Map.of("name", name, "kind", kind, "farmId", farmId, "fieldId", fieldId)))
                .andExpect(status().isCreated()));
        return new Device(created.get("device").get("deviceId").asLong(), created.get("apiKey").asText());
    }

    private static Map<String, Object> reading(String metric, double value) {
        return Map.of("metric", metric, "value", value, "unit", metric.equals("soil_moisture") ? "%" : "°C");
    }

    private static Map<String, Object> body(Map<String, Object> reading) {
        return Map.of("readings", List.of(reading));
    }

    private ResultActions ingest(Device device, Map<String, Object> reading, Double battery) throws Exception {
        Map<String, Object> body = new HashMap<>(body(reading));
        if (battery != null) {
            body.put("battery", battery);
        }
        return mvc.perform(json(post(API + "/device/readings").header(DEVICE_KEY, device.key), body));
    }

    private static JsonNode find(JsonNode list, String key, long id) {
        for (JsonNode n : list) {
            if (n.get(key).asLong() == id) {
                return n;
            }
        }
        throw new AssertionError("no element with " + key + "=" + id + " in " + list);
    }

    private JsonNode data(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("data");
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return auth(request, admin);
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }
}
