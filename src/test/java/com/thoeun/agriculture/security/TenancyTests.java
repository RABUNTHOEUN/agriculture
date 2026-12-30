package com.thoeun.agriculture.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.thoeun.agriculture.config.RoleSeeder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Organizations never see each other's data, users or roles; the super admin sees what it selects. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenancyTests {

    private static final String API = "/api/v1";
    private static final String PASSWORD = "Password123";
    private static final String ORG_HEADER = "X-Organization-Id";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RoleSeeder roleSeeder;

    /** A signed-up user: the ADMIN of a brand new organization. */
    private record Tenant(String token, long userId, long organizationId, String organizationName) {
    }

    // ---------- farm data ----------

    @Test
    void organizationsCantSeeOrTouchEachOthersData() throws Exception {
        Tenant a = signUp();
        Tenant b = signUp();
        long farmA = data(mvc.perform(json(auth(post(API + "/farms"), a.token), Map.of("name", "A farm " + suffix(), "location", "Kep")))
                .andExpect(status().isCreated())).get("farmId").asLong();
        long fieldA = data(mvc.perform(json(auth(post(API + "/fields"), a.token), Map.of("farmId", farmA, "fieldName", "A field")))
                .andExpect(status().isOk())).get("fieldId").asLong();

        // B's lists don't include A's records
        assertThat(ids(mvc.perform(auth(get(API + "/farms"), b.token)), "farmId")).doesNotContain(farmA);
        assertThat(ids(mvc.perform(auth(get(API + "/fields"), b.token)), "fieldId")).doesNotContain(fieldA);
        // Direct IDs are 404, for reads and writes
        mvc.perform(auth(get(API + "/farms/" + farmA), b.token)).andExpect(status().isNotFound());
        mvc.perform(json(auth(put(API + "/farms/" + farmA), b.token), Map.of("name", "Stolen", "location", "Elsewhere")))
                .andExpect(status().isNotFound());
        mvc.perform(auth(delete(API + "/farms/" + farmA), b.token)).andExpect(status().isNotFound());
        // Can't attach a record to another organization's farm
        mvc.perform(json(auth(post(API + "/fields"), b.token), Map.of("farmId", farmA, "fieldName", "Sneaky")))
                .andExpect(status().isNotFound());

        // A still has its data untouched
        mvc.perform(auth(get(API + "/farms/" + farmA), a.token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value(org.hamcrest.Matchers.startsWith("A farm")));
        // The organization column never leaks into the API
        assertThat(data(mvc.perform(auth(get(API + "/farms/" + farmA), a.token))).has("organizationId")).isFalse();
    }

    @Test
    void superAdminWorksInTheSelectedOrganization() throws Exception {
        Tenant a = signUp();
        Tenant b = signUp();
        long farmA = data(mvc.perform(json(auth(post(API + "/farms"), a.token), Map.of("name", "SA farm " + suffix(), "location", "Kep"))))
                .get("farmId").asLong();
        String sup = superToken();

        assertThat(ids(mvc.perform(auth(get(API + "/farms"), sup).header(ORG_HEADER, a.organizationId)), "farmId")).contains(farmA);
        assertThat(ids(mvc.perform(auth(get(API + "/farms"), sup).header(ORG_HEADER, b.organizationId)), "farmId")).doesNotContain(farmA);
        // No organization selected: read across all, but no writes
        assertThat(ids(mvc.perform(auth(get(API + "/farms"), sup)), "farmId")).contains(farmA);
        mvc.perform(json(auth(post(API + "/farms"), sup), Map.of("name", "Nowhere " + suffix(), "location", "Elsewhere")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Select an organization first"));
        // Writes land in the selected organization
        long farmB = data(mvc.perform(json(auth(post(API + "/farms"), sup).header(ORG_HEADER, b.organizationId),
                        Map.of("name", "Made by super " + suffix(), "location", "Elsewhere")))
                .andExpect(status().isCreated())).get("farmId").asLong();
        assertThat(ids(mvc.perform(auth(get(API + "/farms"), b.token)), "farmId")).contains(farmB);
        mvc.perform(auth(get(API + "/farms"), sup).header(ORG_HEADER, 999_999)).andExpect(status().isBadRequest());
    }

    @Test
    void regularUsersCantPickAnotherOrganization() throws Exception {
        Tenant a = signUp();
        Tenant b = signUp();
        long farmA = data(mvc.perform(json(auth(post(API + "/farms"), a.token), Map.of("name", "Hdr farm " + suffix(), "location", "Kep"))))
                .get("farmId").asLong();
        // The header is ignored for non-super-admins
        assertThat(ids(mvc.perform(auth(get(API + "/farms"), b.token).header(ORG_HEADER, a.organizationId)), "farmId"))
                .doesNotContain(farmA);
    }

    // ---------- organizations ----------

    @Test
    void onlySuperAdminsManageOrganizations() throws Exception {
        Tenant a = signUp();
        mvc.perform(auth(get(API + "/organizations"), a.token)).andExpect(status().isForbidden());
        mvc.perform(json(auth(post(API + "/organizations"), a.token), Map.of("name", "Mine " + suffix()))).andExpect(status().isForbidden());

        String sup = superToken();
        String name = "Coop " + suffix();
        long orgId = data(mvc.perform(json(auth(post(API + "/organizations"), sup), Map.of("name", name, "description", "A cooperative")))
                .andExpect(status().isCreated())).get("organizationId").asLong();
        mvc.perform(json(auth(post(API + "/organizations"), sup), Map.of("name", name))).andExpect(status().isConflict());
        JsonNode listed = data(mvc.perform(auth(get(API + "/organizations"), sup)));
        assertThat(listed.findValuesAsText("name")).contains(name, a.organizationName);

        // Empty organizations can be deleted; ones with users can't
        mvc.perform(auth(delete(API + "/organizations/" + a.organizationId), sup)).andExpect(status().isConflict());
        mvc.perform(auth(delete(API + "/organizations/" + orgId), sup)).andExpect(status().isOk());
    }

    @Test
    void disablingAnOrganizationLocksOutItsUsers() throws Exception {
        String username = "d" + suffix();
        Tenant a = signUp(username);
        String sup = superToken();
        mvc.perform(json(auth(put(API + "/organizations/" + a.organizationId), sup), Map.of("name", a.organizationName, "active", false)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(false));

        mvc.perform(auth(get(API + "/auth/me"), a.token)).andExpect(status().isUnauthorized());
        login(username).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("Your organization is disabled"));

        mvc.perform(json(auth(put(API + "/organizations/" + a.organizationId), sup), Map.of("name", a.organizationName, "active", true)))
                .andExpect(status().isOk());
        login(username).andExpect(status().isOk());
    }

    // ---------- users and roles ----------

    @Test
    void usersAndCustomRolesStayInsideTheirOrganization() throws Exception {
        Tenant a = signUp();
        Tenant b = signUp();

        // A's user list only contains A's people
        assertThat(ids(mvc.perform(auth(get(API + "/users"), a.token)), "userId")).contains(a.userId).doesNotContain(b.userId);
        mvc.perform(auth(get(API + "/users/" + b.userId), a.token)).andExpect(status().isNotFound());

        // A's custom role: invisible and unassignable for B
        String roleName = "A_ONLY_" + suffix().toUpperCase();
        long roleId = data(mvc.perform(json(auth(post(API + "/roles"), a.token), Map.of("name", roleName, "permissions", List.of("farms:read"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.organizationId").value(a.organizationId))).get("roleId").asLong();
        assertThat(data(mvc.perform(auth(get(API + "/roles"), b.token))).findValuesAsText("name")).doesNotContain(roleName)
                .contains("ADMIN", "VIEWER");
        mvc.perform(auth(get(API + "/roles/" + roleId), b.token)).andExpect(status().isNotFound());
        mvc.perform(json(auth(post(API + "/users"), b.token), Map.of("username", "x" + suffix(), "email", "x" + suffix() + "@example.com",
                "password", PASSWORD, "roles", List.of(roleName)))).andExpect(status().isBadRequest());

        // Shared roles affect every organization, so org admins can't edit them
        long viewerId = data(mvc.perform(auth(get(API + "/roles"), a.token))).findParents("name").stream()
                .filter(r -> r.get("name").asText().equals("VIEWER")).findFirst().orElseThrow().get("roleId").asLong();
        mvc.perform(json(auth(put(API + "/roles/" + viewerId), a.token), Map.of("name", "VIEWER", "permissions", List.of("farms:read"))))
                .andExpect(status().isForbidden());

        // Users an org admin creates join that admin's organization, whatever they ask for
        String member = "m" + suffix();
        JsonNode created = data(mvc.perform(json(auth(post(API + "/users"), a.token), Map.of("username", member, "email", member + "@example.com",
                "password", PASSWORD, "roles", List.of("VIEWER"), "organizationId", b.organizationId))).andExpect(status().isCreated()));
        assertThat(created.get("organizationId").asLong()).isEqualTo(a.organizationId);
    }

    @Test
    void signUpRejectsATakenOrganizationName() throws Exception {
        Tenant a = signUp();
        String u = "s" + suffix();
        mvc.perform(json(post(API + "/auth/register"), Map.of("username", u, "email", u + "@example.com", "password", PASSWORD,
                "organizationName", a.organizationName))).andExpect(status().isConflict());
    }

    // ---------- migration ----------

    @Test
    void dataWithoutAnOrganizationIsMovedToTheDefaultOne() throws Exception {
        // Adding the NOT NULL column to an existing MySQL table fills old rows with 0
        jdbc.update("insert into farm (name, location, created_at, organization_id) values (?, 'Old place', current_timestamp, 0)", "Orphan farm");
        roleSeeder.run(null);
        Long org = jdbc.queryForObject("select organization_id from farm where name = 'Orphan farm'", Long.class);
        Long defaultOrg = jdbc.queryForObject("select organization_id from organizations where name = 'Default organization'", Long.class);
        assertThat(org).isEqualTo(defaultOrg);
        jdbc.update("delete from farm where name = 'Orphan farm'");
    }

    // ---------- helpers ----------

    private Tenant signUp() throws Exception {
        return signUp("t" + suffix());
    }

    private Tenant signUp(String username) throws Exception {
        String orgName = "Org " + username;
        JsonNode body = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username,
                        "email", username + "@example.com", "password", PASSWORD, "organizationName", orgName)))
                .andExpect(status().isCreated()));
        JsonNode user = body.get("user");
        return new Tenant(body.get("accessToken").asText(), user.get("userId").asLong(), user.get("organizationId").asLong(), orgName);
    }

    private ResultActions login(String username) throws Exception {
        return mvc.perform(json(post(API + "/auth/login"), Map.of("username", username, "password", PASSWORD)));
    }

    private String superToken() throws Exception {
        return data(mvc.perform(json(post(API + "/auth/login"), Map.of("username", "superadmin", "password", "super123"))))
                .get("accessToken").asText();
    }

    private List<Long> ids(ResultActions result, String key) throws Exception {
        return data(result.andExpect(status().isOk())).findValues(key).stream().map(JsonNode::asLong).toList();
    }

    private JsonNode data(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("data");
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }
}
