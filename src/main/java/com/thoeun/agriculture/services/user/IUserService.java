package com.thoeun.agriculture.services.user;

import com.thoeun.agriculture.dto.user.CreateUserRequest;
import com.thoeun.agriculture.dto.user.UserResponse;

import java.util.List;
import java.util.Set;

/** Mutations take the acting user's ID for the escalation and lock-out checks. */
public interface IUserService {
    List<UserResponse> getAllUsers(Long actingUserId);

    UserResponse getUserById(Long actingUserId, Long userId);

    UserResponse createUser(Long actingUserId, CreateUserRequest request);

    // username null = keep it (self-service profile edits)
    UserResponse updateDetails(Long actingUserId, Long userId, String username, String email, String firstName, String lastName);

    UserResponse updateRoles(Long actingUserId, Long userId, Set<String> roleNames);

    UserResponse updateStatus(Long actingUserId, Long userId, boolean enabled);

    UserResponse unlock(Long actingUserId, Long userId);

    // For users who lost their authenticator and recovery codes
    UserResponse resetTwoFactor(Long actingUserId, Long userId);

    void deleteUser(Long actingUserId, Long userId);
}
