package com.thoeun.agriculture.dto.user;

import com.thoeun.agriculture.models.User;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;
import java.util.List;

// Public view of a User: never exposes the password hash or lockout counters
@Data
@AllArgsConstructor
public class UserResponse {
    private Long userId;
    private String username;
    private String email;
    private String firstName;
    private String lastName;
    private List<String> roles;
    // Effective permissions (union of the roles), for the UI to show or hide actions
    private List<String> permissions;
    private boolean enabled;
    private boolean locked;
    private boolean twoFactorEnabled;
    private Long organizationId;
    private String organizationName;
    private Instant createdAt;
    private Instant lastLoginAt;

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getUserId(),
                user.getUsername(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getRoles().stream().map(r -> r.getName()).sorted().toList(),
                user.permissions().stream().sorted().toList(),
                user.isEnabled(),
                user.isLocked(),
                user.isTotpEnabled(),
                user.organizationId(),
                user.getOrganization() == null ? null : user.getOrganization().getName(),
                user.getCreatedAt(),
                user.getLastLoginAt());
    }
}
