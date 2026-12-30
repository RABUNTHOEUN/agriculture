package com.thoeun.agriculture.config;

import com.thoeun.agriculture.models.Organization;
import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.repository.OrganizationRepository;
import com.thoeun.agriculture.repository.RoleRepository;
import com.thoeun.agriculture.repository.UserRepository;
import com.thoeun.agriculture.security.AuthProperties;
import com.thoeun.agriculture.services.auth.AuthService;
import com.thoeun.agriculture.validation.PasswordPolicyValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Set;

/**
 * Optionally creates an ADMIN from ADMIN_USERNAME / ADMIN_EMAIL / ADMIN_PASSWORD when no
 * admin exists yet. The platform super admin is created separately by {@link RoleSeeder}.
 */
@Slf4j
// After RoleSeeder, which creates the roles
@Component
@Order(2)
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {

    private final AuthProperties properties;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final OrganizationRepository organizationRepository;
    private final AuthService authService;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRoles_Name(Role.ADMIN)) {
            return;
        }
        AuthProperties.BootstrapAdmin admin = properties.bootstrapAdmin();
        if (admin == null || !StringUtils.hasText(admin.username()) || !StringUtils.hasText(admin.password())) {
            // Optional now that the super admin is seeded; log quietly
            log.info("No ADMIN account. Sign in as the super admin, or set ADMIN_USERNAME/ADMIN_EMAIL/ADMIN_PASSWORD to create one.");
            return;
        }
        if (!new PasswordPolicyValidator().isValid(admin.password(), null)) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD must be 8-72 bytes and contain at least one letter and one digit");
        }
        String email = StringUtils.hasText(admin.email()) ? admin.email() : admin.username() + "@localhost";
        Role adminRole = roleRepository.findByName(Role.ADMIN).orElseThrow();
        Organization organization = organizationRepository.findByName(RoleSeeder.DEFAULT_ORGANIZATION).orElseGet(() ->
                organizationRepository.save(Organization.builder().name(RoleSeeder.DEFAULT_ORGANIZATION).build()));
        authService.createUser(admin.username(), email, admin.password(), null, null, Set.of(adminRole), organization);
        log.info("Created bootstrap ADMIN account '{}'", admin.username());
    }
}
