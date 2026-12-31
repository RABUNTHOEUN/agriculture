package com.thoeun.agriculture.config;

import com.thoeun.agriculture.models.Organization;
import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.repository.OrganizationRepository;
import com.thoeun.agriculture.repository.RoleRepository;
import com.thoeun.agriculture.repository.UserRepository;
import com.thoeun.agriculture.security.AuthProperties;
import com.thoeun.agriculture.security.PermissionCatalog;
import com.thoeun.agriculture.services.auth.AuthService;
import com.thoeun.agriculture.validation.PasswordPolicyValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Runs first on every startup:
 * <ol>
 *   <li>creates the built-in roles if missing (SUPER_ADMIN is re-synced to every permission each time;
 *   the others keep whatever permissions an admin has given them)</li>
 *   <li>migrates pre-RBAC role assignments from the old {@code user_roles} table</li>
 *   <li>creates the platform super admin account if missing (never changes an existing one)</li>
 *   <li>moves users and data that predate organizations into a "Default organization"</li>
 * </ol>
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class RoleSeeder implements ApplicationRunner {

    private static final String DEFAULT_SUPER_PASSWORD = "super123";
    public static final String DEFAULT_ORGANIZATION = "Default organization";

    private final RoleRepository roleRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final AuthService authService;
    private final AuthProperties properties;
    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        Role superAdmin = ensureRole(Role.SUPER_ADMIN, "Platform owner: every permission, can't be edited", PermissionCatalog.ALL, true);
        // Always re-sync, so permissions added to the catalog later reach the super admin
        if (!superAdmin.getPermissions().equals(PermissionCatalog.ALL)) {
            superAdmin.setPermissions(new HashSet<>(PermissionCatalog.ALL));
            roleRepository.save(superAdmin);
        }
        ensureRole(Role.ADMIN, "Full access to the organization's data, users and roles", PermissionCatalog.organizationAdmin(), false);
        ensureRole(Role.MANAGER, "Create and edit farm data, no deleting", PermissionCatalog.farmData("read", "create", "update"), false);
        ensureRole(Role.VIEWER, "Read-only access to farm data", PermissionCatalog.farmData("read"), false);

        migrateLegacyRoles();
        seedSuperAdmin(superAdmin);
        migrateToOrganizations();
        // Built-in roles are never overwritten (admins may have edited them), so permissions for
        // features added later are granted once, through these one-time migrations
        grantOnce("2026-12-iot-permissions", Map.of(
                Role.ADMIN, PermissionCatalog.group("IoT", "read", "create", "update", "delete"),
                Role.MANAGER, PermissionCatalog.group("IoT", "read", "create", "update"),
                Role.VIEWER, PermissionCatalog.group("IoT", "read")));
        grantOnce("2027-01-audit-log-permission", Map.of(Role.ADMIN, Set.of("auditLogs:read")));
        grantForNewResources("2027-01-crop-cycles", "cropActivities", "harvests");
        grantForNewResources("2027-01-stock", "stockMovements", "warehouses", "suppliers", "purchases", "purchaseItems");
        grantForNewResources("2027-01-livestock-care", "vaccinations", "breedingRecords", "feedRecords", "productionRecords");
        grantForNewResources("2027-01-accounting", "invoices", "invoiceItems", "payments", "budgets", "customers");
        grantForNewResources("2027-01-analytics", "analytics");
        // Everyone may read the settings (currency, language) and documents; managers may upload
        grantOnce("2027-01-documents-settings", Map.of(
                Role.ADMIN, Set.of("documents:read", "documents:create", "documents:delete", "settings:read", "settings:update"),
                Role.MANAGER, Set.of("documents:read", "documents:create", "settings:read"),
                Role.VIEWER, Set.of("documents:read", "settings:read")));
        grantForNewResources("2027-01-marketplace", "products", "salesOrders", "orderItems", "complianceItems");
        grantForNewResources("2027-01-workforce", "equipment", "maintenance", "employees", "attendance", "workAssignments", "payrolls");
    }

    /** Farm-data resources added later: ADMIN everything, MANAGER all but delete, VIEWER read. */
    private void grantForNewResources(String migrationId, String... resources) {
        Set<String> admin = new HashSet<>();
        Set<String> manager = new HashSet<>();
        Set<String> viewer = new HashSet<>();
        for (String resource : resources) {
            for (String action : PermissionCatalog.actionsOf(resource)) {
                admin.add(resource + ":" + action);
                if (!action.equals("delete")) {
                    manager.add(resource + ":" + action);
                }
                if (action.equals("read")) {
                    viewer.add(resource + ":" + action);
                }
            }
        }
        grantOnce(migrationId, Map.of(Role.ADMIN, admin, Role.MANAGER, manager, Role.VIEWER, viewer));
    }

    private void grantOnce(String migrationId, Map<String, Set<String>> grants) {
        jdbc.execute("create table if not exists app_migrations (id varchar(100) primary key, applied_at timestamp not null)");
        Integer done = jdbc.queryForObject("select count(*) from app_migrations where id = ?", Integer.class, migrationId);
        if (done != null && done > 0) {
            return;
        }
        grants.forEach((roleName, permissions) -> roleRepository.findByName(roleName).ifPresent(role -> {
            role.getPermissions().addAll(permissions);
            roleRepository.save(role);
        }));
        jdbc.update("insert into app_migrations (id, applied_at) values (?, current_timestamp)", migrationId);
        log.info("Applied permission migration {}", migrationId);
    }

    /** Tables whose rows belong to an organization (the {@code @TenantId} entities). */
    private static final List<String> TENANT_TABLES = List.of("farm", "field", "crop", "soil", "irrigation", "livestock",
            "health_records", "inventory", "sales", "expenses", "revenue", "market_prices", "sustainability_practices",
            "certifications", "weather_data");

    /**
     * Data and users from before organizations existed have no owner. Put them in a
     * "Default organization" so they stay visible. Only touches rows without an
     * organization, so it's a no-op once done. Super admins stay organization-less.
     */
    private void migrateToOrganizations() {
        int orphanUsers = jdbc.queryForObject("""
                select count(*) from users u where u.organization_id is null and u.user_id not in (
                  select l.user_id from user_role_links l join roles r on r.role_id = l.role_id where r.name = ?)""",
                Integer.class, Role.SUPER_ADMIN);
        int orphanRows = 0;
        for (String table : TENANT_TABLES) {
            orphanRows += jdbc.queryForObject("select count(*) from " + table + " where organization_id is null or organization_id = 0", Integer.class);
        }
        if (orphanUsers == 0 && orphanRows == 0) {
            return;
        }
        Organization org = organizationRepository.findByName(DEFAULT_ORGANIZATION).orElseGet(() ->
                organizationRepository.save(Organization.builder()
                        .name(DEFAULT_ORGANIZATION)
                        .description("Data and users from before organizations were introduced")
                        .build()));
        jdbc.update("""
                update users set organization_id = ? where organization_id is null and user_id not in (
                  select l.user_id from user_role_links l join roles r on r.role_id = l.role_id where r.name = ?)""",
                org.getOrganizationId(), Role.SUPER_ADMIN);
        for (String table : TENANT_TABLES) {
            jdbc.update("update " + table + " set organization_id = ? where organization_id is null or organization_id = 0", org.getOrganizationId());
        }
        log.info("Moved {} users and {} records without an organization into '{}'", orphanUsers, orphanRows, DEFAULT_ORGANIZATION);
    }

    private Role ensureRole(String name, String description, Set<String> permissions, boolean locked) {
        return roleRepository.findByName(name).orElseGet(() -> {
            log.info("Creating built-in role {}", name);
            return roleRepository.save(Role.builder()
                    .name(name)
                    .description(description)
                    .system(true)
                    .locked(locked)
                    .permissions(new HashSet<>(permissions))
                    .build());
        });
    }

    /**
     * Before RBAC, roles were an enum stored in {@code user_roles(user_id, role)}. Copy those
     * assignments to the new join table once, then rename the old table (kept, not dropped).
     */
    private void migrateLegacyRoles() {
        List<Map<String, Object>> rows;
        try {
            rows = jdbc.queryForList("select user_id, role from user_roles");
        } catch (DataAccessException e) {
            return; // No legacy table: nothing to migrate
        }
        int migrated = 0;
        for (Map<String, Object> row : rows) {
            Long userId = ((Number) row.get("user_id")).longValue();
            String roleName = String.valueOf(row.get("role"));
            User user = userRepository.findById(userId).orElse(null);
            Role role = roleRepository.findByName(roleName).orElse(null);
            if (user != null && role != null && !user.hasRole(roleName)) {
                user.getRoles().add(role);
                userRepository.save(user);
                migrated++;
            }
        }
        jdbc.execute("alter table user_roles rename to user_roles_legacy");
        log.info("Migrated {} legacy role assignments; old table renamed to user_roles_legacy", migrated);
    }

    private void seedSuperAdmin(Role superAdmin) {
        AuthProperties.BootstrapAdmin account = properties.superAdmin();
        if (account == null || !StringUtils.hasText(account.username()) || !StringUtils.hasText(account.password())) {
            return;
        }
        if (userRepository.existsByUsername(account.username())) {
            return;
        }
        if (!new PasswordPolicyValidator().isValid(account.password(), null)) {
            throw new IllegalStateException("SUPERADMIN_PASSWORD must be 8-72 bytes and contain at least one letter and one digit");
        }
        String email = StringUtils.hasText(account.email()) ? account.email() : account.username() + "@localhost";
        // No organization: the super admin works across all of them
        authService.createUser(account.username(), email, account.password(), "Super", "Admin", Set.of(superAdmin), null);
        if (DEFAULT_SUPER_PASSWORD.equals(account.password())) {
            log.warn("Created super admin '{}' with the DEFAULT password. Sign in and change it, or set SUPERADMIN_PASSWORD.",
                    account.username());
        } else {
            log.info("Created super admin '{}'", account.username());
        }
    }
}
