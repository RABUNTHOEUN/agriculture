package com.thoeun.agriculture.models;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** A registered WebAuthn credential (passkey). Holds only the public key. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "passkey_credential", indexes = @Index(name = "idx_passkey_user", columnList = "user_id"))
public class PasskeyCredential {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long passkeyId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    // base64url credential ID chosen by the authenticator
    @Column(nullable = false, unique = true, length = 512)
    private String credentialId;

    // COSE-encoded public key
    @Column(nullable = false, length = 1024)
    private byte[] publicKeyCose;

    @Column(nullable = false)
    private long signatureCount;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    private Instant lastUsedAt;
}
