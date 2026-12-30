package com.thoeun.agriculture.dto.organization;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OrganizationRequest(
        @NotBlank(message = "Name is required") @Size(min = 2, max = 100, message = "Name must be 2-100 characters") String name,
        @Size(max = 255) String description,
        // Null keeps the current value (create: active)
        Boolean active) {
}
