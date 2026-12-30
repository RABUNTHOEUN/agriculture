package com.thoeun.agriculture.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TwoFactorVerifyRequest(
        @NotBlank(message = "Sign-in ticket is required") @Size(max = 2000) String mfaToken,
        // An authenticator-app code or a recovery code
        @NotBlank(message = "Code is required") @Size(max = 32) String code) {
}
