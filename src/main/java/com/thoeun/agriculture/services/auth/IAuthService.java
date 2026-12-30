package com.thoeun.agriculture.services.auth;

import com.thoeun.agriculture.dto.auth.AuthResponse;
import com.thoeun.agriculture.dto.auth.ChangePasswordRequest;
import com.thoeun.agriculture.dto.auth.LoginRequest;
import com.thoeun.agriculture.dto.auth.LoginResult;
import com.thoeun.agriculture.dto.auth.RegisterRequest;
import com.thoeun.agriculture.dto.user.UserResponse;

public interface IAuthService {
    AuthResponse register(RegisterRequest request);

    LoginResult login(LoginRequest request);

    AuthResponse refresh(String refreshToken);

    void logout(String refreshToken);

    void logoutAll(Long userId);

    UserResponse getCurrentUser(Long userId);

    AuthResponse changePassword(Long userId, ChangePasswordRequest request);
}
