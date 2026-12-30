package com.thoeun.agriculture.dto.user;

import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;
import java.util.Set;
import java.util.TreeSet;

// Public view of a User: never exposes the password hash or lockout counters
@Data
@AllArgsConstructor
public class UserResponse {
    private Long userId;
    private String username;
    private String email;
    private String firstName;
    private String lastName;
    private Set<Role> roles;
    private boolean enabled;
    private boolean locked;
    private Instant createdAt;
    private Instant lastLoginAt;

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getUserId(),
                user.getUsername(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                new TreeSet<>(user.getRoles()),
                user.isEnabled(),
                user.isLocked(),
                user.getCreatedAt(),
                user.getLastLoginAt());
    }
}
