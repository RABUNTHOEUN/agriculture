package com.thoeun.agriculture.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenamePasskeyRequest(
        @NotBlank(message = "Name is required") @Size(max = 100) String name) {
}
