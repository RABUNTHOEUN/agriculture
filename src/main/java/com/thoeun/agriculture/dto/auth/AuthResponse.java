package com.thoeun.agriculture.dto.auth;

import com.thoeun.agriculture.dto.user.UserResponse;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public final class AuthResponse implements LoginResult {
    private String accessToken;
    private String refreshToken;
    private String tokenType;
    // Access token lifetime in seconds
    private long expiresIn;
    private UserResponse user;
}
