package com.thoeun.agriculture.models;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

/**
 * A named set of permissions (see {@link com.thoeun.agriculture.security.PermissionCatalog}).
 * Users get the union of their roles' permissions.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "roles")
public class Role {

    public static final String SUPER_ADMIN = "SUPER_ADMIN";
    public static final String ADMIN = "ADMIN";
    public static final String MANAGER = "MANAGER";
    public static final String VIEWER = "VIEWER";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long roleId;

    @Column(nullable = false, unique = true, length = 50)
    private String name;

    @Column(length = 255)
    private String description;

    // Built-in role: can't be renamed or deleted (ADMIN, MANAGER, VIEWER, SUPER_ADMIN).
    // Column isn't "system": that's a reserved word in MySQL 8.
    @Column(name = "built_in", nullable = false)
    @Builder.Default
    private boolean system = false;

    // Permissions can't be edited either (SUPER_ADMIN, which always has everything)
    @Column(nullable = false)
    @Builder.Default
    private boolean locked = false;

    // Null for built-in and platform-wide roles; set for an organization's custom roles
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "role_permissions", joinColumns = @JoinColumn(name = "role_id"))
    @Column(name = "permission", nullable = false, length = 64)
    @Builder.Default
    private Set<String> permissions = new HashSet<>();

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
