package com.thoeun.agriculture.services.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.thoeun.agriculture.audit.AuditAction;
import com.thoeun.agriculture.audit.AuditService;
import com.thoeun.agriculture.dto.auth.AuthResponse;
import com.thoeun.agriculture.dto.auth.PasskeyOptionsResponse;
import com.thoeun.agriculture.dto.auth.PasskeyResponse;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.PasskeyCredential;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.repository.PasskeyCredentialRepository;
import com.thoeun.agriculture.repository.UserRepository;
import com.yubico.webauthn.AssertionRequest;
import com.yubico.webauthn.AssertionResult;
import com.yubico.webauthn.FinishAssertionOptions;
import com.yubico.webauthn.FinishRegistrationOptions;
import com.yubico.webauthn.RegistrationResult;
import com.yubico.webauthn.RelyingParty;
import com.yubico.webauthn.StartAssertionOptions;
import com.yubico.webauthn.StartRegistrationOptions;
import com.yubico.webauthn.data.AuthenticatorSelectionCriteria;
import com.yubico.webauthn.data.ByteArray;
import com.yubico.webauthn.data.PublicKeyCredential;
import com.yubico.webauthn.data.PublicKeyCredentialCreationOptions;
import com.yubico.webauthn.data.ResidentKeyRequirement;
import com.yubico.webauthn.data.UserIdentity;
import com.yubico.webauthn.data.UserVerificationRequirement;
import com.yubico.webauthn.exception.AssertionFailedException;
import com.yubico.webauthn.exception.RegistrationFailedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Passkeys (WebAuthn). Registration requires a signed-in user; sign-in is
 * usernameless (discoverable credentials) and, because user verification is
 * required, counts as a complete login without a separate 2FA code.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasskeyService {

    private static final long TIMEOUT_MS = 120_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RelyingParty relyingParty;
    private final WebAuthnCeremonyStore ceremonies;
    private final PasskeyCredentialRepository passkeyRepository;
    private final UserRepository userRepository;
    private final AuthService authService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<PasskeyResponse> list(Long userId) {
        return passkeyRepository.findByUserOrderByCreatedAtAsc(getUser(userId)).stream().map(PasskeyResponse::from).toList();
    }

    @Transactional
    public PasskeyOptionsResponse registrationOptions(Long userId) {
        User user = getUser(userId);
        if (user.getWebauthnUserHandle() == null) {
            // Random handle, never the DB ID or username: authenticators store it
            byte[] handle = new byte[32];
            RANDOM.nextBytes(handle);
            user.setWebauthnUserHandle(new ByteArray(handle).getBase64Url());
            userRepository.save(user);
        }
        String displayName = StringUtils.hasText(user.getFirstName())
                ? (user.getFirstName() + " " + (user.getLastName() == null ? "" : user.getLastName())).trim()
                : user.getUsername();

        PublicKeyCredentialCreationOptions options = relyingParty.startRegistration(StartRegistrationOptions.builder()
                .user(UserIdentity.builder()
                        .name(user.getUsername())
                        .displayName(displayName)
                        .id(fromBase64Url(user.getWebauthnUserHandle()))
                        .build())
                .authenticatorSelection(AuthenticatorSelectionCriteria.builder()
                        // Discoverable, so sign-in works without typing a username
                        .residentKey(ResidentKeyRequirement.REQUIRED)
                        .userVerification(UserVerificationRequirement.REQUIRED)
                        .build())
                .timeout(TIMEOUT_MS)
                .build());
        String requestId = ceremonies.put(options, userId);
        return new PasskeyOptionsResponse(requestId, publicKeyJson(() -> options.toCredentialsCreateJson()));
    }

    @Transactional
    public PasskeyResponse finishRegistration(Long userId, String requestId, JsonNode credential, String name) {
        User user = getUser(userId);
        PublicKeyCredentialCreationOptions request = ceremonies.take(requestId, PublicKeyCredentialCreationOptions.class, userId)
                .orElseThrow(() -> new BadRequestException("Passkey setup timed out. Please try again."));
        RegistrationResult result;
        try {
            result = relyingParty.finishRegistration(FinishRegistrationOptions.builder()
                    .request(request)
                    .response(PublicKeyCredential.parseRegistrationResponseJson(credential.toString()))
                    .build());
        } catch (RegistrationFailedException | IOException e) {
            log.warn("Passkey registration failed for userId={}: {}", userId, e.getMessage());
            throw new BadRequestException("This passkey couldn't be verified");
        }

        String credentialId = result.getKeyId().getId().getBase64Url();
        if (passkeyRepository.findByCredentialId(credentialId).isPresent()) {
            throw new AlreadyExistsException("This passkey is already registered");
        }
        PasskeyCredential saved = passkeyRepository.save(PasskeyCredential.builder()
                .user(user)
                .credentialId(credentialId)
                .publicKeyCose(result.getPublicKeyCose().getBytes())
                .signatureCount(result.getSignatureCount())
                .name(cleanName(name))
                .build());
        log.info("Passkey registered userId={} passkeyId={}", userId, saved.getPasskeyId());
        auditService.userEvent(user, AuditAction.PASSKEY_ADDED, Map.of("name", saved.getName()));
        return PasskeyResponse.from(saved);
    }

    @Transactional
    public PasskeyResponse rename(Long userId, Long passkeyId, String name) {
        PasskeyCredential passkey = getPasskey(userId, passkeyId);
        passkey.setName(cleanName(name));
        return PasskeyResponse.from(passkeyRepository.save(passkey));
    }

    @Transactional
    public void delete(Long userId, Long passkeyId) {
        PasskeyCredential passkey = getPasskey(userId, passkeyId);
        passkeyRepository.delete(passkey);
        auditService.userEvent(passkey.getUser(), AuditAction.PASSKEY_REMOVED, Map.of("name", passkey.getName()));
        log.info("Passkey deleted userId={} passkeyId={}", userId, passkeyId);
    }

    public PasskeyOptionsResponse loginOptions() {
        AssertionRequest request = relyingParty.startAssertion(StartAssertionOptions.builder()
                .userVerification(UserVerificationRequirement.REQUIRED)
                .timeout(TIMEOUT_MS)
                .build());
        String requestId = ceremonies.put(request, null);
        return new PasskeyOptionsResponse(requestId, publicKeyJson(() -> request.toCredentialsGetJson()));
    }

    @Transactional
    public AuthResponse finishLogin(String requestId, JsonNode credential) {
        AssertionRequest request = ceremonies.take(requestId, AssertionRequest.class, null)
                .orElseThrow(() -> new BadCredentialsException("Passkey sign-in timed out. Please try again."));
        AssertionResult result;
        try {
            result = relyingParty.finishAssertion(FinishAssertionOptions.builder()
                    .request(request)
                    .response(PublicKeyCredential.parseAssertionResponseJson(credential.toString()))
                    .build());
        } catch (AssertionFailedException | IOException e) {
            log.warn("Passkey sign-in failed: {}", e.getMessage());
            throw new BadCredentialsException("Passkey sign-in failed");
        }
        if (!result.isSuccess() || !result.isUserVerified()) {
            throw new BadCredentialsException("Passkey sign-in failed");
        }

        PasskeyCredential passkey = passkeyRepository.findByCredentialId(result.getCredentialId().getBase64Url())
                .orElseThrow(() -> new BadCredentialsException("Passkey sign-in failed"));
        User user = passkey.getUser();
        if (user.isLocked()) {
            throw new LockedException("Account is temporarily locked after too many failed attempts. Try again later.");
        }
        if (!user.canSignIn()) {
            throw new DisabledException(user.isEnabled() ? "Your organization is disabled" : "Account is disabled");
        }
        passkey.setSignatureCount(result.getSignatureCount());
        passkey.setLastUsedAt(Instant.now());
        return authService.completeLogin(user, "passkey");
    }

    /** Deleted with the user or by an admin reset. */
    @Transactional
    public void deleteAll(User user) {
        passkeyRepository.deleteAllForUser(user);
    }

    private interface JsonSupplier {
        String get() throws IOException;
    }

    // Yubico wraps options as {"publicKey": {...}}; the browser library wants the inner object
    private JsonNode publicKeyJson(JsonSupplier json) {
        try {
            return objectMapper.readTree(json.get()).get("publicKey");
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't serialize WebAuthn options", e);
        }
    }

    private static String cleanName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            return "Passkey";
        }
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }

    private PasskeyCredential getPasskey(Long userId, Long passkeyId) {
        return passkeyRepository.findByPasskeyIdAndUser(passkeyId, getUser(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Passkey not found"));
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private static ByteArray fromBase64Url(String value) {
        try {
            return ByteArray.fromBase64Url(value);
        } catch (com.yubico.webauthn.data.exception.Base64UrlException e) {
            throw new IllegalStateException(e);
        }
    }
}
