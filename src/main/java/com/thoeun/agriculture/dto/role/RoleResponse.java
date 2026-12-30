package com.thoeun.agriculture.dto.role;

import com.thoeun.agriculture.models.Role;

import java.time.Instant;
import java.util.List;

// organizationId/Name are null for built-in and platform-wide roles
public record RoleResponse(Long roleId, String name, String description, boolean system, boolean locked,
                           Long organizationId, String organizationName,
                           List<String> permissions, long userCount, Instant createdAt) {
    public static RoleResponse from(Role role, long userCount) {
        return new RoleResponse(role.getRoleId(), role.getName(), role.getDescription(), role.isSystem(), role.isLocked(),
                role.getOrganization() == null ? null : role.getOrganization().getOrganizationId(),
                role.getOrganization() == null ? null : role.getOrganization().getName(),
                role.getPermissions().stream().sorted().toList(), userCount, role.getCreatedAt());
    }
}
