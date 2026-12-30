package com.thoeun.agriculture.controllers;

import com.thoeun.agriculture.dto.auth.CodeRequest;
import com.thoeun.agriculture.dto.auth.DisableTwoFactorRequest;
import com.thoeun.agriculture.dto.auth.RecoveryCodesResponse;
import com.thoeun.agriculture.dto.auth.TwoFactorVerifyRequest;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.security.UserDetailsImpl;
import com.thoeun.agriculture.services.auth.TwoFactorService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Authenticator-app 2FA. /verify is public (it's the second login step); the rest
 * manage the signed-in user's own 2FA.
 */
@RestController
@RequestMapping("${api.prefix}/auth/2fa")
@AllArgsConstructor
public class TwoFactorController {

    private final TwoFactorService twoFactorService;

    @PostMapping("/verify")
    public ResponseEntity<ApiResponse> verify(@Valid @RequestBody TwoFactorVerifyRequest request) {
        return ResponseEntity.ok(new ApiResponse("Login successful", twoFactorService.verifyLogin(request.mfaToken(), request.code())));
    }

    @GetMapping
    public ResponseEntity<ApiResponse> status(@AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(new ApiResponse("Success", twoFactorService.status(principal.getId())));
    }

    @PostMapping("/setup")
    public ResponseEntity<ApiResponse> setup(@AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(new ApiResponse("Scan the QR code with your authenticator app", twoFactorService.setup(principal.getId())));
    }

    @PostMapping("/enable")
    public ResponseEntity<ApiResponse> enable(@AuthenticationPrincipal UserDetailsImpl principal,
                                              @Valid @RequestBody CodeRequest request) {
        var codes = twoFactorService.enable(principal.getId(), request.code());
        return ResponseEntity.ok(new ApiResponse("Two-factor authentication is on", new RecoveryCodesResponse(codes)));
    }

    @PostMapping("/disable")
    public ResponseEntity<ApiResponse> disable(@AuthenticationPrincipal UserDetailsImpl principal,
                                               @Valid @RequestBody DisableTwoFactorRequest request) {
        twoFactorService.disable(principal.getId(), request.password(), request.code());
        return ResponseEntity.ok(new ApiResponse("Two-factor authentication is off", null));
    }

    @PostMapping("/recovery-codes")
    public ResponseEntity<ApiResponse> regenerateRecoveryCodes(@AuthenticationPrincipal UserDetailsImpl principal,
                                                               @Valid @RequestBody CodeRequest request) {
        var codes = twoFactorService.regenerateRecoveryCodes(principal.getId(), request.code());
        return ResponseEntity.ok(new ApiResponse("New recovery codes generated", new RecoveryCodesResponse(codes)));
    }
}
