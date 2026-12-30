package com.thoeun.agriculture.config;

import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.repository.UserRepository;
import com.thoeun.agriculture.security.AuthProperties;
import com.thoeun.agriculture.services.auth.AuthService;
import com.thoeun.agriculture.validation.PasswordPolicyValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Set;

/**
 * Creates the first ADMIN from ADMIN_USERNAME / ADMIN_EMAIL / ADMIN_PASSWORD when no
 * admin exists yet. Self-registration only ever grants VIEWER, so this is the way in.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {

    private final AuthProperties properties;
    private final UserRepository userRepository;
    private final AuthService authService;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRolesContaining(Role.ADMIN)) {
            return;
        }
        AuthProperties.BootstrapAdmin admin = properties.bootstrapAdmin();
        if (admin == null || !StringUtils.hasText(admin.username()) || !StringUtils.hasText(admin.password())) {
            log.warn("No ADMIN account exists. Set ADMIN_USERNAME, ADMIN_EMAIL and ADMIN_PASSWORD and restart to create one.");
            return;
        }
        if (!new PasswordPolicyValidator().isValid(admin.password(), null)) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD must be 8-72 bytes and contain at least one letter and one digit");
        }
        String email = StringUtils.hasText(admin.email()) ? admin.email() : admin.username() + "@localhost";
        authService.createUser(admin.username(), email, admin.password(), null, null, Set.of(Role.ADMIN));
        log.info("Created bootstrap ADMIN account '{}'", admin.username());
    }
}
