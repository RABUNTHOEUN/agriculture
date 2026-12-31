package com.thoeun.agriculture.services.auth;

import com.thoeun.agriculture.exceptions.InvalidTokenException;
import com.thoeun.agriculture.models.RefreshToken;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.repository.RefreshTokenRepository;
import com.thoeun.agriculture.security.AuthProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Opaque, single-use refresh tokens. Only a SHA-256 hash is stored, so a database
 * leak doesn't hand out usable tokens. Each refresh rotates the token; presenting an
 * already-rotated token is treated as theft and revokes every session of that user.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthProperties properties;

    /** Creates and stores a new refresh token, returning the raw value for the client. */
    @Transactional
    public String issue(User user) {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokenRepository.save(RefreshToken.builder()
                .tokenHash(hash(raw))
                .user(user)
                .expiresAt(Instant.now().plus(properties.refreshTokenTtl()))
                .build());
        return raw;
    }

    /**
     * Revokes the presented token and returns its user, or fails if the token is
     * unknown, expired or already used. Reuse revokes all of the user's tokens,
     * which must survive the exception, hence noRollbackFor.
     */
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public User consume(String raw) {
        RefreshToken token = refreshTokenRepository.findByTokenHash(hash(raw))
                .orElseThrow(() -> new InvalidTokenException("Invalid refresh token"));
        User user = token.getUser();
        if (token.getRevokedAt() != null) {
            log.warn("Refresh token reuse detected for userId={}; revoking all sessions", user.getUserId());
            revokeAll(user);
            throw new InvalidTokenException("Refresh token has already been used; please log in again");
        }
        if (!token.isActive()) {
            throw new InvalidTokenException("Refresh token expired");
        }
        token.setRevokedAt(Instant.now());
        return user;
    }

    /** Revokes a single token if it exists; unknown tokens are ignored so logout is idempotent. */
    @Transactional
    /** Revokes the token if it's still active, and returns its account (for the audit log). */
    public Optional<User> revoke(String raw) {
        Optional<RefreshToken> token = refreshTokenRepository.findByTokenHash(hash(raw)).filter(t -> t.getRevokedAt() == null);
        token.ifPresent(t -> t.setRevokedAt(Instant.now()));
        return token.map(RefreshToken::getUser);
    }

    @Transactional
    public void revokeAll(User user) {
        refreshTokenRepository.revokeAllForUser(user, Instant.now());
    }

    @Transactional
    public void deleteAll(User user) {
        refreshTokenRepository.deleteAllForUser(user);
    }

    // Purge tokens that expired more than a day ago, daily at 03:00
    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void purgeExpired() {
        int deleted = refreshTokenRepository.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(1)));
        if (deleted > 0) {
            log.info("Purged {} expired refresh tokens", deleted);
        }
    }

    private static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
