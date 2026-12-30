package com.thoeun.agriculture.controllers;

import com.thoeun.agriculture.dto.auth.AuthResponse;
import com.thoeun.agriculture.dto.auth.ChangePasswordRequest;
import com.thoeun.agriculture.dto.auth.LoginRequest;
import com.thoeun.agriculture.dto.auth.LoginResult;
import com.thoeun.agriculture.dto.auth.MfaChallengeResponse;
import com.thoeun.agriculture.dto.auth.RefreshTokenRequest;
import com.thoeun.agriculture.dto.auth.RegisterRequest;
import com.thoeun.agriculture.dto.user.UpdateProfileRequest;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.security.UserDetailsImpl;
import com.thoeun.agriculture.services.auth.IAuthService;
import com.thoeun.agriculture.services.user.IUserService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.CREATED;

/**
 * Errors are mapped to status codes by GlobalExceptionHandler:
 * 400 validation, 401 bad credentials/token, 403 disabled, 409 duplicate, 423 locked.
 */
@RestController
@RequestMapping("${api.prefix}/auth")
@AllArgsConstructor
public class AuthController {

    private final IAuthService authService;
    private final IUserService userService;

    @PostMapping("/register")
    public ResponseEntity<ApiResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse auth = authService.register(request);
        return ResponseEntity.status(CREATED).body(new ApiResponse("Registration successful", auth));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResult result = authService.login(request);
        String message = result instanceof MfaChallengeResponse ? "Two-factor code required" : "Login successful";
        return ResponseEntity.ok(new ApiResponse(message, result));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(new ApiResponse("Token refreshed", authService.refresh(request.getRefreshToken())));
    }

    // Public: holding the refresh token is enough to revoke it, even after the access token expired
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.getRefreshToken());
        return ResponseEntity.ok(new ApiResponse("Logged out", null));
    }

    @PostMapping("/logout-all")
    public ResponseEntity<ApiResponse> logoutAll(@AuthenticationPrincipal UserDetailsImpl principal) {
        authService.logoutAll(principal.getId());
        return ResponseEntity.ok(new ApiResponse("Logged out of all sessions", null));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse> me(@AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(new ApiResponse("Success", authService.getCurrentUser(principal.getId())));
    }

    @PutMapping("/me")
    public ResponseEntity<ApiResponse> updateProfile(@AuthenticationPrincipal UserDetailsImpl principal,
                                                     @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(new ApiResponse("Profile updated",
                userService.updateDetails(principal.getId(), principal.getId(), null, request.email(), request.firstName(), request.lastName())));
    }

    @PostMapping("/change-password")
    public ResponseEntity<ApiResponse> changePassword(@AuthenticationPrincipal UserDetailsImpl principal,
                                                      @Valid @RequestBody ChangePasswordRequest request) {
        AuthResponse auth = authService.changePassword(principal.getId(), request);
        return ResponseEntity.ok(new ApiResponse("Password changed; other sessions were signed out", auth));
    }
}
