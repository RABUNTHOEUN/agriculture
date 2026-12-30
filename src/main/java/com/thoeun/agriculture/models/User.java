package com.thoeun.agriculture.models;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
// "user" is a reserved word in MySQL
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long userId;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    // BCrypt hash, never the raw password
    @Column(nullable = false, length = 100)
    private String password;

    @Column(length = 50)
    private String firstName;

    @Column(length = 50)
    private String lastName;

    // Null only for platform super admins, who work across organizations
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "organization_id")
    private Organization organization;

    // "user_role_links", not "user_roles": that name holds the pre-RBAC enum table, migrated by RoleSeeder
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_role_links",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    @Builder.Default
    private Set<Role> roles = new HashSet<>();

    @Column(nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(nullable = false)
    @Builder.Default
    private int failedLoginAttempts = 0;

    private Instant lockedUntil;

    // Embedded in every access token; bumping it (password change, logout-all, disable)
    // invalidates all access tokens issued before
    @Column(nullable = false)
    @Builder.Default
    private int tokenVersion = 0;

    // AES-GCM encrypted authenticator-app secret; set by 2FA setup, active once totpEnabled
    @Column(length = 255)
    private String totpSecret;

    @Column(nullable = false)
    @Builder.Default
    private boolean totpEnabled = false;

    // Last accepted TOTP time step, so the same code can't be used twice
    @Column(nullable = false)
    @Builder.Default
    private long totpLastStep = 0;

    // Random, non-identifying WebAuthn user handle (base64url), created with the first passkey
    @Column(length = 100, unique = true)
    private String webauthnUserHandle;

    private Instant lastLoginAt;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    /** Enabled, and (unless a super admin) in an active organization. */
    public boolean canSignIn() {
        return enabled && (organization == null || organization.isActive());
    }

    public Long organizationId() {
        return organization == null ? null : organization.getOrganizationId();
    }

    public boolean hasRole(String name) {
        return roles.stream().anyMatch(r -> r.getName().equals(name));
    }

    /** Union of all role permissions. */
    public Set<String> permissions() {
        Set<String> all = new HashSet<>();
        roles.forEach(r -> all.addAll(r.getPermissions()));
        return all;
    }

    public boolean isLocked() {
        return lockedUntil != null && lockedUntil.isAfter(Instant.now());
    }
}
