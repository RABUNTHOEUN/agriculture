package com.thoeun.agriculture.dto.user;

import com.thoeun.agriculture.dto.auth.RegisterRequest;
import com.thoeun.agriculture.models.Role;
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
    private Set<Role> roles;
}
