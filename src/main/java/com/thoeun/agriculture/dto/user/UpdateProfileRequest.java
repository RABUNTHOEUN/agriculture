package com.thoeun.agriculture.dto.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A user editing their own profile. Username changes are admin-only. */
public record UpdateProfileRequest(
        @NotBlank(message = "Email is required") @Email(message = "Email must be valid") @Size(max = 100) String email,
        @Size(max = 50) String firstName,
        @Size(max = 50) String lastName) {
}
