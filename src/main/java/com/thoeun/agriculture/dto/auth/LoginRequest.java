package com.thoeun.agriculture.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequest {

    // Accepts either the username or the email address
    @NotBlank(message = "Username or email is required")
    @Size(max = 100)
    private String username;

    @NotBlank(message = "Password is required")
    @Size(max = 200)
    private String password;
}
