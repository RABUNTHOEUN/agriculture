package com.thoeun.agriculture.dto.role;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record RoleRequest(
        @NotBlank(message = "Name is required")
        @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{1,49}$",
                message = "Name must be 2-50 characters: letters, digits and underscores, starting with a letter")
        String name,
        @Size(max = 255) String description,
        // e.g. ["farms:read", "farms:create"]; see GET /roles/permissions
        @NotNull(message = "Permissions are required") Set<String> permissions,
        // Super admins only, on create: the organization a custom role belongs to (null = every organization)
        Long organizationId) {
}
