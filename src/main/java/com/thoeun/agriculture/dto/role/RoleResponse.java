package com.thoeun.agriculture.dto.role;

import com.thoeun.agriculture.models.Role;

import java.time.Instant;
import java.util.List;

public record RoleResponse(Long roleId, String name, String description, boolean system, boolean locked,
                           List<String> permissions, long userCount, Instant createdAt) {
    public static RoleResponse from(Role role, long userCount) {
        return new RoleResponse(role.getRoleId(), role.getName(), role.getDescription(), role.isSystem(), role.isLocked(),
                role.getPermissions().stream().sorted().toList(), userCount, role.getCreatedAt());
    }
}
