package com.thoeun.agriculture.dto.user;

import com.thoeun.agriculture.dto.auth.RegisterRequest;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class CreateUserRequest extends RegisterRequest {

    @NotEmpty(message = "At least one role is required")
    // Role names, e.g. ["MANAGER"]
    private Set<String> roles;

    // Super admins only: which organization the user joins (defaults to the selected one).
    // Org admins always create users in their own organization.
    private Long organizationId;
}
