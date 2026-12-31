package com.thoeun.agriculture.services.auth;

import com.thoeun.agriculture.audit.AuditAction;
import com.thoeun.agriculture.audit.AuditService;
import com.thoeun.agriculture.dto.auth.AuthResponse;
import com.thoeun.agriculture.dto.auth.TwoFactorSetupResponse;
import com.thoeun.agriculture.dto.auth.TwoFactorStatusResponse;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.InvalidTokenException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.RecoveryCode;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.repository.RecoveryCodeRepository;
import com.thoeun.agriculture.repository.UserRepository;
import com.thoeun.agriculture.security.JwtTokenProvider;
import com.thoeun.agriculture.security.SecretCipher;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Authenticator-app two-factor authentication: setup (QR), confirmation, recovery
 * codes, the second login step, and turning it off.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TwoFactorService {

    private static final int RECOVERY_CODE_COUNT = 10;
    // No 0/o/1/l/i, so codes are easy to read back from paper
    private static final String RECOVERY_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RecoveryCodeRepository recoveryCodeRepository;
    private final TotpService totpService;
    private final SecretCipher secretCipher;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuthService authService;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public TwoFactorStatusResponse status(Long userId) {
        User user = getUser(userId);
        long remaining = user.isTotpEnabled() ? recoveryCodeRepository.countByUserAndUsedAtIsNull(user) : 0;
        return new TwoFactorStatusResponse(user.isTotpEnabled(), remaining);
    }

    /** Starts (or restarts) setup. 2FA stays off until {@link #enable} confirms a code. */
    @Transactional
    public TwoFactorSetupResponse setup(Long userId) {
        User user = getUser(userId);
        if (user.isTotpEnabled()) {
            throw new BadRequestException("Two-factor authentication is already on");
        }
        String secret = totpService.generateSecret();
        user.setTotpSecret(secretCipher.encrypt(secret));
        user.setTotpLastStep(0);
        userRepository.save(user);
        return new TwoFactorSetupResponse(secret, totpService.otpauthUri(user.getUsername(), secret));
    }

    /** Confirms the app is set up correctly, turns 2FA on, and returns the recovery codes (shown once). */
    @Transactional
    public List<String> enable(Long userId, String code) {
        User user = getUser(userId);
        if (user.isTotpEnabled()) {
            throw new BadRequestException("Two-factor authentication is already on");
        }
        if (user.getTotpSecret() == null) {
            throw new BadRequestException("Start setup first");
        }
        if (!acceptTotp(user, code)) {
            throw new BadRequestException("That code isn't valid. Check the time on your phone and try again.");
        }
        user.setTotpEnabled(true);
        userRepository.save(user);
        log.info("2FA enabled userId={}", user.getUserId());
        auditService.userEvent(user, AuditAction.TWO_FACTOR_ENABLED, null);
        return replaceRecoveryCodes(user);
    }

    @Transactional
    public void disable(Long userId, String password, String code) {
        User user = getUser(userId);
        if (!user.isTotpEnabled()) {
            throw new BadRequestException("Two-factor authentication is not on");
        }
        if (!authService.passwordMatches(password, user.getPassword())) {
            throw new BadRequestException("Password is incorrect");
        }
        if (!acceptCode(user, code)) {
            throw new BadRequestException("Invalid code");
        }
        clear(user);
        log.info("2FA disabled userId={}", user.getUserId());
        auditService.userEvent(user, AuditAction.TWO_FACTOR_DISABLED, null);
    }

    @Transactional
    public List<String> regenerateRecoveryCodes(Long userId, String code) {
        User user = getUser(userId);
        if (!user.isTotpEnabled()) {
            throw new BadRequestException("Two-factor authentication is not on");
        }
        if (!acceptTotp(user, code)) {
            throw new BadRequestException("Invalid code");
        }
        auditService.userEvent(user, AuditAction.RECOVERY_CODES_REGENERATED, null);
        return replaceRecoveryCodes(user);
    }

    /**
     * Second login step: exchanges the ticket from /auth/login plus an authenticator or
     * recovery code for real tokens. Wrong codes count toward the account lockout.
     */
    @Transactional(noRollbackFor = {AuthenticationException.class, InvalidTokenException.class})
    public AuthResponse verifyLogin(String mfaToken, String code) {
        User user;
        try {
            Claims claims = jwtTokenProvider.parseMfaToken(mfaToken);
            user = userRepository.findById(Long.valueOf(claims.getSubject()))
                    .orElseThrow(() -> new InvalidTokenException("Sign-in expired"));
            Integer version = claims.get(JwtTokenProvider.CLAIM_VERSION, Integer.class);
            if (version == null || version != user.getTokenVersion()) {
                throw new InvalidTokenException("Sign-in expired");
            }
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidTokenException("Sign-in expired. Please enter your password again.");
        }
        if (user.isLocked()) {
            throw new LockedException("Account is temporarily locked after too many failed attempts. Try again later.");
        }
        if (!user.canSignIn()) {
            throw new DisabledException(user.isEnabled() ? "Your organization is disabled" : "Account is disabled");
        }
        if (!user.isTotpEnabled()) {
            throw new InvalidTokenException("Sign-in expired. Please enter your password again.");
        }
        if (!acceptCode(user, code)) {
            authService.recordFailedAttempt(user, "wrong 2FA code");
            throw new BadCredentialsException("Invalid code");
        }
        return authService.completeLogin(user, "password + 2FA");
    }

    /** Admin escape hatch for users who lost their phone and recovery codes. */
    @Transactional
    public void reset(User user) {
        clear(user);
        log.info("2FA reset by admin for userId={}", user.getUserId());
    }

    private void clear(User user) {
        user.setTotpEnabled(false);
        user.setTotpSecret(null);
        user.setTotpLastStep(0);
        userRepository.save(user);
        recoveryCodeRepository.deleteAllForUser(user);
    }

    /** An authenticator code (6 digits) or an unused recovery code. */
    private boolean acceptCode(User user, String code) {
        String normalized = normalize(code);
        if (normalized.matches("\\d{6}")) {
            return acceptTotp(user, normalized);
        }
        return recoveryCodeRepository.findByUserAndCodeHashAndUsedAtIsNull(user, hash(normalized))
                .map(rc -> {
                    rc.setUsedAt(Instant.now());
                    log.info("Recovery code used userId={}", user.getUserId());
                    return true;
                })
                .orElse(false);
    }

    private boolean acceptTotp(User user, String code) {
        String secret = secretCipher.decrypt(user.getTotpSecret());
        long step = totpService.verify(secret, normalize(code), user.getTotpLastStep());
        if (step < 0) {
            return false;
        }
        user.setTotpLastStep(step);
        userRepository.save(user);
        return true;
    }

    private List<String> replaceRecoveryCodes(User user) {
        recoveryCodeRepository.deleteAllForUser(user);
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < RECOVERY_CODE_COUNT; i++) {
            String code = randomCode();
            codes.add(code.substring(0, 5) + "-" + code.substring(5));
            recoveryCodeRepository.save(RecoveryCode.builder().user(user).codeHash(hash(code)).build());
        }
        return codes;
    }

    private static String randomCode() {
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            sb.append(RECOVERY_ALPHABET.charAt(RANDOM.nextInt(RECOVERY_ALPHABET.length())));
        }
        return sb.toString();
    }

    // Users type codes with spaces, dashes or caps
    private static String normalize(String code) {
        return code == null ? "" : code.replaceAll("[\\s-]", "").toLowerCase(Locale.ROOT);
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
