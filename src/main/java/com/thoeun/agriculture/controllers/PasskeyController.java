package com.thoeun.agriculture.controllers;

import com.thoeun.agriculture.dto.auth.PasskeyLoginRequest;
import com.thoeun.agriculture.dto.auth.PasskeyRegisterRequest;
import com.thoeun.agriculture.dto.auth.RenamePasskeyRequest;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.security.UserDetailsImpl;
import com.thoeun.agriculture.services.auth.PasskeyService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.CREATED;

/**
 * Passkeys. login/options and login/verify are public; everything else manages the
 * signed-in user's own passkeys.
 */
@RestController
@RequestMapping("${api.prefix}/auth/passkeys")
@AllArgsConstructor
public class PasskeyController {

    private final PasskeyService passkeyService;

    @PostMapping("/login/options")
    public ResponseEntity<ApiResponse> loginOptions() {
        return ResponseEntity.ok(new ApiResponse("Success", passkeyService.loginOptions()));
    }

    @PostMapping("/login/verify")
    public ResponseEntity<ApiResponse> loginVerify(@Valid @RequestBody PasskeyLoginRequest request) {
        return ResponseEntity.ok(new ApiResponse("Login successful", passkeyService.finishLogin(request.requestId(), request.credential())));
    }

    @GetMapping
    public ResponseEntity<ApiResponse> list(@AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(new ApiResponse("Success", passkeyService.list(principal.getId())));
    }

    @PostMapping("/register/options")
    public ResponseEntity<ApiResponse> registerOptions(@AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(new ApiResponse("Success", passkeyService.registrationOptions(principal.getId())));
    }

    @PostMapping("/register/verify")
    public ResponseEntity<ApiResponse> registerVerify(@AuthenticationPrincipal UserDetailsImpl principal,
                                                      @Valid @RequestBody PasskeyRegisterRequest request) {
        var passkey = passkeyService.finishRegistration(principal.getId(), request.requestId(), request.credential(), request.name());
        return ResponseEntity.status(CREATED).body(new ApiResponse("Passkey added", passkey));
    }

    @PutMapping("/{passkeyId}")
    public ResponseEntity<ApiResponse> rename(@AuthenticationPrincipal UserDetailsImpl principal,
                                              @PathVariable Long passkeyId,
                                              @Valid @RequestBody RenamePasskeyRequest request) {
        return ResponseEntity.ok(new ApiResponse("Passkey renamed", passkeyService.rename(principal.getId(), passkeyId, request.name())));
    }

    @DeleteMapping("/{passkeyId}")
    public ResponseEntity<ApiResponse> delete(@AuthenticationPrincipal UserDetailsImpl principal, @PathVariable Long passkeyId) {
        passkeyService.delete(principal.getId(), passkeyId);
        return ResponseEntity.ok(new ApiResponse("Passkey removed", null));
    }
}
