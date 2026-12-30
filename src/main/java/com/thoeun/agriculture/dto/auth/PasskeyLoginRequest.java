package com.thoeun.agriculture.dto.auth;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PasskeyLoginRequest(
        @NotBlank @Size(max = 64) String requestId,
        @NotNull JsonNode credential) {
}
