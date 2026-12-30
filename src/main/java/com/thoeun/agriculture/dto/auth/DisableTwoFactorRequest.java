package com.thoeun.agriculture.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DisableTwoFactorRequest(
        @NotBlank(message = "Password is required") @Size(max = 200) String password,
        @NotBlank(message = "Code is required") @Size(max = 32) String code) {
}
