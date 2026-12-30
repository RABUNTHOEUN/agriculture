package com.thoeun.agriculture.security;

import com.thoeun.agriculture.models.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Issues and verifies short-lived HS256 access tokens. Refresh tokens are opaque
 * values handled by {@link com.thoeun.agriculture.services.auth.RefreshTokenService}.
 */
@Slf4j
@Component
public class JwtTokenProvider {

    public static final String CLAIM_TYPE = "type";
    public static final String CLAIM_VERSION = "ver";
    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_MFA = "mfa";
    private static final int MIN_KEY_BYTES = 32;

    private final SecretKey signingKey;
    private final AuthProperties properties;

    public JwtTokenProvider(AuthProperties properties) {
        this.properties = properties;
        this.signingKey = buildKey(properties.jwtSecret());
    }

    private static SecretKey buildKey(String secret) {
        if (!StringUtils.hasText(secret)) {
            log.warn("JWT_SECRET is not set: using a random signing key. Tokens will not survive a restart. "
                    + "Set JWT_SECRET (openssl rand -base64 32) outside local development.");
            byte[] random = new byte[MIN_KEY_BYTES];
            new SecureRandom().nextBytes(random);
            return Keys.hmacShaKeyFor(random);
        }
        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(secret.trim());
        } catch (RuntimeException e) {
            throw new IllegalStateException("JWT_SECRET must be base64-encoded", e);
        }
        if (keyBytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 256 bits (32 bytes)");
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .subject(String.valueOf(user.getUserId()))
                .claim("username", user.getUsername())
                .claim("roles", user.getRoles().stream().map(r -> r.getName()).sorted().toList())
                .claim(CLAIM_TYPE, TYPE_ACCESS)
                .claim(CLAIM_VERSION, user.getTokenVersion())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.accessTokenTtl())))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Short-lived ticket proving the password step succeeded; only exchangeable,
     * together with a valid 2FA code, for real tokens at /auth/2fa/verify.
     */
    public String generateMfaToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .subject(String.valueOf(user.getUserId()))
                .claim(CLAIM_TYPE, TYPE_MFA)
                .claim(CLAIM_VERSION, user.getTokenVersion())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.mfaTokenTtl())))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Verifies signature, expiry, issuer and token type.
     *
     * @throws JwtException if the token is not a valid access token
     */
    public Claims parseAccessToken(String token) {
        return parse(token, TYPE_ACCESS);
    }

    /** @throws JwtException if the token is not a valid, unexpired 2FA ticket */
    public Claims parseMfaToken(String token) {
        return parse(token, TYPE_MFA);
    }

    private Claims parse(String token, String expectedType) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(properties.issuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        if (!expectedType.equals(claims.get(CLAIM_TYPE, String.class))) {
            throw new JwtException("Wrong token type");
        }
        return claims;
    }

    public long getAccessTokenTtlSeconds() {
        return properties.accessTokenTtl().toSeconds();
    }
}
