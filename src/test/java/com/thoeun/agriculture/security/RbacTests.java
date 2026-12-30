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

/** Roles, permissions, the seeded super admin, and the escalation guards. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RbacTests {

    private static final String API = "/api/v1";
    private static final String PASSWORD = "Password123";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RoleSeeder roleSeeder;

    // ---------- seeding ----------

    @Test
    void superAdminIsSeededWithEveryPermission() throws Exception {
        JsonNode user = data(login("superadmin", "super123").andExpect(status().isOk())).get("user");
        assertThat(user.get("roles").toString()).isEqualTo("[\"SUPER_ADMIN\"]");
        assertThat(user.get("permissions")).hasSize(PermissionCatalog.ALL.size());
    }

    @Test
    void builtInRolesAndCatalogAreAvailable() throws Exception {
        String token = superToken();
        JsonNode roles = data(mvc.perform(withToken(get(API + "/roles"), token)).andExpect(status().isOk()));
        assertThat(roles.findValuesAsText("name")).contains("SUPER_ADMIN", "ADMIN", "MANAGER", "VIEWER");
        JsonNode viewer = find(roles, "VIEWER");
        assertThat(viewer.get("system").asBoolean()).isTrue();
        assertThat(viewer.get("permissions").toString()).contains("farms:read").doesNotContain("farms:create");

        JsonNode catalog = data(mvc.perform(withToken(get(API + "/roles/permissions"), token)).andExpect(status().isOk()));
        assertThat(catalog.get("actions")).hasSize(4);
        assertThat(catalog.get("resources").findValuesAsText("key")).contains("farms", "users", "roles");
    }

    // ---------- enforcement ----------

    @Test
    void customRolePermissionsAreEnforcedAndChangesApplyImmediately() throws Exception {
        String sup = superToken();
        String roleName = "CLERK_" + suffix().toUpperCase();
        long roleId = data(mvc.perform(json(withToken(post(API + "/roles"), sup),
                        Map.of("name", roleName.toLowerCase(), "description", "Farm records only", "permissions", List.of("farms:read", "farms:create"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value(roleName))).get("roleId").asLong();

        String username = "c" + suffix();
        createUser(sup, username, List.of(roleName)).andExpect(status().isCreated());
        String clerk = data(login(username, PASSWORD)).get("accessToken").asText();

        mvc.perform(withToken(get(API + "/farms"), clerk)).andExpect(status().isOk());
        String farm = mvc.perform(json(withToken(post(API + "/farms"), clerk), Map.of("name", "Clerk farm " + suffix(), "location", "Kep")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long farmId = objectMapper.readTree(farm).get("data").get("farmId").asLong();
        mvc.perform(withToken(delete(API + "/farms/" + farmId), clerk)).andExpect(status().isForbidden());
        mvc.perform(json(withToken(put(API + "/farms/" + farmId), clerk), Map.of("name", "x Farm", "location", "Kep"))).andExpect(status().isForbidden());
        mvc.perform(withToken(get(API + "/fields"), clerk)).andExpect(status().isForbidden());
        mvc.perform(withToken(get(API + "/users"), clerk)).andExpect(status().isForbidden());
        mvc.perform(withToken(get(API + "/roles"), clerk)).andExpect(status().isForbidden());
        // Own account endpoints need no permission
        mvc.perform(withToken(get(API + "/auth/me"), clerk))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissions[0]").value("farms:create"));

        // Grant fields:read: the same token works right away
        mvc.perform(json(withToken(put(API + "/roles/" + roleId), sup),
                        Map.of("name", roleName, "permissions", List.of("farms:read", "farms:create", "fields:read"))))
                .andExpect(status().isOk());
        mvc.perform(withToken(get(API + "/fields"), clerk)).andExpect(status().isOk());
    }

    @Test
    void unknownApiPathsAreDenied() throws Exception {
        mvc.perform(withToken(get(API + "/not-a-resource"), superToken())).andExpect(status().isForbidden());
    }

    // ---------- escalation guards ----------

    @Test
    void adminCannotTouchSuperAdmins() throws Exception {
        String admin = adminToken();
        long superId = data(mvc.perform(withToken(get(API + "/auth/me"), superToken()))).get("userId").asLong();
        String username = "v" + suffix();
        long victim = data(createUser(admin, username, List.of("VIEWER"))).get("userId").asLong();

        mvc.perform(json(withToken(put(API + "/users/" + victim + "/roles"), admin), Map.of("roles", List.of("SUPER_ADMIN"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only a super admin can grant SUPER_ADMIN"));
        createUser(admin, "s" + suffix(), List.of("SUPER_ADMIN")).andExpect(status().isForbidden());
        // Super admins belong to no organization, so to an org admin they don't exist
        mvc.perform(json(withToken(put(API + "/users/" + superId + "/status"), admin), Map.of("enabled", false)))
                .andExpect(status().isNotFound());
        mvc.perform(withToken(delete(API + "/users/" + superId), admin)).andExpect(status().isNotFound());
        mvc.perform(json(withToken(put(API + "/users/" + superId), admin), Map.of("username", "pwned", "email", "p@example.com")))
                .andExpect(status().isNotFound());
    }

    @Test
    void youCanOnlyGrantPermissionsYouHold() throws Exception {
        String sup = superToken();
        String managerRole = "UMGR_" + suffix().toUpperCase();
        // User/role management plus read access to all farm data (exactly what VIEWER grants)
        List<String> perms = new java.util.ArrayList<>(PermissionCatalog.farmData("read"));
        perms.addAll(List.of("users:read", "users:create", "users:update", "roles:read", "roles:create", "roles:update"));
        mvc.perform(json(withToken(post(API + "/roles"), sup), Map.of("name", managerRole, "permissions", perms)))
                .andExpect(status().isCreated());
        String username = "m" + suffix();
        createUser(sup, username, List.of(managerRole)).andExpect(status().isCreated());
        String mgr = data(login(username, PASSWORD)).get("accessToken").asText();

        // Role with a permission the manager lacks: refused; with ones they hold: fine
        mvc.perform(json(withToken(post(API + "/roles"), mgr), Map.of("name", "X_" + suffix(), "permissions", List.of("farms:delete"))))
                .andExpect(status().isForbidden());
        mvc.perform(json(withToken(post(API + "/roles"), mgr), Map.of("name", "Y_" + suffix(), "permissions", List.of("farms:read"))))
                .andExpect(status().isCreated());
        // ADMIN has permissions they lack, so they can't grant it or manage an admin; VIEWER is a subset, so fine
        createUser(mgr, "a" + suffix(), List.of("ADMIN")).andExpect(status().isForbidden());
        createUser(mgr, "b" + suffix(), List.of("VIEWER")).andExpect(status().isCreated());
        long adminId = data(mvc.perform(withToken(get(API + "/auth/me"), adminToken()))).get("userId").asLong();
        mvc.perform(withToken(post(API + "/users/" + adminId + "/unlock"), mgr)).andExpect(status().isForbidden());
        // Nobody changes their own roles
        long mgrId = data(mvc.perform(withToken(get(API + "/auth/me"), mgr))).get("userId").asLong();
        mvc.perform(json(withToken(put(API + "/users/" + mgrId + "/roles"), mgr), Map.of("roles", List.of("VIEWER"))))
                .andExpect(status().isBadRequest());
    }

    // ---------- role rules ----------

    @Test
    void builtInAndInUseRolesAreProtected() throws Exception {
        String sup = superToken();
        JsonNode roles = data(mvc.perform(withToken(get(API + "/roles"), sup)));
        long superRole = find(roles, "SUPER_ADMIN").get("roleId").asLong();
        long adminRole = find(roles, "ADMIN").get("roleId").asLong();
        long managerRole = find(roles, "MANAGER").get("roleId").asLong();

        mvc.perform(json(withToken(put(API + "/roles/" + superRole), sup), Map.of("name", "SUPER_ADMIN", "permissions", List.of())))
                .andExpect(status().isBadRequest());
        mvc.perform(withToken(delete(API + "/roles/" + adminRole), sup)).andExpect(status().isBadRequest());
        mvc.perform(json(withToken(put(API + "/roles/" + managerRole), sup), Map.of("name", "BOSS", "permissions", List.of("farms:read"))))
                .andExpect(status().isBadRequest());

        mvc.perform(json(withToken(post(API + "/roles"), sup), Map.of("name", "BAD_" + suffix(), "permissions", List.of("farms:fly"))))
                .andExpect(status().isBadRequest());
        mvc.perform(json(withToken(post(API + "/roles"), sup), Map.of("name", "1bad", "permissions", List.of())))
                .andExpect(status().isBadRequest());
        mvc.perform(json(withToken(post(API + "/roles"), sup), Map.of("name", "viewer", "permissions", List.of())))
                .andExpect(status().isConflict());

        String inUse = "INUSE_" + suffix().toUpperCase();
        long inUseId = data(mvc.perform(json(withToken(post(API + "/roles"), sup), Map.of("name", inUse, "permissions", List.of("farms:read")))))
                .get("roleId").asLong();
        String holder = "h" + suffix();
        long holderId = data(createUser(sup, holder, List.of(inUse))).get("userId").asLong();
        mvc.perform(withToken(delete(API + "/roles/" + inUseId), sup)).andExpect(status().isConflict());
        mvc.perform(json(withToken(put(API + "/users/" + holderId + "/roles"), sup), Map.of("roles", List.of("VIEWER")))).andExpect(status().isOk());
        mvc.perform(withToken(delete(API + "/roles/" + inUseId), sup)).andExpect(status().isOk());
    }

    @Test
    void unknownRoleNameIsRejected() throws Exception {
        createUser(superToken(), "q" + suffix(), List.of("NOPE")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown role: NOPE"));
    }

    // ---------- legacy migration ----------

    @Test
    void preRbacRoleAssignmentsAreMigrated() throws Exception {
        String username = "legacy" + suffix();
        long userId = data(createUser(superToken(), username, List.of("VIEWER"))).get("userId").asLong();
        jdbc.execute("create table user_roles (user_id bigint not null, role varchar(20) not null)");
        jdbc.update("insert into user_roles (user_id, role) values (?, 'MANAGER')", userId);

        roleSeeder.run(null);

        mvc.perform(withToken(get(API + "/users/" + userId), superToken()))
                .andExpect(jsonPath("$.data.roles[0]").value("MANAGER"))
                .andExpect(jsonPath("$.data.roles[1]").value("VIEWER"));
        assertThat(jdbc.queryForObject("select count(*) from user_roles_legacy", Integer.class)).isEqualTo(1);
        jdbc.execute("drop table user_roles_legacy");
    }

    // ---------- helpers ----------

    /** Users join the bootstrap admin's organization (super admins must name it; org admins can't choose). */
    private ResultActions createUser(String token, String username, List<String> roles) throws Exception {
        return mvc.perform(json(withToken(post(API + "/users"), token),
                Map.of("username", username, "email", username + "@example.com", "password", PASSWORD, "roles", roles,
                        "organizationId", defaultOrganizationId())));
    }

    private long defaultOrganizationId() throws Exception {
        JsonNode orgs = data(mvc.perform(withToken(get(API + "/organizations"), superToken())));
        for (JsonNode o : orgs) {
            if ("Default organization".equals(o.get("name").asText())) {
                return o.get("organizationId").asLong();
            }
        }
        throw new AssertionError("Default organization missing");
    }

    private String superToken() throws Exception {
        return data(login("superadmin", "super123")).get("accessToken").asText();
    }

    private String adminToken() throws Exception {
        return data(login("admin", "AdminPass123")).get("accessToken").asText();
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(json(post(API + "/auth/login"), Map.of("username", username, "password", password)));
    }

    private JsonNode data(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("data");
    }

    private static JsonNode find(JsonNode roles, String name) {
        for (JsonNode r : roles) {
            if (name.equals(r.get("name").asText())) {
                return r;
            }
        }
        throw new AssertionError("role not found: " + name);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }
}
