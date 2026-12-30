package com.thoeun.agriculture.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Bound from {@code app.auth.*} in application.yml.
 */
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        String jwtSecret,
        String issuer,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        boolean registrationEnabled,
        int maxFailedAttempts,
        Duration lockDuration,
        BootstrapAdmin bootstrapAdmin) {

    public record BootstrapAdmin(String username, String email, String password) {
    }
}
