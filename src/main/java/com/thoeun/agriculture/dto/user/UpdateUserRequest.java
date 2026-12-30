package com.thoeun.agriculture.dto.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Admin edit of another user's details. Roles, status and password have their own endpoints. */
public record UpdateUserRequest(
        @NotBlank(message = "Username is required")
        @Pattern(regexp = "^[A-Za-z][A-Za-z0-9._-]{2,49}$",
                message = "Username must be 3-50 characters, start with a letter, and use only letters, digits, '.', '_' or '-'")
        String username,
        @NotBlank(message = "Email is required") @Email(message = "Email must be valid") @Size(max = 100) String email,
        @Size(max = 50) String firstName,
        @Size(max = 50) String lastName) {
}
