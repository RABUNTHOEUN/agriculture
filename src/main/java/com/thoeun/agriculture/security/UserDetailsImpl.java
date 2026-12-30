package com.thoeun.agriculture.security;

import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/**
 * The authenticated principal. Available in controllers via
 * {@code @AuthenticationPrincipal UserDetailsImpl}.
 */
@Getter
@AllArgsConstructor
public class UserDetailsImpl implements UserDetails {

    private final Long id;
    private final String username;
    private final String password;
    private final boolean enabled;
    private final boolean locked;
    private final int tokenVersion;
    // Null for super admins (no fixed organization)
    private final Long organizationId;
    private final boolean superAdmin;
    private final Collection<? extends GrantedAuthority> authorities;

    public static UserDetailsImpl build(User user) {
        // Permissions (e.g. "farms:read") drive authorization; ROLE_ names are informational
        List<GrantedAuthority> authorities = Stream.concat(
                        user.permissions().stream(),
                        user.getRoles().stream().map(role -> "ROLE_" + role.getName()))
                .map(a -> (GrantedAuthority) new SimpleGrantedAuthority(a))
                .toList();
        return new UserDetailsImpl(
                user.getUserId(),
                user.getUsername(),
                user.getPassword(),
                // A disabled organization disables all of its users
                user.isEnabled() && (user.getOrganization() == null || user.getOrganization().isActive()),
                user.isLocked(),
                user.getTokenVersion(),
                user.organizationId(),
                user.hasRole(Role.SUPER_ADMIN),
                authorities);
    }

    @Override
    public boolean isAccountNonLocked() {
        return !locked;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
