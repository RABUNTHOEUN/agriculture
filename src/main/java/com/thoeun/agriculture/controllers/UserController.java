package com.thoeun.agriculture.controllers;

import com.thoeun.agriculture.dto.user.CreateUserRequest;
import com.thoeun.agriculture.dto.user.UpdateRolesRequest;
import com.thoeun.agriculture.dto.user.UpdateStatusRequest;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.security.UserDetailsImpl;
import com.thoeun.agriculture.services.user.IUserService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.CREATED;

// ADMIN only (enforced in SecurityConfig)
@RestController
@RequestMapping("${api.prefix}/users")
@AllArgsConstructor
public class UserController {

    private final IUserService userService;

    @GetMapping
    public ResponseEntity<ApiResponse> getAllUsers() {
        return ResponseEntity.ok(new ApiResponse("Success", userService.getAllUsers()));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<ApiResponse> getUserById(@PathVariable Long userId) {
        return ResponseEntity.ok(new ApiResponse("Found", userService.getUserById(userId)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(CREATED).body(new ApiResponse("User created successfully", userService.createUser(request)));
    }

    @PutMapping("/{userId}/roles")
    public ResponseEntity<ApiResponse> updateRoles(@AuthenticationPrincipal UserDetailsImpl principal,
                                                   @PathVariable Long userId,
                                                   @Valid @RequestBody UpdateRolesRequest request) {
        return ResponseEntity.ok(new ApiResponse("Roles updated",
                userService.updateRoles(principal.getId(), userId, request.getRoles())));
    }

    @PutMapping("/{userId}/status")
    public ResponseEntity<ApiResponse> updateStatus(@AuthenticationPrincipal UserDetailsImpl principal,
                                                    @PathVariable Long userId,
                                                    @Valid @RequestBody UpdateStatusRequest request) {
        return ResponseEntity.ok(new ApiResponse("Status updated",
                userService.updateStatus(principal.getId(), userId, request.getEnabled())));
    }

    @PostMapping("/{userId}/unlock")
    public ResponseEntity<ApiResponse> unlock(@PathVariable Long userId) {
        return ResponseEntity.ok(new ApiResponse("User unlocked", userService.unlock(userId)));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<ApiResponse> deleteUser(@AuthenticationPrincipal UserDetailsImpl principal,
                                                  @PathVariable Long userId) {
        userService.deleteUser(principal.getId(), userId);
        return ResponseEntity.ok(new ApiResponse("User deleted successfully", null));
    }
}
