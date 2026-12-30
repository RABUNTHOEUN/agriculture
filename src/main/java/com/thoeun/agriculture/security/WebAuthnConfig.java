package com.thoeun.agriculture.security;

import com.yubico.webauthn.RelyingParty;
import com.yubico.webauthn.data.RelyingPartyIdentity;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashSet;

@Configuration
public class WebAuthnConfig {

    /**
     * The browser checks the dashboard's origin against these settings, so passkeys only
     * work on WEBAUTHN_RP_ID (and subdomains) from the listed WEBAUTHN_ORIGINS.
     */
    @Bean
    public RelyingParty relyingParty(AuthProperties properties, JpaCredentialRepository credentialRepository) {
        AuthProperties.WebAuthn webauthn = properties.webauthn();
        return RelyingParty.builder()
                .identity(RelyingPartyIdentity.builder().id(webauthn.rpId()).name(webauthn.rpName()).build())
                .credentialRepository(credentialRepository)
                .origins(new HashSet<>(webauthn.origins()))
                .build();
    }
}
