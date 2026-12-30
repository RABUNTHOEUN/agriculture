package com.thoeun.agriculture.config;

import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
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
 * </ol>
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class RoleSeeder implements ApplicationRunner {

    private static final String DEFAULT_SUPER_PASSWORD = "super123";

    private final RoleRepository roleRepository;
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
        ensureRole(Role.ADMIN, "Full access to farm data, users and roles", PermissionCatalog.ALL, false);
        ensureRole(Role.MANAGER, "Create and edit farm data, no deleting", PermissionCatalog.farmData("read", "create", "update"), false);
        ensureRole(Role.VIEWER, "Read-only access to farm data", PermissionCatalog.farmData("read"), false);

        migrateLegacyRoles();
        seedSuperAdmin(superAdmin);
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
        authService.createUser(account.username(), email, account.password(), "Super", "Admin", Set.of(superAdmin));
        if (DEFAULT_SUPER_PASSWORD.equals(account.password())) {
            log.warn("Created super admin '{}' with the DEFAULT password. Sign in and change it, or set SUPERADMIN_PASSWORD.",
                    account.username());
        } else {
            log.info("Created super admin '{}'", account.username());
        }
    }
}
