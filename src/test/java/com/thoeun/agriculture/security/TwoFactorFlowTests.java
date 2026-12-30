package com.thoeun.agriculture.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.thoeun.agriculture.services.auth.TotpService;
import com.thoeun.agriculture.support.MutableClock;
import com.thoeun.agriculture.support.TestClockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Authenticator-app 2FA and passkey endpoints end to end. The clock is controllable,
 * so codes for any time step can be generated and the one-use rule tested.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestClockConfig.class)
class TwoFactorFlowTests {

    private static final String AUTH = "/api/v1/auth";
    private static final String PASSWORD = "Password123";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TotpService totp;

    @Autowired
    private MutableClock clock;

    // ---------- setup ----------

    @Test
    void setupRequiresAValidCodeBeforeTurningOn() throws Exception {
        String token = register(uniqueName()).get("accessToken").asText();
        mvc.perform(withToken(get(AUTH + "/2fa"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        JsonNode setup = data(mvc.perform(withToken(post(AUTH + "/2fa/setup"), token)).andExpect(status().isOk()));
        String secret = setup.get("secret").asText();
        assertThat(secret).matches("[A-Z2-7]{32}");
        assertThat(setup.get("otpauthUri").asText()).startsWith("otpauth://totp/AGC%20Farm").contains("secret=" + secret);

        mvc.perform(json(withToken(post(AUTH + "/2fa/enable"), token), Map.of("code", "000000")))
                .andExpect(status().isBadRequest());
        mvc.perform(withToken(get(AUTH + "/me"), token)).andExpect(jsonPath("$.data.twoFactorEnabled").value(false));

        JsonNode enabled = data(mvc.perform(json(withToken(post(AUTH + "/2fa/enable"), token), Map.of("code", codeNow(secret))))
                .andExpect(status().isOk()));
        assertThat(enabled.get("recoveryCodes")).hasSize(10);
        assertThat(enabled.get("recoveryCodes").get(0).asText()).matches("[a-z2-9]{5}-[a-z2-9]{5}");

        mvc.perform(withToken(get(AUTH + "/me"), token)).andExpect(jsonPath("$.data.twoFactorEnabled").value(true));
        mvc.perform(withToken(get(AUTH + "/2fa"), token)).andExpect(jsonPath("$.data.recoveryCodesRemaining").value(10));
    }

    // ---------- login ----------

    @Test
    void loginNeedsTheCodeAfterThePassword() throws Exception {
        String username = uniqueName();
        String secret = enable2fa(username).secret;

        JsonNode challenge = data(login(username, PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Two-factor code required")));
        assertThat(challenge.get("mfaRequired").asBoolean()).isTrue();
        assertThat(challenge.has("accessToken")).isFalse();
        String ticket = challenge.get("mfaToken").asText();

        // The ticket alone grants nothing
        mvc.perform(withToken(get(AUTH + "/me"), ticket)).andExpect(status().isUnauthorized());

        verify(ticket, "123456").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Invalid code"));
        // The code used to enable 2FA can't be replayed
        verify(ticket, codeNow(secret)).andExpect(status().isUnauthorized());

        clock.advance(Duration.ofSeconds(30));
        JsonNode tokens = data(verify(ticket, codeNow(secret)).andExpect(status().isOk()));
        mvc.perform(withToken(get(AUTH + "/me"), tokens.get("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username));
    }

    @Test
    void recoveryCodesWorkOnceAndAcceptAnyFormatting() throws Exception {
        String username = uniqueName();
        String recovery = enable2fa(username).recoveryCode;

        String ticket = data(login(username, PASSWORD)).get("mfaToken").asText();
        verify(ticket, " " + recovery.toUpperCase() + " ").andExpect(status().isOk());

        String ticket2 = data(login(username, PASSWORD)).get("mfaToken").asText();
        verify(ticket2, recovery).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongCodesLockTheAccount() throws Exception {
        String username = uniqueName();
        String secret = enable2fa(username).secret;
        String ticket = data(login(username, PASSWORD)).get("mfaToken").asText();

        // The test profile locks after 3 failures
        for (int i = 0; i < 3; i++) {
            verify(ticket, "111111").andExpect(status().isUnauthorized());
        }
        clock.advance(Duration.ofSeconds(30));
        verify(ticket, codeNow(secret)).andExpect(status().isLocked());
        login(username, PASSWORD).andExpect(status().isLocked());
    }

    @Test
    void garbageOrAccessTokenIsNotATicket() throws Exception {
        verify("not-a-token", "123456").andExpect(status().isUnauthorized());
        String access = register(uniqueName()).get("accessToken").asText();
        verify(access, "123456").andExpect(status().isUnauthorized());
    }

    // ---------- manage ----------

    @Test
    void disableNeedsPasswordAndCode() throws Exception {
        String username = uniqueName();
        Enabled e = enable2fa(username);

        mvc.perform(json(withToken(post(AUTH + "/2fa/disable"), e.accessToken), Map.of("password", "WrongPass999", "code", e.recoveryCode)))
                .andExpect(status().isBadRequest());
        clock.advance(Duration.ofSeconds(30));
        mvc.perform(json(withToken(post(AUTH + "/2fa/disable"), e.accessToken), Map.of("password", PASSWORD, "code", codeNow(e.secret))))
                .andExpect(status().isOk());

        login(username, PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @Test
    void regeneratingRecoveryCodesInvalidatesTheOldOnes() throws Exception {
        String username = uniqueName();
        Enabled e = enable2fa(username);

        clock.advance(Duration.ofSeconds(30));
        JsonNode fresh = data(mvc.perform(json(withToken(post(AUTH + "/2fa/recovery-codes"), e.accessToken), Map.of("code", codeNow(e.secret))))
                .andExpect(status().isOk()));
        assertThat(fresh.get("recoveryCodes")).hasSize(10);

        String ticket = data(login(username, PASSWORD)).get("mfaToken").asText();
        verify(ticket, e.recoveryCode).andExpect(status().isUnauthorized());
        verify(ticket, fresh.get("recoveryCodes").get(0).asText()).andExpect(status().isOk());
    }

    @Test
    void adminCanReset2fa() throws Exception {
        String username = uniqueName();
        Enabled e = enable2fa(username);
        long userId = data(mvc.perform(withToken(get(AUTH + "/me"), e.accessToken))).get("userId").asLong();

        // The user signed up, so they own their organization; another organization's admin can't even see them
        String otherAdmin = data(login("admin", "AdminPass123")).get("accessToken").asText();
        mvc.perform(withToken(post("/api/v1/users/" + userId + "/reset-2fa"), otherAdmin)).andExpect(status().isNotFound());

        String superAdmin = data(login("superadmin", "super123")).get("accessToken").asText();
        mvc.perform(withToken(post("/api/v1/users/" + userId + "/reset-2fa"), superAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.twoFactorEnabled").value(false));
        login(username, PASSWORD).andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    // ---------- passkeys (endpoints; the full ceremony needs a browser authenticator) ----------

    @Test
    void passkeyLoginOptionsArePublicAndRequireUserVerification() throws Exception {
        JsonNode options = data(mvc.perform(post(AUTH + "/passkeys/login/options")).andExpect(status().isOk()));
        assertThat(options.get("requestId").asText()).isNotBlank();
        assertThat(options.get("publicKey").get("challenge").asText()).isNotBlank();
        assertThat(options.get("publicKey").get("rpId").asText()).isEqualTo("localhost");
        assertThat(options.get("publicKey").get("userVerification").asText()).isEqualTo("required");
    }

    @Test
    void passkeyRegistrationNeedsLoginAndADiscoverableCredential() throws Exception {
        mvc.perform(post(AUTH + "/passkeys/register/options")).andExpect(status().isUnauthorized());

        String token = register(uniqueName()).get("accessToken").asText();
        JsonNode options = data(mvc.perform(withToken(post(AUTH + "/passkeys/register/options"), token)).andExpect(status().isOk()));
        JsonNode publicKey = options.get("publicKey");
        assertThat(publicKey.get("rp").get("id").asText()).isEqualTo("localhost");
        assertThat(publicKey.get("user").get("id").asText()).isNotBlank();
        assertThat(publicKey.get("authenticatorSelection").get("residentKey").asText()).isEqualTo("required");

        // A bogus credential is rejected, and the challenge can't be retried
        Map<String, Object> bogus = Map.of("requestId", options.get("requestId").asText(), "credential", Map.of("id", "x", "type", "public-key"));
        mvc.perform(json(withToken(post(AUTH + "/passkeys/register/verify"), token), bogus)).andExpect(status().isBadRequest());
        mvc.perform(json(withToken(post(AUTH + "/passkeys/register/verify"), token), bogus))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Passkey setup timed out. Please try again."));

        mvc.perform(withToken(get(AUTH + "/passkeys"), token)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void bogusPasskeyLoginIsRejected() throws Exception {
        String requestId = data(mvc.perform(post(AUTH + "/passkeys/login/options"))).get("requestId").asText();
        mvc.perform(json(post(AUTH + "/passkeys/login/verify"), Map.of("requestId", requestId, "credential", Map.of("id", "x"))))
                .andExpect(status().isUnauthorized());
        mvc.perform(json(post(AUTH + "/passkeys/login/verify"), Map.of("requestId", "unknown", "credential", Map.of("id", "x"))))
                .andExpect(status().isUnauthorized());
    }

    // ---------- helpers ----------

    private record Enabled(String accessToken, String secret, String recoveryCode) {
    }

    private Enabled enable2fa(String username) throws Exception {
        String token = register(username).get("accessToken").asText();
        String secret = data(mvc.perform(withToken(post(AUTH + "/2fa/setup"), token))).get("secret").asText();
        JsonNode codes = data(mvc.perform(json(withToken(post(AUTH + "/2fa/enable"), token), Map.of("code", codeNow(secret))))
                .andExpect(status().isOk()));
        return new Enabled(token, secret, codes.get("recoveryCodes").get(0).asText());
    }

    private String codeNow(String secret) {
        return totp.codeAt(secret, totp.currentStep());
    }

    private ResultActions verify(String ticket, String code) throws Exception {
        return mvc.perform(json(post(AUTH + "/2fa/verify"), Map.of("mfaToken", ticket, "code", code)));
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(json(post(AUTH + "/login"), Map.of("username", username, "password", password)));
    }

    private JsonNode register(String username) throws Exception {
        return data(mvc.perform(json(post(AUTH + "/register"),
                Map.of("username", username, "email", username + "@example.com", "password", PASSWORD)))
                .andExpect(status().isCreated()));
    }

    private JsonNode data(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("data");
    }

    private static String uniqueName() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }
}
