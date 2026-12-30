package com.thoeun.agriculture.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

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
        String encryptionKey,
        Duration mfaTokenTtl,
        WebAuthn webauthn,
        BootstrapAdmin bootstrapAdmin,
        BootstrapAdmin superAdmin) {

    public record WebAuthn(String rpId, String rpName, List<String> origins) {
    }

    public record BootstrapAdmin(String username, String email, String password) {
    }
}
