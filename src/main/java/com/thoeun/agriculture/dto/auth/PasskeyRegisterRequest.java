package com.thoeun.agriculture.dto.auth;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PasskeyRegisterRequest(
        @NotBlank @Size(max = 64) String requestId,
        // The browser's PublicKeyCredential, as JSON
        @NotNull JsonNode credential,
        @Size(max = 100) String name) {
}
