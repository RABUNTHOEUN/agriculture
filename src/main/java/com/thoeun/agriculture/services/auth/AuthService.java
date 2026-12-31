package com.thoeun.agriculture.services.auth;

import com.thoeun.agriculture.audit.AuditAction;
import com.thoeun.agriculture.audit.AuditService;
import com.thoeun.agriculture.dto.auth.AuthResponse;
import com.thoeun.agriculture.dto.auth.ChangePasswordRequest;
import com.thoeun.agriculture.dto.auth.LoginRequest;
import com.thoeun.agriculture.dto.auth.LoginResult;
import com.thoeun.agriculture.dto.auth.MfaChallengeResponse;
import com.thoeun.agriculture.dto.auth.RegisterRequest;
import com.thoeun.agriculture.dto.user.UserResponse;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.InvalidTokenException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.Organization;
import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.repository.OrganizationRepository;
import com.thoeun.agriculture.repository.RoleRepository;
import com.thoeun.agriculture.repository.UserRepository;
import com.thoeun.agriculture.security.AuthProperties;
import com.thoeun.agriculture.security.JwtTokenProvider;
import com.thoeun.agriculture.validation.PasswordPolicyValidator;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService implements IAuthService {

    private static final String INVALID_CREDENTIALS = "Invalid username or password";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final AuthProperties properties;
    private final AuditService auditService;

    /** Not final, so it is excluded from the Lombok constructor. */
    private String dummyHash;

    @PostConstruct
    void initDummyHash() {
        this.dummyHash = passwordEncoder.encode("timing-equalizer-1");
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (!properties.registrationEnabled()) {
            throw new AccessDeniedException("Self-registration is disabled");
        }
        // Signing up creates a new organization, with the new user as its ADMIN
        String orgName = request.getOrganizationName() == null || request.getOrganizationName().isBlank()
                ? request.getUsername().trim() + "'s farm"
                : request.getOrganizationName().trim();
        if (organizationRepository.existsByName(orgName)) {
            throw new AlreadyExistsException("An organization named \"" + orgName + "\" already exists");
        }
        Organization organization = organizationRepository.save(Organization.builder().name(orgName).build());
        User user = createUser(request.getUsername(), request.getEmail(), request.getPassword(),
                request.getFirstName(), request.getLastName(),
                roleRepository.findByName(Role.ADMIN).map(Set::of).orElse(Set.of()), organization);
        log.info("Registered userId={}", user.getUserId());
        auditService.userEvent(user, AuditAction.SIGN_UP, Map.of("organization", orgName));
        return issueTokens(user);
    }

    /**
     * Shared with the admin user service. Uniqueness is checked up front for a clear
     * message, and again by the database constraint for concurrent requests.
     */
    @Transactional
    public User createUser(String username, String email, String rawPassword,
                           String firstName, String lastName, Set<Role> roles, Organization organization) {
        String cleanUsername = username.trim();
        String cleanEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByUsername(cleanUsername)) {
            throw new AlreadyExistsException("Username is already taken");
        }
        if (userRepository.existsByEmailIgnoreCase(cleanEmail)) {
            throw new AlreadyExistsException("Email is already registered");
        }
        try {
            return userRepository.saveAndFlush(User.builder()
                    .username(cleanUsername)
                    .email(cleanEmail)
                    .password(passwordEncoder.encode(rawPassword))
                    .firstName(trimToNull(firstName))
                    .lastName(trimToNull(lastName))
                    .roles(new HashSet<>(roles))
                    .organization(organization)
                    .build());
        } catch (DataIntegrityViolationException e) {
            throw new AlreadyExistsException("An account with this username or email already exists");
        }
    }

    // Failed-attempt counters must be saved even though the login throws
    @Override
    @Transactional(noRollbackFor = AuthenticationException.class)
    public LoginResult login(LoginRequest request) {
        String identifier = request.getUsername().trim();
        Optional<User> found = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmailIgnoreCase(identifier));

        if (found.isEmpty()) {
            // Same BCrypt cost as a real check, so response time doesn't reveal which usernames exist
            passwordMatches(request.getPassword(), dummyHash);
            auditService.unknownLogin(identifier);
            throw new BadCredentialsException(INVALID_CREDENTIALS);
        }

        User user = found.get();
        if (user.isLocked()) {
            auditService.userEvent(user, AuditAction.LOGIN_FAILED, Map.of("reason", "account locked"));
            throw new LockedException("Account is temporarily locked after too many failed attempts. Try again later.");
        }
        if (!passwordMatches(request.getPassword(), user.getPassword())) {
            recordFailedAttempt(user, "wrong password");
            throw new BadCredentialsException(INVALID_CREDENTIALS);
        }
        // Checked only after the password, so status isn't revealed to someone guessing
        if (!user.canSignIn()) {
            auditService.userEvent(user, AuditAction.LOGIN_FAILED, Map.of("reason", user.isEnabled() ? "organization disabled" : "account disabled"));
            throw new DisabledException(user.isEnabled() ? "Your organization is disabled" : "Account is disabled");
        }

        if (user.isTotpEnabled()) {
            // Failed attempts are deliberately not reset here: otherwise re-entering the
            // password would grant a fresh batch of 2FA code guesses
            return new MfaChallengeResponse(true, jwtTokenProvider.generateMfaToken(user), List.of("totp", "recovery"));
        }
        return completeLogin(user, "password");
    }

    /** Final step of every successful sign-in (password, password + 2FA, or passkey). */
    @Transactional
    public AuthResponse completeLogin(User user, String method) {
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(Instant.now());
        log.info("Login success userId={}", user.getUserId());
        auditService.userEvent(user, AuditAction.LOGIN, Map.of("method", method));
        return issueTokens(user);
    }

    public void recordFailedAttempt(User user, String reason) {
        auditService.userEvent(user, AuditAction.LOGIN_FAILED, Map.of("reason", reason));
        int attempts = user.getFailedLoginAttempts() + 1;
        if (attempts >= properties.maxFailedAttempts()) {
            user.setLockedUntil(Instant.now().plus(properties.lockDuration()));
            user.setFailedLoginAttempts(0);
            log.warn("Locked userId={} after {} failed login attempts", user.getUserId(), attempts);
            auditService.userEvent(user, AuditAction.ACCOUNT_LOCKED, Map.of("failedAttempts", attempts));
        } else {
            user.setFailedLoginAttempts(attempts);
        }
        userRepository.save(user);
    }

    @Override
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public AuthResponse refresh(String refreshToken) {
        User user = refreshTokenService.consume(refreshToken);
        if (!user.canSignIn() || user.isLocked()) {
            refreshTokenService.revokeAll(user);
            throw new InvalidTokenException("Account is disabled or locked");
        }
        return issueTokens(user);
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken).ifPresent(user -> auditService.userEvent(user, AuditAction.LOGOUT, null));
    }

    @Override
    @Transactional
    public void logoutAll(Long userId) {
        User user = getUser(userId);
        invalidateAllSessions(user);
        auditService.userEvent(user, AuditAction.LOGOUT_ALL, null);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(Long userId) {
        return UserResponse.from(getUser(userId));
    }

    @Override
    @Transactional
    public AuthResponse changePassword(Long userId, ChangePasswordRequest request) {
        User user = getUser(userId);
        if (!passwordMatches(request.getCurrentPassword(), user.getPassword())) {
            // 400 rather than 401, so clients don't mistake it for an expired session
            throw new BadRequestException("Current password is incorrect");
        }
        if (request.getCurrentPassword().equals(request.getNewPassword())) {
            throw new BadRequestException("New password must be different from the current password");
        }
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        invalidateAllSessions(user);
        log.info("Password changed userId={}", user.getUserId());
        auditService.userEvent(user, AuditAction.PASSWORD_CHANGED, null);
        // Keep the caller signed in with fresh tokens
        return issueTokens(user);
    }

    /** Kills every refresh token and every outstanding access token of the user. */
    @Transactional
    public void invalidateAllSessions(User user) {
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        refreshTokenService.revokeAll(user);
    }

    private AuthResponse issueTokens(User user) {
        return new AuthResponse(
                jwtTokenProvider.generateAccessToken(user),
                refreshTokenService.issue(user),
                "Bearer",
                jwtTokenProvider.getAccessTokenTtlSeconds(),
                UserResponse.from(user));
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    // BCrypt only looks at 72 bytes and the encoder rejects longer input, so treat it as a mismatch
    public boolean passwordMatches(String raw, String hash) {
        if (raw.getBytes(StandardCharsets.UTF_8).length > PasswordPolicyValidator.MAX_BYTES) {
            passwordEncoder.matches("x", dummyHash);
            return false;
        }
        return passwordEncoder.matches(raw, hash);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
