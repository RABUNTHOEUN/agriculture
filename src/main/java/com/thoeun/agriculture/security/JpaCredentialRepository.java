package com.thoeun.agriculture.security;

import com.thoeun.agriculture.models.PasskeyCredential;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.repository.PasskeyCredentialRepository;
import com.thoeun.agriculture.repository.UserRepository;
import com.yubico.webauthn.CredentialRepository;
import com.yubico.webauthn.RegisteredCredential;
import com.yubico.webauthn.data.ByteArray;
import com.yubico.webauthn.data.PublicKeyCredentialDescriptor;
import com.yubico.webauthn.data.exception.Base64UrlException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Adapts the passkey tables to the lookups Yubico's RelyingParty needs. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JpaCredentialRepository implements CredentialRepository {

    private final UserRepository userRepository;
    private final PasskeyCredentialRepository passkeyRepository;

    @Override
    public Set<PublicKeyCredentialDescriptor> getCredentialIdsForUsername(String username) {
        return userRepository.findByUsername(username)
                .map(user -> passkeyRepository.findByUserOrderByCreatedAtAsc(user).stream()
                        .map(p -> PublicKeyCredentialDescriptor.builder().id(fromBase64Url(p.getCredentialId())).build())
                        .collect(Collectors.toSet()))
                .orElse(Set.of());
    }

    @Override
    public Optional<ByteArray> getUserHandleForUsername(String username) {
        return userRepository.findByUsername(username)
                .map(User::getWebauthnUserHandle)
                .map(JpaCredentialRepository::fromBase64Url);
    }

    @Override
    public Optional<String> getUsernameForUserHandle(ByteArray userHandle) {
        return userRepository.findByWebauthnUserHandle(userHandle.getBase64Url()).map(User::getUsername);
    }

    @Override
    public Optional<RegisteredCredential> lookup(ByteArray credentialId, ByteArray userHandle) {
        return passkeyRepository.findByCredentialId(credentialId.getBase64Url())
                .filter(p -> userHandle.getBase64Url().equals(p.getUser().getWebauthnUserHandle()))
                .map(JpaCredentialRepository::toRegistered);
    }

    @Override
    public Set<RegisteredCredential> lookupAll(ByteArray credentialId) {
        return passkeyRepository.findByCredentialId(credentialId.getBase64Url())
                .map(p -> Set.of(toRegistered(p)))
                .orElse(Set.of());
    }

    private static RegisteredCredential toRegistered(PasskeyCredential p) {
        return RegisteredCredential.builder()
                .credentialId(fromBase64Url(p.getCredentialId()))
                .userHandle(fromBase64Url(p.getUser().getWebauthnUserHandle()))
                .publicKeyCose(new ByteArray(p.getPublicKeyCose()))
                .signatureCount(p.getSignatureCount())
                .build();
    }

    static ByteArray fromBase64Url(String value) {
        try {
            return ByteArray.fromBase64Url(value);
        } catch (Base64UrlException e) {
            throw new IllegalStateException("Corrupt base64url value in passkey data", e);
        }
    }
}
