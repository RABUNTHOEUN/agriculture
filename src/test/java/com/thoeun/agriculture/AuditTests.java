package com.thoeun.agriculture;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The audit log: data changes with diffs, account events, isolation and permissions. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditTests {

    private static final String API = "/api/v1";
    private static final String PASSWORD = "Password123";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private record Tenant(String username, String token, String refreshToken, long userId, long organizationId) {
    }

    @Test
    void dataChangesAreRecordedWithFieldLevelDiffs() throws Exception {
        Tenant a = signUp();
        long farmId = data(mvc.perform(json(auth(post(API + "/farms"), a.token), Map.of("name", "Audit farm", "location", "Kep"))
                .header("X-Forwarded-For", "203.0.113.7, 10.0.0.1").header(HttpHeaders.USER_AGENT, "AuditTest/1.0"))
                .andExpect(status().isCreated())).get("farmId").asLong();
        mvc.perform(json(auth(put(API + "/farms/" + farmId), a.token), Map.of("name", "Renamed farm", "location", "Kep")))
                .andExpect(status().isOk());
        // Saving without changes adds nothing
        mvc.perform(json(auth(put(API + "/farms/" + farmId), a.token), Map.of("name", "Renamed farm", "location", "Kep")))
                .andExpect(status().isOk());
        mvc.perform(auth(delete(API + "/farms/" + farmId), a.token)).andExpect(status().isOk());

        List<JsonNode> entries = list(mvc.perform(auth(get(API + "/auditLogs?resource=farms&entityId=" + farmId), a.token)));
        assertThat(entries).extracting(e -> e.get("action").asText()).containsExactly("DELETE", "UPDATE", "CREATE");
        assertThat(entries).allSatisfy(e -> {
            assertThat(e.get("actorUsername").asText()).isEqualTo(a.username);
            assertThat(e.get("organizationId").asLong()).isEqualTo(a.organizationId);
        });

        JsonNode created = entries.get(2);
        assertThat(created.get("summary").asText()).isEqualTo("Audit farm");
        assertThat(created.at("/changes/name/to").asText()).isEqualTo("Audit farm");
        assertThat(created.get("ipAddress").asText()).isEqualTo("203.0.113.7");
        assertThat(created.get("userAgent").asText()).isEqualTo("AuditTest/1.0");

        JsonNode updated = entries.get(1);
        assertThat(updated.at("/changes/name/from").asText()).isEqualTo("Audit farm");
        assertThat(updated.at("/changes/name/to").asText()).isEqualTo("Renamed farm");
        assertThat(updated.get("changes").has("location")).isFalse();

        assertThat(entries.get(0).at("/changes/name/from").asText()).isEqualTo("Renamed farm");
    }

    @Test
    void childRecordsShowTheirParentAsAnId() throws Exception {
        Tenant a = signUp();
        long farmId = data(mvc.perform(json(auth(post(API + "/farms"), a.token), Map.of("name", "Parent farm", "location", "Kep"))))
                .get("farmId").asLong();
        long fieldId = data(mvc.perform(json(auth(post(API + "/fields"), a.token), Map.of("farmId", farmId, "fieldName", "North plot"))))
                .get("fieldId").asLong();

        JsonNode entry = list(mvc.perform(auth(get(API + "/auditLogs?resource=fields&entityId=" + fieldId), a.token))).get(0);
        assertThat(entry.get("summary").asText()).isEqualTo("North plot");
        assertThat(entry.at("/changes/farmId/to").asLong()).isEqualTo(farmId);
    }

    @Test
    void accountEventsAreRecordedWithoutSecrets() throws Exception {
        Tenant a = signUp();
        login(a.username, "WrongPassword1").andExpect(status().isUnauthorized());
        JsonNode session = data(login(a.username, PASSWORD).andExpect(status().isOk()));
        mvc.perform(json(auth(post(API + "/auth/change-password"), session.get("accessToken").asText()),
                Map.of("currentPassword", PASSWORD, "newPassword", "Changed12345"))).andExpect(status().isOk());
        JsonNode fresh = data(login(a.username, "Changed12345").andExpect(status().isOk()));
        mvc.perform(json(post(API + "/auth/logout"), Map.of("refreshToken", fresh.get("refreshToken").asText()))).andExpect(status().isOk());

        String token = data(login(a.username, "Changed12345")).get("accessToken").asText();
        ResultActions result = mvc.perform(auth(get(API + "/auditLogs?resource=users&entityId=" + a.userId), token));
        List<JsonNode> entries = list(result);
        assertThat(entries).extracting(e -> e.get("action").asText())
                .contains("SIGN_UP", "LOGIN_FAILED", "LOGIN", "PASSWORD_CHANGED", "LOGOUT");
        JsonNode failed = entries.stream().filter(e -> e.get("action").asText().equals("LOGIN_FAILED")).findFirst().orElseThrow();
        assertThat(failed.at("/changes/reason").asText()).isEqualTo("wrong password");
        JsonNode login = entries.stream().filter(e -> e.get("action").asText().equals("LOGIN")).findFirst().orElseThrow();
        assertThat(login.at("/changes/method").asText()).isEqualTo("password");
        assertThat(login.get("actorUsername").asText()).isEqualTo(a.username);
        // No password hashes or token data in the log
        String raw = result.andReturn().getResponse().getContentAsString();
        assertThat(raw).doesNotContain("$2a$", "password\":", "tokenVersion");
    }

    @Test
    void rolesAndPermissionChangesAreRecorded() throws Exception {
        Tenant a = signUp();
        String roleName = "CLERK_" + suffix().toUpperCase();
        long roleId = data(mvc.perform(json(auth(post(API + "/roles"), a.token),
                Map.of("name", roleName, "permissions", List.of("farms:read", "farms:create"))))
                .andExpect(status().isCreated())).get("roleId").asLong();
        mvc.perform(json(auth(put(API + "/roles/" + roleId), a.token),
                Map.of("name", roleName, "permissions", List.of("farms:read", "fields:read")))).andExpect(status().isOk());

        String username = "u" + suffix();
        long userId = data(mvc.perform(json(auth(post(API + "/users"), a.token), Map.of("username", username,
                "email", username + "@example.com", "password", PASSWORD, "roles", List.of("VIEWER"))))
                .andExpect(status().isCreated())).get("userId").asLong();
        mvc.perform(json(auth(put(API + "/users/" + userId + "/roles"), a.token), Map.of("roles", List.of(roleName))))
                .andExpect(status().isOk());

        List<JsonNode> roleEntries = list(mvc.perform(auth(get(API + "/auditLogs?resource=roles&action=PERMISSIONS_CHANGED&entityId=" + roleId), a.token)));
        assertThat(roleEntries).hasSize(2);
        assertThat(roleEntries.get(0).at("/changes/added").toString()).isEqualTo("[\"fields:read\"]");
        assertThat(roleEntries.get(0).at("/changes/removed").toString()).isEqualTo("[\"farms:create\"]");

        List<JsonNode> userEntries = list(mvc.perform(auth(get(API + "/auditLogs?resource=users&action=ROLES_CHANGED&entityId=" + userId), a.token)));
        assertThat(userEntries).hasSize(2);
        assertThat(userEntries.get(0).at("/changes/from").toString()).isEqualTo("[\"VIEWER\"]");
        assertThat(userEntries.get(0).at("/changes/to").toString()).isEqualTo("[\"" + roleName + "\"]");
        assertThat(userEntries.get(0).get("actorUsername").asText()).isEqualTo(a.username);
    }

    @Test
    void organizationsOnlySeeTheirOwnLog() throws Exception {
        Tenant a = signUp();
        Tenant b = signUp();
        long farmId = data(mvc.perform(json(auth(post(API + "/farms"), a.token), Map.of("name", "A's farm", "location", "Kep"))))
                .get("farmId").asLong();
        String query = API + "/auditLogs?resource=farms&entityId=" + farmId;

        assertThat(list(mvc.perform(auth(get(query), b.token)))).isEmpty();
        String sup = superToken();
        assertThat(list(mvc.perform(auth(get(query), sup)))).hasSize(1);
        assertThat(list(mvc.perform(auth(get(query), sup).header("X-Organization-Id", a.organizationId)))).hasSize(1);
        assertThat(list(mvc.perform(auth(get(query), sup).header("X-Organization-Id", b.organizationId)))).isEmpty();

        // Sign-in attempts with unknown names have no organization: only visible platform-wide
        String ghost = "ghost" + suffix();
        login(ghost, PASSWORD).andExpect(status().isUnauthorized());
        assertThat(list(mvc.perform(auth(get(API + "/auditLogs?actor=" + ghost), sup)))).hasSize(1);
        assertThat(list(mvc.perform(auth(get(API + "/auditLogs?actor=" + ghost), a.token)))).isEmpty();
    }

    @Test
    void theLogIsReadOnlyAndNeedsPermission() throws Exception {
        Tenant a = signUp();
        String viewer = "v" + suffix();
        mvc.perform(json(auth(post(API + "/users"), a.token), Map.of("username", viewer, "email", viewer + "@example.com",
                "password", PASSWORD, "roles", List.of("VIEWER")))).andExpect(status().isCreated());
        String viewerToken = data(login(viewer, PASSWORD)).get("accessToken").asText();

        mvc.perform(auth(get(API + "/auditLogs"), viewerToken)).andExpect(status().isForbidden());
        mvc.perform(auth(get(API + "/auditLogs"), a.token)).andExpect(status().isOk());
        // No create/update/delete permission exists, not even for the super admin
        String sup = superToken();
        mvc.perform(json(auth(post(API + "/auditLogs"), sup), Map.of("action", "CREATE"))).andExpect(status().isForbidden());
        mvc.perform(auth(delete(API + "/auditLogs/1"), sup)).andExpect(status().isForbidden());
    }

    @Test
    void deviceActivityIsNotLoggedButUserChangesToDevicesAre() throws Exception {
        Tenant a = signUp();
        long farmId = data(mvc.perform(json(auth(post(API + "/farms"), a.token), Map.of("name", "Device farm", "location", "Kep"))))
                .get("farmId").asLong();
        JsonNode created = data(mvc.perform(json(auth(post(API + "/devices"), a.token),
                Map.of("name", "Probe", "kind", "SENSOR", "farmId", farmId))).andExpect(status().isCreated()));
        long deviceId = created.at("/device/deviceId").asLong();
        String key = created.get("apiKey").asText();

        mvc.perform(post(API + "/device/readings").header("X-Device-Key", key).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("readings", List.of(Map.of("metric", "soil_moisture", "value", 30)), "battery", 90))))
                .andExpect(status().isAccepted());
        mvc.perform(auth(post(API + "/devices/" + deviceId + "/rotate-key"), a.token)).andExpect(status().isOk());

        List<JsonNode> entries = list(mvc.perform(auth(get(API + "/auditLogs?resource=devices&entityId=" + deviceId), a.token)));
        // CREATE + key rotation (apiKeyPrefix changed); the device's own check-in isn't logged
        assertThat(entries).extracting(e -> e.get("action").asText()).containsExactly("UPDATE", "CREATE");
        assertThat(entries.get(0).get("changes").has("apiKeyPrefix")).isTrue();
        assertThat(entries.get(0).get("changes").has("apiKeyHash")).isFalse();
        assertThat(entries.get(0).get("changes").has("lastSeenAt")).isFalse();
    }

    // ---------- helpers ----------

    private Tenant signUp() throws Exception {
        String username = "a" + suffix();
        JsonNode body = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username,
                "email", username + "@example.com", "password", PASSWORD, "organizationName", "Org " + username)))
                .andExpect(status().isCreated()));
        JsonNode user = body.get("user");
        return new Tenant(username, body.get("accessToken").asText(), body.get("refreshToken").asText(),
                user.get("userId").asLong(), user.get("organizationId").asLong());
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(json(post(API + "/auth/login"), Map.of("username", username, "password", password)));
    }

    private String superToken() throws Exception {
        return data(login("superadmin", "super123")).get("accessToken").asText();
    }

    private List<JsonNode> list(ResultActions result) throws Exception {
        List<JsonNode> items = new ArrayList<>();
        data(result.andExpect(status().isOk())).forEach(items::add);
        return items;
    }

    private JsonNode data(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("data");
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
