package com.thoeun.agriculture.security;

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

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * End-to-end tests through the real security filter chain, against H2.
 * The "test" profile bootstraps admin / AdminPass123 and locks after 3 failed logins.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowTests {

    private static final String AUTH = "/api/v1/auth";
    private static final String PASSWORD = "Password123";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    // ---------- public vs protected ----------

    @Test
    void rootIsPublic() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());
    }

    @Test
    void protectedEndpointWithoutTokenReturns401Json() throws Exception {
        mvc.perform(get("/api/v1/farms"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void garbageTokenIsRejected() throws Exception {
        mvc.perform(withToken(get("/api/v1/farms"), "not.a.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid access token"));
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        String token = register(uniqueName()).get("accessToken").asText();
        String tampered = token.substring(0, token.length() - 4) + (token.endsWith("AAAA") ? "BBBB" : "AAAA");
        mvc.perform(withToken(get("/api/v1/farms"), tampered)).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenCannotBeUsedAsAccessToken() throws Exception {
        String refresh = register(uniqueName()).get("refreshToken").asText();
        mvc.perform(withToken(get("/api/v1/farms"), refresh)).andExpect(status().isUnauthorized());
    }

    // ---------- register / login ----------

    @Test
    void registerCreatesAnOrganizationWithTheUserAsAdmin() throws Exception {
        String username = uniqueName();
        JsonNode data = register(username);
        assertThat(data.get("tokenType").asText()).isEqualTo("Bearer");
        assertThat(data.get("expiresIn").asLong()).isEqualTo(900);
        assertThat(data.get("user").get("username").asText()).isEqualTo(username);
        assertThat(data.get("user").get("roles").toString()).isEqualTo("[\"ADMIN\"]");
        assertThat(data.get("user").get("organizationName").asText()).isEqualTo(username + "'s farm");
        assertThat(data.get("user").has("password")).isFalse();

        mvc.perform(withToken(get(AUTH + "/me"), data.get("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username));
    }

    @Test
    void duplicateUsernameOrEmailReturns409() throws Exception {
        String username = uniqueName();
        register(username);
        mvc.perform(json(post(AUTH + "/register"), registerBody(username, "other-" + username + "@example.com")))
                .andExpect(status().isConflict());
        mvc.perform(json(post(AUTH + "/register"), registerBody("x" + username, username + "@example.com")))
                .andExpect(status().isConflict());
    }

    @Test
    void weakPasswordIsRejected() throws Exception {
        String username = uniqueName();
        Map<String, String> body = Map.of("username", username, "email", username + "@example.com", "password", "short");
        mvc.perform(json(post(AUTH + "/register"), body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.password").exists());
    }

    @Test
    void loginWorksWithUsernameOrEmail() throws Exception {
        String username = uniqueName();
        register(username);
        login(username, PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.data.accessToken").isNotEmpty());
        login(username.toUpperCase() + "@EXAMPLE.COM", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void wrongPasswordAndUnknownUserGiveTheSame401() throws Exception {
        String username = uniqueName();
        register(username);
        login(username, "WrongPass999")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username or password"));
        login("nobody-" + username, PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username or password"));
    }

    @Test
    void accountLocksAfterRepeatedFailuresAndAdminCanUnlock() throws Exception {
        String username = uniqueName();
        long userId = member(username).get("user").get("userId").asLong();
        for (int i = 0; i < 3; i++) {
            login(username, "WrongPass999").andExpect(status().isUnauthorized());
        }
        // Even the right password is refused while locked
        login(username, PASSWORD).andExpect(status().isLocked());

        mvc.perform(withToken(post("/api/v1/users/" + userId + "/unlock"), adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.locked").value(false));
        login(username, PASSWORD).andExpect(status().isOk());
    }

    // ---------- role-based access ----------

    @Test
    void viewerCanReadButNotWrite() throws Exception {
        String token = member(uniqueName()).get("accessToken").asText();
        mvc.perform(withToken(get("/api/v1/farms"), token)).andExpect(status().isOk());
        mvc.perform(json(withToken(post("/api/v1/farms"), token), farmBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You do not have permission to perform this action"));
        mvc.perform(withToken(get("/api/v1/users"), token)).andExpect(status().isForbidden());
    }

    @Test
    void adminCanCreateAndDelete() throws Exception {
        String admin = adminToken();
        String body = mvc.perform(json(withToken(post("/api/v1/farms"), admin), farmBody()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long farmId = objectMapper.readTree(body).get("data").get("farmId").asLong();
        mvc.perform(withToken(delete("/api/v1/farms/" + farmId), admin)).andExpect(status().isOk());
    }

    @Test
    void managerCanWriteButNotDelete() throws Exception {
        String admin = adminToken();
        String username = uniqueName();
        JsonNode user = member(username);
        long userId = user.get("user").get("userId").asLong();
        String token = user.get("accessToken").asText();

        mvc.perform(json(withToken(put("/api/v1/users/" + userId + "/roles"), admin), Map.of("roles", new String[]{"MANAGER"})))
                .andExpect(status().isOk());

        // Same token, new role: roles are read from the DB per request
        String body = mvc.perform(json(withToken(post("/api/v1/farms"), token), farmBody()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long farmId = objectMapper.readTree(body).get("data").get("farmId").asLong();
        mvc.perform(withToken(delete("/api/v1/farms/" + farmId), token)).andExpect(status().isForbidden());
    }

    // ---------- refresh / logout ----------

    @Test
    void refreshRotatesTokens() throws Exception {
        JsonNode first = register(uniqueName());
        JsonNode second = refresh(first.get("refreshToken").asText());
        assertThat(second.get("refreshToken").asText()).isNotEqualTo(first.get("refreshToken").asText());
        mvc.perform(withToken(get(AUTH + "/me"), second.get("accessToken").asText())).andExpect(status().isOk());
    }

    @Test
    void reusingARotatedRefreshTokenRevokesAllSessions() throws Exception {
        JsonNode first = register(uniqueName());
        String oldRefresh = first.get("refreshToken").asText();
        String newRefresh = refresh(oldRefresh).get("refreshToken").asText();

        mvc.perform(json(post(AUTH + "/refresh"), Map.of("refreshToken", oldRefresh)))
                .andExpect(status().isUnauthorized());
        // The legitimately rotated token is now dead too
        mvc.perform(json(post(AUTH + "/refresh"), Map.of("refreshToken", newRefresh)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesRefreshToken() throws Exception {
        String refresh = register(uniqueName()).get("refreshToken").asText();
        mvc.perform(json(post(AUTH + "/logout"), Map.of("refreshToken", refresh))).andExpect(status().isOk());
        mvc.perform(json(post(AUTH + "/refresh"), Map.of("refreshToken", refresh))).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAllInvalidatesAccessAndRefreshTokens() throws Exception {
        JsonNode session = register(uniqueName());
        String access = session.get("accessToken").asText();
        mvc.perform(withToken(post(AUTH + "/logout-all"), access)).andExpect(status().isOk());
        mvc.perform(withToken(get(AUTH + "/me"), access)).andExpect(status().isUnauthorized());
        mvc.perform(json(post(AUTH + "/refresh"), Map.of("refreshToken", session.get("refreshToken").asText())))
                .andExpect(status().isUnauthorized());
    }

    // ---------- password change ----------

    @Test
    void changePasswordKillsOldSessionsAndKeepsCaller() throws Exception {
        String username = uniqueName();
        JsonNode session = register(username);
        String oldAccess = session.get("accessToken").asText();

        mvc.perform(json(withToken(post(AUTH + "/change-password"), oldAccess),
                        Map.of("currentPassword", "WrongPass999", "newPassword", "NewPassword456")))
                .andExpect(status().isBadRequest());

        String body = mvc.perform(json(withToken(post(AUTH + "/change-password"), oldAccess),
                        Map.of("currentPassword", PASSWORD, "newPassword", "NewPassword456")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newAccess = objectMapper.readTree(body).get("data").get("accessToken").asText();

        mvc.perform(withToken(get(AUTH + "/me"), oldAccess)).andExpect(status().isUnauthorized());
        mvc.perform(withToken(get(AUTH + "/me"), newAccess)).andExpect(status().isOk());
        login(username, PASSWORD).andExpect(status().isUnauthorized());
        login(username, "NewPassword456").andExpect(status().isOk());
    }

    // ---------- admin user management ----------

    @Test
    void disablingAUserKillsTheirTokensImmediately() throws Exception {
        String username = uniqueName();
        JsonNode session = member(username);
        long userId = session.get("user").get("userId").asLong();

        mvc.perform(json(withToken(put("/api/v1/users/" + userId + "/status"), adminToken()), Map.of("enabled", false)))
                .andExpect(status().isOk());
        mvc.perform(withToken(get(AUTH + "/me"), session.get("accessToken").asText())).andExpect(status().isUnauthorized());
        login(username, PASSWORD).andExpect(status().isForbidden());
    }

    @Test
    void adminCannotLockThemselvesOut() throws Exception {
        String admin = adminToken();
        String me = mvc.perform(withToken(get(AUTH + "/me"), admin)).andReturn().getResponse().getContentAsString();
        long adminId = objectMapper.readTree(me).get("data").get("userId").asLong();

        mvc.perform(withToken(delete("/api/v1/users/" + adminId), admin)).andExpect(status().isBadRequest());
        mvc.perform(json(withToken(put("/api/v1/users/" + adminId + "/status"), admin), Map.of("enabled", false)))
                .andExpect(status().isBadRequest());
        mvc.perform(json(withToken(put("/api/v1/users/" + adminId + "/roles"), admin), Map.of("roles", new String[]{"VIEWER"})))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminCanCreateListAndDeleteUsers() throws Exception {
        String admin = adminToken();
        String username = uniqueName();
        Map<String, Object> body = Map.of("username", username, "email", username + "@example.com",
                "password", PASSWORD, "roles", new String[]{"MANAGER"});
        String created = mvc.perform(json(withToken(post("/api/v1/users"), admin), body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.roles[0]").value("MANAGER"))
                .andReturn().getResponse().getContentAsString();
        long userId = objectMapper.readTree(created).get("data").get("userId").asLong();

        mvc.perform(withToken(get("/api/v1/users"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].username").isArray());
        login(username, PASSWORD).andExpect(status().isOk());

        mvc.perform(withToken(delete("/api/v1/users/" + userId), admin)).andExpect(status().isOk());
        login(username, PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanEditUserDetails() throws Exception {
        String admin = adminToken();
        String username = uniqueName();
        long userId = member(username).get("user").get("userId").asLong();
        String taken = uniqueName();
        member(taken);

        String renamed = "r" + username;
        mvc.perform(json(withToken(put("/api/v1/users/" + userId), admin),
                        Map.of("username", renamed, "email", "NEW-" + username + "@Example.com", "firstName", " Dara ", "lastName", "")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(renamed))
                .andExpect(jsonPath("$.data.email").value("new-" + username + "@example.com"))
                .andExpect(jsonPath("$.data.firstName").value("Dara"))
                .andExpect(jsonPath("$.data.lastName").doesNotExist());
        login(renamed, PASSWORD).andExpect(status().isOk());

        // Another user's username or email: 409. Keeping your own: fine.
        mvc.perform(json(withToken(put("/api/v1/users/" + userId), admin), Map.of("username", taken, "email", "x" + username + "@example.com")))
                .andExpect(status().isConflict());
        mvc.perform(json(withToken(put("/api/v1/users/" + userId), admin), Map.of("username", renamed, "email", taken + "@example.com")))
                .andExpect(status().isConflict());
        mvc.perform(json(withToken(put("/api/v1/users/" + userId), admin), Map.of("username", renamed, "email", "new-" + username + "@example.com")))
                .andExpect(status().isOk());
        mvc.perform(json(withToken(put("/api/v1/users/" + userId), admin), Map.of("username", "1bad", "email", "nope")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void usersCanEditTheirOwnProfileButNotOthers() throws Exception {
        String username = uniqueName();
        JsonNode session = register(username);
        String token = session.get("accessToken").asText();

        mvc.perform(json(withToken(put(AUTH + "/me"), token), Map.of("email", "me-" + username + "@example.com", "firstName", "Sok", "lastName", "Chan")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.firstName").value("Sok"));
        mvc.perform(withToken(get(AUTH + "/me"), token)).andExpect(jsonPath("$.data.email").value("me-" + username + "@example.com"));

        // Another sign-up is another organization: its users are invisible (404), not just forbidden
        long other = register(uniqueName()).get("user").get("userId").asLong();
        mvc.perform(json(withToken(put("/api/v1/users/" + other), token), Map.of("username", "hijack" + username, "email", "h@example.com")))
                .andExpect(status().isNotFound());
    }

    // ---------- CORS ----------

    @Test
    void corsPreflightAllowsConfiguredOriginOnly() throws Exception {
        mvc.perform(options("/api/v1/farms")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"));
        mvc.perform(options("/api/v1/farms")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    // ---------- helpers ----------

    private static String uniqueName() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static Map<String, String> registerBody(String username, String email) {
        return Map.of("username", username, "email", email, "password", PASSWORD);
    }

    private static Map<String, String> farmBody() {
        return Map.of("name", "Farm " + uniqueName(), "location", "Battambang");
    }

    private JsonNode register(String username) throws Exception {
        String body = mvc.perform(json(post(AUTH + "/register"), registerBody(username, username + "@example.com")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("data");
    }

    /** A VIEWER created by the bootstrap admin in its own organization, signed in. */
    private JsonNode member(String username) throws Exception {
        mvc.perform(json(withToken(post("/api/v1/users"), adminToken()), Map.of("username", username,
                        "email", username + "@example.com", "password", PASSWORD, "roles", new String[]{"VIEWER"})))
                .andExpect(status().isCreated());
        String body = login(username, PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("data");
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(json(post(AUTH + "/login"), Map.of("username", username, "password", password)));
    }

    private JsonNode refresh(String refreshToken) throws Exception {
        String body = mvc.perform(json(post(AUTH + "/refresh"), Map.of("refreshToken", refreshToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("data");
    }

    private String adminToken() throws Exception {
        String body = login("admin", "AdminPass123").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("data").get("accessToken").asText();
    }

    private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }
}
